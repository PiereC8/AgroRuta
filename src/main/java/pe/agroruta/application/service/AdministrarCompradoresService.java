package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import pe.agroruta.domain.model.Comprador;
import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.ConstanciaConsentimiento;
import pe.agroruta.domain.model.DocumentoNoEncontradoException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.RucObservadoException;
import pe.agroruta.domain.model.TipoComprador;
import pe.agroruta.domain.port.in.AdministrarCompradoresUseCase;
import pe.agroruta.domain.port.out.CompradorRepositoryPort;
import pe.agroruta.domain.port.out.ConstanciaConsentimientoPort;
import pe.agroruta.domain.port.out.DocumentoPort;

// RFF-04 (Catálogos): registrar, editar y listar compradores.
// Cómo: Comprador valida los datos y aquí se evita repetir el DNI/RUC.
public class AdministrarCompradoresService implements AdministrarCompradoresUseCase {

    private final CompradorRepositoryPort compradores;
    private final DocumentoPort documentos;
    private final ConstanciaConsentimientoPort constancias;
    private final Clock reloj;

    public AdministrarCompradoresService(CompradorRepositoryPort compradores, DocumentoPort documentos,
                                         ConstanciaConsentimientoPort constancias, Clock reloj) {
        this.compradores = compradores;
        this.documentos = documentos;
        this.constancias = constancias;
        this.reloj = reloj;
    }

    @Override
    public Comprador registrar(String nombreComprador, TipoComprador tipoComprador, String documentoComprador,
                               String telefonoComprador, String ciudadComprador, String correoComprador,
                               PermisoVerificacion permiso) {
        Comprador comprador = Comprador.nuevo(nombreComprador, tipoComprador, documentoComprador,
                telefonoComprador, ciudadComprador, correoComprador);
        if (comprador.documentoComprador() != null && compradores.existePorDocumento(comprador.documentoComprador())) {
            throw new ConflictoDominioException(
                    "Ya existe un comprador con el documento " + comprador.documentoComprador());
        }
        exigirMedio(permiso);
        Comprador guardado = compradores.guardar(verificar(
                comprador.conAutorizacion(permiso.autorizado() ? reloj.instant() : null), permiso));
        if (guardado.autorizacionDatosEn() != null) {
            constancias.guardar(ConstanciaConsentimiento.otorga(guardado.idComprador(), guardado.documentoComprador(),
                    permiso.medio(), permiso.registradoPor(), guardado.autorizacionDatosEn()));
        }
        return guardado;
    }

    @Override
    public Comprador actualizar(Long idComprador, String nombreComprador, TipoComprador tipoComprador,
                                String documentoComprador, String telefonoComprador, String ciudadComprador,
                                String correoComprador, PermisoVerificacion permiso) {
        Comprador actual = compradores.buscarPorId(idComprador)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el comprador " + idComprador));
        Comprador datos = Comprador.nuevo(nombreComprador, tipoComprador, documentoComprador, telefonoComprador,
                ciudadComprador, correoComprador);
        String documento = datos.documentoComprador();
        if (documento != null && !documento.equals(actual.documentoComprador())
                && compradores.existePorDocumento(documento)) {
            throw new ConflictoDominioException("Ya existe un comprador con el documento " + documento);
        }
        boolean mismoDocumento = documento != null && documento.equals(actual.documentoComprador());
        // La fecha de la autorización se conserva mientras siga siendo la misma persona.
        Instant autorizacion = !permiso.autorizado() ? null
                : mismoDocumento && actual.autorizacionDatosEn() != null ? actual.autorizacionDatosEn()
                : reloj.instant();
        // Solo se vuelve a preguntar si cambió el documento o el nombre, o si aún no estaba verificado.
        boolean igual = actual.documentoVerificadoEn() != null && mismoDocumento
                && datos.nombreComprador().equals(actual.nombreComprador());
        Comprador actualizado = new Comprador(idComprador, datos.nombreComprador(), datos.tipoComprador(), documento,
                datos.telefonoComprador(), datos.ciudadComprador(), datos.correoComprador(), actual.compradorActivo(),
                igual ? actual.documentoVerificadoEn() : null, autorizacion);
        boolean otorga = autorizacion != null && !autorizacion.equals(actual.autorizacionDatosEn());
        boolean retira = autorizacion == null && actual.autorizacionDatosEn() != null;
        if (otorga || retira) {
            exigirMedio(new PermisoVerificacion(true, false, permiso.medio(), permiso.registradoPor()));
        }
        if (!igual) {
            actualizado = verificar(actualizado, permiso);
        }
        compradores.actualizar(actualizado);
        // Ley 29733: si cambió la autorización, queda la constancia. Al retirarla se anota con el documento anterior.
        if (retira) {
            constancias.guardar(ConstanciaConsentimiento.retira(idComprador, actual.documentoComprador(),
                    permiso.medio(), permiso.registradoPor(), reloj.instant()));
        }
        if (otorga) {
            constancias.guardar(ConstanciaConsentimiento.otorga(idComprador, documento, permiso.medio(),
                    permiso.registradoPor(), autorizacion));
        }
        return actualizado;
    }

    @Override
    public ResultadoDocumento consultarDocumento(String documento, boolean autorizado) {
        String limpio = documento == null ? "" : documento.strip();
        if (!limpio.matches("\\d{8}|\\d{11}")) {
            throw new DominioException("El documento debe ser un DNI de 8 dígitos o un RUC de 11 dígitos");
        }
        if (!new PermisoVerificacion(autorizado, false).permiteConsultar(limpio)) {
            throw new DominioException("Para consultar a una persona, primero marca que autorizó usar sus datos");
        }
        return documentos.consultar(limpio);
    }

    /**
     * Primero se pregunta al padrón y recién se guarda: con el nombre oficial si lo encuentra. Si el padrón no
     * responde, o la persona no autorizó que se consulte, se guarda sin verificar para no detener la venta.
     */
    private Comprador verificar(Comprador comprador, PermisoVerificacion permiso) {
        if (!permiso.permiteConsultar(comprador.documentoComprador())) {
            return comprador;
        }
        ResultadoDocumento resultado = documentos.consultar(comprador.documentoComprador());
        if (resultado.verifica()) {
            if (resultado.observacionSunat() != null && !permiso.sinVerificar()) {
                throw new RucObservadoException(resultado.observacionSunat());
            }
            return comprador.verificado(resultado.nombre(), reloj.instant());
        }
        if (resultado.estado() == ResultadoDocumento.Estado.NO_ENCONTRADO && !permiso.sinVerificar()) {
            throw new DocumentoNoEncontradoException(comprador.documentoComprador());
        }
        return comprador;
    }

    @Override
    public List<ConstanciaConsentimiento> constancias(Long idComprador) {
        compradores.buscarPorId(idComprador)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el comprador " + idComprador));
        return constancias.deComprador(idComprador);
    }

    /** Para la constancia hace falta saber cómo autorizó la persona. */
    private static void exigirMedio(PermisoVerificacion permiso) {
        if (permiso.autorizado() && permiso.medio() == null) {
            throw new DominioException("Indica cómo autorizó la persona: en persona o por mensaje");
        }
    }

    @Override
    public List<Comprador> listar() {
        return compradores.listarActivos();
    }
}
