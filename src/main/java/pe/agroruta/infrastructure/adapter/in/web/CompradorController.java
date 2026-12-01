package pe.agroruta.infrastructure.adapter.in.web;

import java.util.List;

import org.springframework.http.HttpStatus;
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
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.TipoComprador;
import pe.agroruta.domain.port.in.AdministrarCompradoresUseCase;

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
    public CompradorRespuesta registrar(@Valid @RequestBody CompradorSolicitud solicitud) {
        return CompradorRespuesta.de(compradores.registrar(solicitud.nombreComprador(), solicitud.tipoComprador(),
                solicitud.documentoComprador(), solicitud.telefonoComprador(), solicitud.ciudadComprador(),
                solicitud.correoComprador(), solicitud.permiso()));
    }

    /** Lo que dicen RENIEC o SUNAT. Por POST para que el número no quede en las direcciones. */
    @PostMapping("/consultar-documento")
    public ResultadoDocumento consultarDocumento(@Valid @RequestBody DocumentoSolicitud solicitud) {
        return compradores.consultarDocumento(solicitud.documento(), solicitud.autorizado());
    }

    @PutMapping("/{idComprador}")
    public CompradorRespuesta actualizar(@PathVariable Long idComprador,
                                         @Valid @RequestBody CompradorSolicitud solicitud) {
        return CompradorRespuesta.de(compradores.actualizar(idComprador, solicitud.nombreComprador(),
                solicitud.tipoComprador(), solicitud.documentoComprador(), solicitud.telefonoComprador(),
                solicitud.ciudadComprador(), solicitud.correoComprador(), solicitud.permiso()));
    }

    @GetMapping
    public List<CompradorRespuesta> listar() {
        return compradores.listar().stream().map(CompradorRespuesta::de).toList();
    }

    public record CompradorSolicitud(@NotBlank String nombreComprador, @NotNull TipoComprador tipoComprador,
                                     String documentoComprador, String telefonoComprador,
                                     @NotBlank String ciudadComprador, String correoComprador,
                                     boolean sinVerificar, boolean autorizado) {
        PermisoVerificacion permiso() {
            return new PermisoVerificacion(autorizado, sinVerificar);
        }
    }

    public record DocumentoSolicitud(@NotBlank String documento, boolean autorizado) {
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
