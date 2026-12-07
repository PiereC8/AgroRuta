package pe.agroruta.domain.port.in;

import pe.agroruta.domain.model.RecomendacionVenta;

/*
 * IA. PUERTO DE ENTRADA: lo llama AsistenteController (GET /api/asistente/hoy-conviene). Lo cumple
 * RecomendarVentaService. Solo el Dueño: lleva precios y ganancias.
 */
public interface RecomendarVentaUseCase {

    RecomendacionVenta recomendar(String identificadorNegocio);
}
