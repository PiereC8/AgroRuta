package pe.agroruta.domain.port.in;

import java.math.BigDecimal;
import java.util.List;

import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;

public interface AdministrarTransporteUseCase {

    Transportista registrarTransportista(String nombreTransportista, String telefonoTransportista,
                                         String dniTransportista);

    Transportista editarTransportista(Long idTransportista, String nombreTransportista, String telefonoTransportista,
                                      String dniTransportista);

    default Transportista registrarTransportista(String nombreTransportista, String telefonoTransportista) {
        return registrarTransportista(nombreTransportista, telefonoTransportista, null);
    }

    default Transportista editarTransportista(Long idTransportista, String nombreTransportista,
                                              String telefonoTransportista) {
        return editarTransportista(idTransportista, nombreTransportista, telefonoTransportista, null);
    }

    List<Transportista> listarTransportistas();

    Vehiculo registrarVehiculo(Long idTransportista, String placaVehiculo, BigDecimal capacidadKg);

    List<Vehiculo> listarVehiculos();
}
