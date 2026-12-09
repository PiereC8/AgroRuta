package pe.agroruta.domain.port.out;

import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;

public interface TransporteRepositoryPort {

    Transportista guardarTransportista(Transportista transportista);

    void actualizarTransportista(Transportista transportista);

    Optional<Transportista> buscarTransportista(Long idTransportista);

    List<Transportista> listarTransportistas();

    /** Si otro transportista activo (distinto de idExcluido, que puede ser null) ya tiene ese DNI. */
    boolean existeTransportistaPorDni(String dniTransportista, Long idExcluido);

    boolean existeVehiculoPorPlaca(String placaVehiculo);

    Vehiculo guardarVehiculo(Vehiculo vehiculo);

    Optional<Vehiculo> buscarVehiculo(Long idVehiculo);

    List<Vehiculo> listarVehiculos();
}
