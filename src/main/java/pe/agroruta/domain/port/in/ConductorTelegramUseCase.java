package pe.agroruta.domain.port.in;

import java.time.Instant;
import java.util.List;

import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.EnlaceTelegram;

/** Telegram del conductor: conectarlo una vez y mandarle cada viaje con los botones «Abrir mi viaje» y «Recibido». */
public interface ConductorTelegramUseCase {

    /** Código de un solo uso (24 horas) para que el conductor abra el bot y quede conectado. */
    EnlaceTelegram enlaceDeConexion(String identificadorNegocio, Long idTransportista);

    List<Long> conectados(String identificadorNegocio);

    void desconectar(String identificadorNegocio, Long idTransportista);

    /** Manda el viaje si el conductor tiene Telegram; true si salió. Nunca lanza error: si falla, queda WhatsApp. */
    boolean avisarViaje(String identificadorNegocio, Long idTransportista, Long idEnvio, Long idPedido,
                        String urlViaje, Instant venceEnlace);

    /** Los viajes mandados por Telegram en los últimos 30 días, con su «Recibido». */
    List<AvisoTelegram> avisos(String identificadorNegocio);
}
