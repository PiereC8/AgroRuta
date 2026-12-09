package pe.agroruta.application.service;

import java.math.BigDecimal;
import java.util.List;

import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.port.in.AdministrarTransporteUseCase;
import pe.agroruta.domain.port.out.TransporteRepositoryPort;

// RFF-04: registrar y listar transportistas y vehículos.
// Cómo: el vehículo debe ser de un transportista activo; ni la placa ni el DNI del conductor se pueden repetir.
public class AdministrarTransporteService implements AdministrarTransporteUseCase {

    private final TransporteRepositoryPort transporte;

    public AdministrarTransporteService(TransporteRepositoryPort transporte) {
        this.transporte = transporte;
    }

    @Override
    public Transportista registrarTransportista(String nombreTransportista, String telefonoTransportista,
                                                String dniTransportista) {
        Transportista nuevo = Transportista.nuevo(nombreTransportista, telefonoTransportista, dniTransportista);
        exigirDniLibre(nuevo.dniTransportista(), null);
        return transporte.guardarTransportista(nuevo);
    }

    // Corrige el nombre, el teléfono (al que se le manda el enlace por WhatsApp) o el DNI. Sus vehículos no cambian.
    @Override
    public Transportista editarTransportista(Long idTransportista, String nombreTransportista,
                                             String telefonoTransportista, String dniTransportista) {
        Transportista actual = transporte.buscarTransportista(idTransportista)
                .filter(Transportista::transportistaActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el transportista " + idTransportista));
        Transportista editado = new Transportista(actual.idTransportista(), nombreTransportista,
                telefonoTransportista, actual.transportistaActivo(), dniTransportista);
        exigirDniLibre(editado.dniTransportista(), editado.idTransportista());
        transporte.actualizarTransportista(editado);
        return editado;
    }

    // Dos conductores con el mismo DNI confundirían la revisión de la licencia.
    private void exigirDniLibre(String dni, Long idPropio) {
        if (dni != null && transporte.existeTransportistaPorDni(dni, idPropio)) {
            throw new ConflictoDominioException("Ya existe un conductor con el DNI " + dni);
        }
    }

    @Override
    public List<Transportista> listarTransportistas() {
        return transporte.listarTransportistas();
    }

    @Override
    public Vehiculo registrarVehiculo(Long idTransportista, String placaVehiculo, BigDecimal capacidadKg) {
        Vehiculo vehiculo = Vehiculo.nuevo(idTransportista, placaVehiculo, capacidadKg);
        transporte.buscarTransportista(idTransportista)
                .filter(Transportista::transportistaActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el transportista " + idTransportista));
        if (transporte.existeVehiculoPorPlaca(vehiculo.placaVehiculo())) {
            throw new ConflictoDominioException("Ya existe un vehículo con la placa " + vehiculo.placaVehiculo());
        }
        return transporte.guardarVehiculo(vehiculo);
    }

    @Override
    public List<Vehiculo> listarVehiculos() {
        return transporte.listarVehiculos();
    }
}
