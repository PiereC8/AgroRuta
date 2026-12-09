package pe.agroruta.domain.port.in;

import java.math.BigDecimal;
import java.util.List;

import pe.agroruta.domain.model.ConstanciaConductor;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;

public interface AdministrarTransporteUseCase {

    // DNI del conductor: «permiso» dice si el conductor autorizó la consulta a RENIEC y si se acepta guardar sin verificar.
    Transportista registrarTransportista(String nombreTransportista, String telefonoTransportista,
                                         String dniTransportista, PermisoVerificacion permiso);

    Transportista editarTransportista(Long idTransportista, String nombreTransportista, String telefonoTransportista,
                                      String dniTransportista, PermisoVerificacion permiso);

    default Transportista registrarTransportista(String nombreTransportista, String telefonoTransportista,
                                                 String dniTransportista) {
        return registrarTransportista(nombreTransportista, telefonoTransportista, dniTransportista,
                PermisoVerificacion.NINGUNO);
    }

    default Transportista editarTransportista(Long idTransportista, String nombreTransportista,
                                              String telefonoTransportista, String dniTransportista) {
        return editarTransportista(idTransportista, nombreTransportista, telefonoTransportista, dniTransportista,
                PermisoVerificacion.NINGUNO);
    }

    default Transportista registrarTransportista(String nombreTransportista, String telefonoTransportista) {
        return registrarTransportista(nombreTransportista, telefonoTransportista, null);
    }

    default Transportista editarTransportista(Long idTransportista, String nombreTransportista,
                                              String telefonoTransportista) {
        return editarTransportista(idTransportista, nombreTransportista, telefonoTransportista, null);
    }

    /** Lo que dice RENIEC del DNI. Solo consulta; no guarda. Hace falta que el conductor haya autorizado. */
    ResultadoDocumento consultarDni(String dni, boolean autorizado);

    /** Ley 29733: las constancias de autorización del conductor, de la más nueva a la más vieja. */
    List<ConstanciaConductor> constancias(Long idTransportista);

    List<Transportista> listarTransportistas();

    Vehiculo registrarVehiculo(Long idTransportista, String placaVehiculo, BigDecimal capacidadKg);

    List<Vehiculo> listarVehiculos();
}
