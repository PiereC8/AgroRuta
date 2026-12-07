package pe.agroruta.domain.port.in;

import pe.agroruta.domain.model.ResumenAlertas;
import pe.agroruta.domain.model.Rol;

/*
 * IA. PUERTO DE ENTRADA: lo llama AsistenteController (GET /api/asistente/alertas). Lo cumple ResumirAlertasService.
 * Al Operador no le llegan alertas de dinero.
 */
public interface ResumirAlertasUseCase {

    ResumenAlertas resumir(String identificadorNegocio, Rol rol);
}
