package pe.agroruta.infrastructure.config;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.ClimaEnvioService;
import pe.agroruta.domain.port.in.PublicarAvisosUseCase;
import pe.agroruta.domain.port.out.ClimaPort;
import pe.agroruta.domain.port.out.DestinoRepositoryPort;
import pe.agroruta.domain.port.out.EnvioRepositoryPort;
import pe.agroruta.domain.port.out.NotificacionRepositoryPort;
import pe.agroruta.domain.port.out.PedidoRepositoryPort;
import pe.agroruta.domain.port.out.RutaRepositoryPort;
import pe.agroruta.domain.port.out.SeguimientoRepositoryPort;
import pe.agroruta.domain.port.out.UbicacionDestinoPort;
import pe.agroruta.infrastructure.adapter.out.clima.ClimaApagado;
import pe.agroruta.infrastructure.adapter.out.clima.ClimaIntegracionesAdapter;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/**
 * Punto de composición del clima en los envíos.
 *
 * <pre>
 * ClimaController   -> ConsultarClimaEnvioUseCase <- ClimaEnvioService -> ClimaPort <- ClimaIntegracionesAdapter / ClimaApagado
 * TareasDeAvisos    -> RevisarClimaUseCase        <- ClimaEnvioService -> PublicarAvisosUseCase
 * </pre>
 */
@Configuration
public class ClimaConfig {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ClimaConfig.class);

    /** Sin dirección configurada, el clima queda apagado y el resto del sistema funciona igual. */
    @Bean
    ClimaPort climaPort(@Value("${agroruta.clima.url-base:}") String urlBase,
                        @Value("${agroruta.clima.clave:}") String clave) {
        REGISTRO.info("Clima: {}", urlBase.isBlank() ? "APAGADO" : urlBase);
        return urlBase.isBlank() ? new ClimaApagado()
                : new ClimaIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                urlBase.trim(), clave.trim());
    }

    @Bean
    ClimaEnvioService climaEnvioService(EnvioRepositoryPort envios, PedidoRepositoryPort pedidos,
                                        DestinoRepositoryPort destinos, UbicacionDestinoPort ubicaciones,
                                        RutaRepositoryPort rutas, SeguimientoRepositoryPort seguimiento,
                                        ClimaPort clima, PublicarAvisosUseCase avisos,
                                        NotificacionRepositoryPort bandeja, Clock reloj,
                                        @Value("${agroruta.clima.maximo-correos-diarios:20}") int maximo) {
        return new ClimaEnvioService(envios, pedidos, destinos, ubicaciones, rutas, seguimiento, clima, avisos, bandeja,
                maximo, reloj);
    }
}
