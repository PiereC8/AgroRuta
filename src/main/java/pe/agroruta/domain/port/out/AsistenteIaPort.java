package pe.agroruta.domain.port.out;

import pe.agroruta.domain.model.RespuestaIa;

/**
 * El modelo de IA (en agroruta-integraciones). Recibe las reglas, los datos ya anonimizados y la pregunta. Si no
 * responde, lanza ServicioExternoNoDisponibleException.
 */
public interface AsistenteIaPort {

    RespuestaIa responder(String instrucciones, String datos, String pregunta);
}
