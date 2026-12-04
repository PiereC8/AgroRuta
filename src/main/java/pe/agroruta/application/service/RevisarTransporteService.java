package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.domain.port.out.PadronTransportePort;
import pe.agroruta.domain.port.out.TransporteRepositoryPort;
import pe.agroruta.domain.port.out.VigenciaTransportePort;

// Integración (2), opción C: consulta el SOAT y la licencia, guarda el resultado con su fecha y una tarea
// los vuelve a revisar cada semana. Si el proveedor falla, se queda lo último guardado.
public class RevisarTransporteService implements RevisarTransporteUseCase {

    public static final Duration CADA_CUANTO = Duration.ofDays(7);

    private final TransporteRepositoryPort transporte;
    private final PadronTransportePort padron;
    private final VigenciaTransportePort vigencias;
    private final Clock reloj;

    public RevisarTransporteService(TransporteRepositoryPort transporte, PadronTransportePort padron,
                                    VigenciaTransportePort vigencias, Clock reloj) {
        this.transporte = transporte;
        this.padron = padron;
        this.vigencias = vigencias;
        this.reloj = reloj;
    }

    @Override
    public VigenciaDocumento revisarSoat(Long idVehiculo) {
        Vehiculo vehiculo = transporte.buscarVehiculo(idVehiculo)
                .filter(Vehiculo::vehiculoActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el vehículo " + idVehiculo));
        return guardar(VigenciaDocumento.Tipo.SOAT, idVehiculo, padron.soat(vehiculo.placaVehiculo()));
    }

    @Override
    public VigenciaDocumento revisarLicencia(Long idTransportista) {
        Transportista conductor = transporte.buscarTransportista(idTransportista)
                .filter(Transportista::transportistaActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el transportista " + idTransportista));
        if (conductor.dniTransportista() == null) {
            throw new DominioException("Registra el DNI del conductor para revisar su licencia");
        }
        return guardar(VigenciaDocumento.Tipo.LICENCIA, idTransportista,
                padron.licencia(conductor.dniTransportista()));
    }

    private VigenciaDocumento guardar(VigenciaDocumento.Tipo tipo, Long id, Optional<PadronTransportePort.Datos> datos) {
        Instant ahora = reloj.instant();
        VigenciaDocumento vigencia = datos
                .map(d -> new VigenciaDocumento(tipo, id, d.detalle(), d.vence(), d.estado(), d.simulado(), ahora))
                .orElseGet(() -> VigenciaDocumento.noEncontrado(tipo, id, padron.simulado(), ahora));
        vigencias.guardar(vigencia);
        return vigencia;
    }

    @Override
    public int revisarAntiguas(int maximo) {
        Instant limite = reloj.instant().minus(CADA_CUANTO);
        Map<Long, VigenciaDocumento> soats = vigencias.todas(VigenciaDocumento.Tipo.SOAT);
        Map<Long, VigenciaDocumento> licencias = vigencias.todas(VigenciaDocumento.Tipo.LICENCIA);
        int revisados = 0;
        try {
            for (Vehiculo vehiculo : transporte.listarVehiculos()) {
                if (revisados >= maximo) {
                    return revisados;
                }
                if (antigua(soats.get(vehiculo.idVehiculo()), limite)) {
                    revisarSoat(vehiculo.idVehiculo());
                    revisados++;
                }
            }
            for (Transportista conductor : transporte.listarTransportistas()) {
                if (revisados >= maximo) {
                    return revisados;
                }
                if (conductor.dniTransportista() != null
                        && antigua(licencias.get(conductor.idTransportista()), limite)) {
                    revisarLicencia(conductor.idTransportista());
                    revisados++;
                }
            }
        } catch (ServicioExternoNoDisponibleException e) {
            // El proveedor no responde: se deja lo guardado y se intenta en la próxima vuelta.
            return revisados;
        }
        return revisados;
    }

    private static boolean antigua(VigenciaDocumento vigencia, Instant limite) {
        return vigencia == null || vigencia.revisadoEn().isBefore(limite);
    }

    @Override
    public Map<Long, VigenciaDocumento> vigencias(VigenciaDocumento.Tipo tipo) {
        return vigencias.todas(tipo);
    }
}
