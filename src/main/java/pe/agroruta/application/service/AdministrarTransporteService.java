package pe.agroruta.application.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.ConstanciaConductor;
import pe.agroruta.domain.model.DocumentoNoEncontradoException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.port.in.AdministrarTransporteUseCase;
import pe.agroruta.domain.port.out.DocumentoPort;
import pe.agroruta.domain.port.out.TransporteRepositoryPort;

// RFF-04: registrar y listar transportistas y vehículos.
// Cómo: el vehículo debe ser de un transportista activo; ni la placa ni el DNI del conductor se pueden repetir.
// DNI del conductor: si él lo autoriza (Ley 29733), se comprueba en RENIEC antes de guardar, como con los compradores.
public class AdministrarTransporteService implements AdministrarTransporteUseCase {

    private final TransporteRepositoryPort transporte;
    private final DocumentoPort documentos;
    private final Clock reloj;

    public AdministrarTransporteService(TransporteRepositoryPort transporte, DocumentoPort documentos, Clock reloj) {
        this.transporte = transporte;
        this.documentos = documentos;
        this.reloj = reloj;
    }

    @Override
    public Transportista registrarTransportista(String nombreTransportista, String telefonoTransportista,
                                                String dniTransportista, PermisoVerificacion permiso) {
        Transportista nuevo = Transportista.nuevo(nombreTransportista, telefonoTransportista, dniTransportista);
        exigirDniLibre(nuevo.dniTransportista(), null);
        boolean autoriza = permiso.autorizado() && nuevo.dniTransportista() != null;
        if (autoriza) {
            exigirMedio(permiso);
        }
        // Primero verificar, después guardar.
        Transportista guardado = transporte.guardarTransportista(
                verificar(nuevo.conAutorizacion(autoriza ? reloj.instant() : null), permiso));
        if (autoriza) {
            transporte.guardarConstancia(ConstanciaConductor.otorga(guardado.idTransportista(),
                    guardado.dniTransportista(), permiso.medio(), permiso.registradoPor(),
                    guardado.autorizacionDatosEn()));
        }
        return guardado;
    }

    // Corrige el nombre, el teléfono (al que se le manda el enlace por WhatsApp) o el DNI. Sus vehículos no cambian.
    @Override
    public Transportista editarTransportista(Long idTransportista, String nombreTransportista,
                                             String telefonoTransportista, String dniTransportista,
                                             PermisoVerificacion permiso) {
        Transportista actual = transporte.buscarTransportista(idTransportista)
                .filter(Transportista::transportistaActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el transportista " + idTransportista));
        Transportista datos = new Transportista(actual.idTransportista(), nombreTransportista,
                telefonoTransportista, actual.transportistaActivo(), dniTransportista);
        String dni = datos.dniTransportista();
        exigirDniLibre(dni, idTransportista);
        boolean mismoDni = dni != null && dni.equals(actual.dniTransportista());
        // La autorización es de una persona: se conserva mientras sea el mismo DNI; si cambia, se pide otra vez.
        Instant autorizacion = !permiso.autorizado() || dni == null ? null
                : mismoDni && actual.autorizacionDatosEn() != null ? actual.autorizacionDatosEn()
                : reloj.instant();
        // Solo se vuelve a preguntar a RENIEC si cambió el DNI o el nombre, o si aún no estaba verificado.
        boolean igual = actual.dniVerificadoEn() != null && mismoDni
                && datos.nombreTransportista().equals(actual.nombreTransportista());
        Transportista editado = new Transportista(idTransportista, datos.nombreTransportista(),
                datos.telefonoTransportista(), actual.transportistaActivo(), dni,
                igual ? actual.dniVerificadoEn() : null, autorizacion);
        // Autorización nueva: antes no la había o es otro DNI (otra persona).
        boolean otorga = autorizacion != null && (!mismoDni || actual.autorizacionDatosEn() == null);
        // Si solo se borró el DNI no hay retiro: ya no queda dato que consultar.
        boolean retira = !permiso.autorizado() && actual.autorizacionDatosEn() != null;
        if (otorga || retira) {
            exigirMedio(permiso);
        }
        if (!igual) {
            editado = verificar(editado, permiso);
        }
        transporte.actualizarTransportista(editado);
        // Ley 29733: si cambió la autorización, queda la constancia. Al retirarla se anota con el DNI anterior.
        if (retira) {
            transporte.guardarConstancia(ConstanciaConductor.retira(idTransportista, actual.dniTransportista(),
                    permiso.medio(), permiso.registradoPor(), reloj.instant()));
        }
        if (otorga) {
            transporte.guardarConstancia(ConstanciaConductor.otorga(idTransportista, dni, permiso.medio(),
                    permiso.registradoPor(), autorizacion));
        }
        return editado;
    }

    @Override
    public ResultadoDocumento consultarDni(String dni, boolean autorizado) {
        String limpio = dni == null ? "" : dni.strip();
        if (!limpio.matches("\\d{8}")) {
            throw new DominioException("El DNI del conductor tiene 8 dígitos");
        }
        if (!autorizado) {
            throw new DominioException("Para consultar a RENIEC, primero marca que el conductor autorizó");
        }
        return documentos.consultar(limpio);
    }

    @Override
    public List<ConstanciaConductor> constancias(Long idTransportista) {
        transporte.buscarTransportista(idTransportista)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el transportista " + idTransportista));
        return transporte.constanciasDe(idTransportista);
    }

    /**
     * Pregunta a RENIEC y devuelve al conductor con el nombre oficial si lo encuentra. Si RENIEC no responde, o el
     * conductor no autorizó, se guarda sin verificar para no detener el trabajo.
     */
    private Transportista verificar(Transportista conductor, PermisoVerificacion permiso) {
        if (conductor.dniTransportista() == null || !permiso.autorizado()) {
            return conductor;
        }
        ResultadoDocumento resultado = documentos.consultar(conductor.dniTransportista());
        if (resultado.verifica()) {
            return conductor.verificado(resultado.nombre(), reloj.instant());
        }
        // No existe: se avisa (puede estar mal escrito), salvo que el usuario ya aceptó guardarlo sin verificar.
        if (resultado.estado() == ResultadoDocumento.Estado.NO_ENCONTRADO && !permiso.sinVerificar()) {
            throw new DocumentoNoEncontradoException(conductor.dniTransportista());
        }
        return conductor;
    }

    /** Para la constancia hace falta saber cómo autorizó (o retiró) el conductor. */
    private static void exigirMedio(PermisoVerificacion permiso) {
        if (permiso.medio() == null) {
            throw new DominioException("Indica cómo autorizó el conductor: en persona o por mensaje");
        }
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
