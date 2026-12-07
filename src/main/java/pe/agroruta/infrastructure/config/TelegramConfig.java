package pe.agroruta.infrastructure.config;

/*
 * PUNTO DE COMPOSICIÓN de Telegram. Sin TELEGRAM_BOT_TOKEN, el bot queda apagado y todo sigue por WhatsApp.
 * Con token, clave (TELEGRAM_SECRETO_WEBHOOK) y dirección (TELEGRAM_URL_WEBHOOK), al arrancar se le dice a Telegram
 * adónde mandar los mensajes del bot.
 */

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import pe.agroruta.application.service.TelegramConductorService;
import pe.agroruta.domain.port.out.EjecutorPorNegocioPort;
import pe.agroruta.domain.port.out.GeneradorTokenPort;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;
import pe.agroruta.domain.port.out.TelegramPort;
import pe.agroruta.domain.port.out.TelegramRepositoryPort;
import pe.agroruta.domain.port.out.TransporteRepositoryPort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;
import pe.agroruta.infrastructure.adapter.out.persistence.TelegramJdbcAdapter;
import pe.agroruta.infrastructure.adapter.out.telegram.TelegramApagado;
import pe.agroruta.infrastructure.adapter.out.telegram.TelegramBotAdapter;

/**
 * Punto de composición de Telegram.
 *
 * <pre>
 * TelegramController / WebhookTelegramController / AvisarDespachoService
 *   -> ConductorTelegramUseCase + AtenderTelegramUseCase <- TelegramConductorService
 *   -> TelegramPort <- TelegramBotAdapter / TelegramApagado ; TelegramRepositoryPort <- TelegramJdbcAdapter
 * </pre>
 */
@Configuration
public class TelegramConfig {

    private static final Logger REGISTRO = LoggerFactory.getLogger(TelegramConfig.class);

    @Bean
    TelegramPort telegramPort(@Value("${agroruta.telegram.token:}") String token,
                              @Value("${agroruta.telegram.url-api:https://api.telegram.org}") String urlApi) {
        if (token.isBlank()) {
            REGISTRO.info("Telegram: apagado (sin TELEGRAM_BOT_TOKEN); los viajes siguen por WhatsApp");
            return new TelegramApagado();
        }
        REGISTRO.info("Telegram: activo");
        return new TelegramBotAdapter(new ClienteHttp(Duration.ofSeconds(3), Duration.ofSeconds(8)), urlApi, token);
    }

    @Bean
    TelegramRepositoryPort telegramRepositoryPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc) {
        return new TelegramJdbcAdapter(plataformaJdbc);
    }

    @Bean
    TelegramConductorService telegramConductorService(TelegramPort telegram, TelegramRepositoryPort repositorio,
                                                      TransporteRepositoryPort transporte,
                                                      NegocioRepositoryPort negocios,
                                                      EjecutorPorNegocioPort ejecutor, GeneradorTokenPort generador,
                                                      Clock reloj) {
        return new TelegramConductorService(telegram, repositorio, transporte, negocios, ejecutor, generador, reloj);
    }

    /** Al terminar de arrancar, registra la dirección del webhook en Telegram (si todo está configurado). */
    @Bean
    ApplicationListener<ApplicationReadyEvent> registrarWebhookTelegram(
            TelegramPort telegram,
            @Value("${agroruta.telegram.url-webhook:}") String url,
            @Value("${agroruta.telegram.secreto-webhook:}") String secreto) {
        return evento -> {
            if (!(telegram instanceof TelegramBotAdapter bot)) {
                return;
            }
            if (url.isBlank() || secreto.isBlank()) {
                REGISTRO.warn("Telegram: falta TELEGRAM_URL_WEBHOOK o TELEGRAM_SECRETO_WEBHOOK; el bot no recibirá "
                        + "mensajes (no podrá conectar conductores ni recibir «Recibido»)");
                return;
            }
            REGISTRO.info("Telegram: webhook {}", bot.registrarWebhook(url.strip(), secreto.strip())
                    ? "registrado" : "NO registrado (se reintenta en el próximo arranque)");
        };
    }
}
