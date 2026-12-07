package pe.agroruta.domain.model;

/*
 * VÍAS BLOQUEADAS. QUÉ ES: un punto de la carretera con problema, reportado por un conductor (desde su página) o por
 * el negocio (desde el mapa). Vence solo a las 24 horas: un bloqueo viejo ya no sirve y confunde.
 */

import java.time.Duration;
import java.time.Instant;

/**
 * Reporte de una vía con problema.
 *
 * @param origen       CONDUCTOR o NEGOCIO
 * @param reportadoPor nombre de usuario del negocio, o «conductor del envío N»
 */
public record ViaBloqueada(Long idVia, String identificadorNegocio, Coordenada punto, TipoVia tipo, String descripcion,
                           Origen origen, Long idEnvio, String reportadoPor, Instant fechaReporte, Instant fechaVence) {

    public static final Duration VIGENCIA = Duration.ofHours(24);
    public static final int LARGO_DESCRIPCION = 200;

    public enum Origen {
        CONDUCTOR, NEGOCIO
    }

    public ViaBloqueada {
        if (punto == null || !punto.dentroDelPeru()) {
            throw new DominioException("El punto debe estar dentro del Perú");
        }
        if (tipo == null) {
            throw new DominioException("Indica qué le pasa a la vía");
        }
        descripcion = descripcion == null || descripcion.isBlank() ? null : descripcion.strip();
        if (descripcion != null && descripcion.length() > LARGO_DESCRIPCION) {
            throw new DominioException("La descripción admite hasta " + LARGO_DESCRIPCION + " caracteres");
        }
    }

    public static ViaBloqueada nueva(String identificadorNegocio, Coordenada punto, TipoVia tipo, String descripcion,
                                     Origen origen, Long idEnvio, String reportadoPor, Instant ahora) {
        return new ViaBloqueada(null, identificadorNegocio, punto, tipo, descripcion, origen, idEnvio, reportadoPor,
                ahora, ahora.plus(VIGENCIA));
    }

    public ViaBloqueada conId(Long id) {
        return new ViaBloqueada(id, identificadorNegocio, punto, tipo, descripcion, origen, idEnvio, reportadoPor,
                fechaReporte, fechaVence);
    }
}
