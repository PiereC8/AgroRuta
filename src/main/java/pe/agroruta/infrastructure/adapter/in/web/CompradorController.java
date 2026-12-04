package pe.agroruta.infrastructure.adapter.in.web;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.agroruta.domain.model.Comprador;
import pe.agroruta.domain.model.ConstanciaConsentimiento;
import pe.agroruta.domain.model.MedioConsentimiento;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.TipoComprador;
import pe.agroruta.domain.port.in.AdministrarCompradoresUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

// RFF-04: API /api/compradores (registrar, editar y listar).
@RestController
@RequestMapping("/api/compradores")
public class CompradorController {

    private final AdministrarCompradoresUseCase compradores;

    public CompradorController(AdministrarCompradoresUseCase compradores) {
        this.compradores = compradores;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CompradorRespuesta registrar(@Valid @RequestBody CompradorSolicitud solicitud,
                                        @AuthenticationPrincipal DatosToken usuario) {
        return CompradorRespuesta.de(compradores.registrar(solicitud.nombreComprador(), solicitud.tipoComprador(),
                solicitud.documentoComprador(), solicitud.telefonoComprador(), solicitud.ciudadComprador(),
                solicitud.correoComprador(), solicitud.permiso(usuario)));
    }

    /** Lo que dicen RENIEC o SUNAT. Por POST para que el número no quede en las direcciones. */
    @PostMapping("/consultar-documento")
    public ConsultaRespuesta consultarDocumento(@Valid @RequestBody DocumentoSolicitud solicitud) {
        return ConsultaRespuesta.de(compradores.consultarDocumento(solicitud.documento(), solicitud.autorizado()),
                solicitud.nombreEscrito(), solicitud.ciudad());
    }

    @PutMapping("/{idComprador}")
    public CompradorRespuesta actualizar(@PathVariable Long idComprador,
                                         @Valid @RequestBody CompradorSolicitud solicitud,
                                         @AuthenticationPrincipal DatosToken usuario) {
        return CompradorRespuesta.de(compradores.actualizar(idComprador, solicitud.nombreComprador(),
                solicitud.tipoComprador(), solicitud.documentoComprador(), solicitud.telefonoComprador(),
                solicitud.ciudadComprador(), solicitud.correoComprador(), solicitud.permiso(usuario)));
    }

    /** Ley 29733: las constancias de autorización del comprador, de la más nueva a la más vieja. */
    @GetMapping("/{idComprador}/constancias")
    public List<ConstanciaRespuesta> constancias(@PathVariable Long idComprador) {
        return compradores.constancias(idComprador).stream().map(ConstanciaRespuesta::de).toList();
    }

    @GetMapping
    public List<CompradorRespuesta> listar() {
        return compradores.listar().stream().map(CompradorRespuesta::de).toList();
    }

    public record CompradorSolicitud(@NotBlank String nombreComprador, @NotNull TipoComprador tipoComprador,
                                     String documentoComprador, String telefonoComprador,
                                     @NotBlank String ciudadComprador, String correoComprador,
                                     boolean sinVerificar, boolean autorizado, MedioConsentimiento medio) {
        PermisoVerificacion permiso(DatosToken usuario) {
            return new PermisoVerificacion(autorizado, sinVerificar, medio,
                    usuario == null ? null : usuario.nombreUsuario());
        }
    }

    /** nombreEscrito y ciudad son opcionales: sirven para decir si coinciden con lo oficial. */
    public record DocumentoSolicitud(@NotBlank String documento, boolean autorizado, String nombreEscrito,
                                     String ciudad) {
    }

    /**
     * Lo que dijo el padrón y qué se revisó. nombreCoincide y localEnCiudad son null cuando no hay con qué comparar;
     * observacionSunat es null si el RUC está ACTIVO y HABIDO (o si es DNI).
     */
    public record ConsultaRespuesta(ResultadoDocumento.Estado estado, String nombre, String estadoSunat,
                                    String condicionSunat, String ciudad, boolean simulado,
                                    ResultadoDocumento.Representante representante,
                                    List<ResultadoDocumento.Local> locales, Boolean nombreCoincide,
                                    String observacionSunat, Boolean localEnCiudad) {
        static ConsultaRespuesta de(ResultadoDocumento r, String nombreEscrito, String ciudad) {
            return new ConsultaRespuesta(r.estado(), r.nombre(), r.estadoSunat(), r.condicionSunat(), r.ciudad(),
                    r.simulado(), r.representante(), r.locales(), r.nombreCoincide(nombreEscrito),
                    r.observacionSunat(), r.tieneLocalEn(ciudad));
        }
    }

    public record ConstanciaRespuesta(String accion, String documento, String versionTexto, String texto,
                                      MedioConsentimiento medio, String registradaPor, Instant registradaEn) {
        static ConstanciaRespuesta de(ConstanciaConsentimiento c) {
            return new ConstanciaRespuesta(c.accion().name(), c.documento(), c.versionTexto(), c.texto(), c.medio(),
                    c.registradaPor(), c.registradaEn());
        }
    }

    public record CompradorRespuesta(Long idComprador, String nombreComprador, TipoComprador tipoComprador,
                                     String documentoComprador, String telefonoComprador, String ciudadComprador,
                                     String correoComprador, boolean verificado, boolean autorizado) {
        static CompradorRespuesta de(Comprador comprador) {
            return new CompradorRespuesta(comprador.idComprador(), comprador.nombreComprador(),
                    comprador.tipoComprador(), comprador.documentoComprador(), comprador.telefonoComprador(),
                    comprador.ciudadComprador(), comprador.correoComprador(),
                    comprador.documentoVerificadoEn() != null, comprador.autorizacionDatosEn() != null);
        }
    }
}
