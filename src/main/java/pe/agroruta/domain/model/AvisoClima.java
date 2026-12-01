package pe.agroruta.domain.model;

import java.time.LocalDate;

/**
 * Aviso de SENAMHI que afecta a un envío.
 *
 * @param nivel          2 amarillo, 3 naranja, 4 rojo
 * @param kmHastaZona    kilómetros de camino hasta entrar en la zona (0 si ya está dentro)
 * @param desactualizado la fuente no renovó el pronóstico: puede que ya no valga
 */
public record AvisoClima(int nivel, String color, String titulo, String descripcion, String recomendacion,
                         double kmHastaZona, LocalDate emitido, boolean desactualizado) {
}
