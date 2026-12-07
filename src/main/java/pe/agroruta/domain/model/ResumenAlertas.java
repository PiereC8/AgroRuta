package pe.agroruta.domain.model;

import java.time.Instant;
import java.util.List;

/*
 * IA (resumen de alertas). Las alertas del negocio en un solo lugar, ordenadas por prioridad, y un resumen corto
 * escrito por la IA. Las alertas las arma el sistema; la IA solo las resume.
 */
public record ResumenAlertas(List<Alerta> alertas, String resumen, boolean simulado, Instant generado) {

    public enum Prioridad { ALTA, MEDIA, BAJA }

    /** {@code enlace}: la pantalla donde se atiende. */
    public record Alerta(Prioridad prioridad, String tema, String texto, String enlace) {
    }
}
