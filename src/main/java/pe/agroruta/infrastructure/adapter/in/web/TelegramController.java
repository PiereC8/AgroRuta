package pe.agroruta.infrastructure.adapter.in.web;

/*
 * TELEGRAM. ADAPTADOR DE ENTRADA (web) de las pantallas:
 * - Transporte: qué conductores tienen Telegram, «Conectar Telegram» y «Desconectar» (cambiar es solo del Dueño:
 *   lo exige la seguridad, igual que el resto de /api/transportistas).
 * - Envíos: qué viajes salieron por Telegram y cuándo el conductor pulsó «Recibido».
 */

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.EnlaceTelegram;
import pe.agroruta.domain.port.in.ConductorTelegramUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

@RestController
public class TelegramController {

    private final ConductorTelegramUseCase telegram;
    private final Clock reloj;

    public TelegramController(ConductorTelegramUseCase telegram, Clock reloj) {
        this.telegram = telegram;
        this.reloj = reloj;
    }

    public record ConectadosRespuesta(List<Long> conectados) {
    }

    public record AvisoRespuesta(Long idEnvio, Long idTransportista, Instant fechaEnviado, Instant fechaRecibido,
                                 boolean sinConfirmar) {
    }

    @GetMapping("/api/transportistas/telegram")
    public ConectadosRespuesta conectados(@AuthenticationPrincipal DatosToken usuario) {
        return new ConectadosRespuesta(telegram.conectados(usuario.identificadorNegocio()));
    }

    @PostMapping("/api/transportistas/{idTransportista}/telegram")
    public EnlaceTelegram conectar(@PathVariable Long idTransportista, @AuthenticationPrincipal DatosToken usuario) {
        return telegram.enlaceDeConexion(usuario.identificadorNegocio(), idTransportista);
    }

    @DeleteMapping("/api/transportistas/{idTransportista}/telegram")
    public void desconectar(@PathVariable Long idTransportista, @AuthenticationPrincipal DatosToken usuario) {
        telegram.desconectar(usuario.identificadorNegocio(), idTransportista);
    }

    @GetMapping("/api/envios/telegram")
    public List<AvisoRespuesta> avisos(@AuthenticationPrincipal DatosToken usuario) {
        Instant ahora = reloj.instant();
        return telegram.avisos(usuario.identificadorNegocio()).stream()
                .map(a -> new AvisoRespuesta(a.idEnvio(), a.idTransportista(), a.fechaEnviado(), a.fechaRecibido(),
                        a.sinConfirmar(ahora)))
                .toList();
    }
}
