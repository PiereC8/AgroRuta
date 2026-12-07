package pe.agroruta.domain.model;

import java.time.Duration;
import java.time.Instant;

/** Un viaje mandado al conductor por Telegram. {@code fechaRecibido} es nula hasta que pulsa «Recibido». */
public record AvisoTelegram(Long idEnvio, Long idTransportista, long chatId, Instant fechaEnviado,
                            Instant fechaRecibido) {

    /** Pasado este tiempo sin «Recibido», el envío se muestra como «Sin confirmar» para llamar al conductor. */
    public static final Duration ESPERA_CONFIRMACION = Duration.ofMinutes(30);

    public boolean sinConfirmar(Instant ahora) {
        return fechaRecibido == null && fechaEnviado.plus(ESPERA_CONFIRMACION).isBefore(ahora);
    }
}
