package pe.agroruta.domain.model;

import java.time.LocalDate;

/**
 * Aviso de SENAMHI que afecta a un envío.
 *
 * @param nivel          2 amarillo, 3 naranja, 4 rojo
 * @param kmHastaZona    kilómetros de camino hasta entrar en la zona (0 si ya está dentro)
 * @param desactualizado la fuente no renovó el pronóstico: puede que ya no valga
 * @param fuente         de dónde salió el aviso: «SENAMHI» o «SENAMHI vía FENIA»
 */
public record AvisoClima(int nivel, String color, String titulo, String descripcion, String recomendacion,
                         double kmHastaZona, LocalDate emitido, boolean desactualizado, String fuente) {

    public static final String FUENTE_OFICIAL = "SENAMHI";
    /** Atribución que FENIA pide mostrar a la vista cuando se usan sus datos. */
    public static final String ATRIBUCION_FENIA = "Datos: FENIA · Balexus";
    public static final String ENLACE_FENIA = "https://balexus.com/fenia";

    public AvisoClima {
        if (fuente == null || fuente.isBlank()) {
            fuente = FUENTE_OFICIAL;
        }
    }

    /** true si el aviso llegó a través de FENIA y no directo de SENAMHI. */
    public boolean viaFenia() {
        return fuente.contains("FENIA");
    }
}
