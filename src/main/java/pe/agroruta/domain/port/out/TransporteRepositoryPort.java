package pe.agroruta.domain.port.out;

import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.ConstanciaConductor;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;

public interface TransporteRepositoryPort {

    Transportista guardarTransportista(Transportista transportista);

    void actualizarTransportista(Transportista transportista);

    Optional<Transportista> buscarTransportista(Long idTransportista);

    List<Transportista> listarTransportistas();

    /** Si otro transportista activo (distinto de idExcluido, que puede ser null) ya tiene ese DNI. */
    boolean existeTransportistaPorDni(String dniTransportista, Long idExcluido);

    /** Ley 29733: las constancias solo se agregan; nunca se cambian ni se borran. */
    void guardarConstancia(ConstanciaConductor constancia);

    /** De la más nueva a la más vieja. */
    List<ConstanciaConductor> constanciasDe(Long idTransportista);

    boolean existeVehiculoPorPlaca(String placaVehiculo);

    Vehiculo guardarVehiculo(Vehiculo vehiculo);

    Optional<Vehiculo> buscarVehiculo(Long idVehiculo);

    List<Vehiculo> listarVehiculos();
}
