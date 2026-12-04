package pe.agroruta.domain.port.in;

import java.util.Map;

import pe.agroruta.domain.model.VigenciaDocumento;

// Integración (2): revisar el SOAT de los vehículos y la licencia de los conductores.
public interface RevisarTransporteUseCase {

    VigenciaDocumento revisarSoat(Long idVehiculo);

    VigenciaDocumento revisarLicencia(Long idTransportista);

    /** Revisa los que nunca se revisaron o cuya revisión tiene más de una semana. Devuelve cuántos revisó. */
    int revisarAntiguas(int maximo);

    Map<Long, VigenciaDocumento> vigencias(VigenciaDocumento.Tipo tipo);
}
