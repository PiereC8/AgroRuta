package pe.agroruta.domain.port.out;

import java.util.Map;
import java.util.Optional;

import pe.agroruta.domain.model.VigenciaDocumento;

// Integración (2): la última revisión guardada del SOAT de cada vehículo y la licencia de cada conductor.
public interface VigenciaTransportePort {

    /** Reemplaza la revisión anterior del mismo registro. */
    void guardar(VigenciaDocumento vigencia);

    Optional<VigenciaDocumento> buscar(VigenciaDocumento.Tipo tipo, Long idRegistro);

    /** Por id del vehículo (SOAT) o del transportista (licencia). */
    Map<Long, VigenciaDocumento> todas(VigenciaDocumento.Tipo tipo);
}
