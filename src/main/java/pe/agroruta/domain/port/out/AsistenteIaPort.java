package pe.agroruta.domain.port.out;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RespuestaIa;

/**
 * El modelo de IA (en agroruta-integraciones). Recibe las reglas, los datos ya anonimizados y la pregunta. Si no
 * responde, lanza ServicioExternoNoDisponibleException.
 */
public interface AsistenteIaPort {

    RespuestaIa responder(String instrucciones, String datos, String pregunta);

    /** Pasa a texto una grabación corta (audio/webm, audio/ogg, audio/mp4...). Sin IA, avisa que no está activado. */
    default String transcribir(byte[] audio, String tipo) {
        throw new DominioException("El dictado por voz no está activado en este servidor");
    }
}
