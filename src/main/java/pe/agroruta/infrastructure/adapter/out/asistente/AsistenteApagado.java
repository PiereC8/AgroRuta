package pe.agroruta.infrastructure.adapter.out.asistente;

/*
 * ASISTENTE. ADAPTADOR DE SALIDA para cuando DOCUMENTOS_URL_BASE está vacía (patrón Null Object).
 */

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.port.out.AsistenteIaPort;

/** Sin servicio de integraciones configurado, el asistente avisa que no está activado. */
public class AsistenteApagado implements AsistenteIaPort {

    @Override
    public RespuestaIa responder(String instrucciones, String datos, String pregunta) {
        throw new DominioException("El asistente no está activado en este servidor");
    }
}
