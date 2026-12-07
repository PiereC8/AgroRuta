package pe.agroruta.infrastructure.adapter.in.web;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import pe.agroruta.domain.model.BoletaSunat;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.port.in.AutenticarEnlaceUseCase;
import pe.agroruta.domain.port.in.BoletaSunatUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;
import pe.agroruta.infrastructure.config.TenantContext;

/**
 * Boleta emitida a mano en SUNAT y registrada en AgroRuta. El Dueño o el Operador la registra desde Pagos; el
 * comprador la descarga desde su página de pago. El PDF llega en base64 dentro del JSON (pesa como mucho 2 MB).
 */
@RestController
public class BoletaSunatController {

    private final BoletaSunatUseCase boletas;
    private final AutenticarEnlaceUseCase enlaces;

    public BoletaSunatController(BoletaSunatUseCase boletas, AutenticarEnlaceUseCase enlaces) {
        this.boletas = boletas;
        this.enlaces = enlaces;
    }

    @GetMapping("/api/pagos/boletas-sunat")
    public List<BoletaRespuesta> listar() {
        return boletas.listar().stream().map(BoletaRespuesta::de).toList();
    }

    @GetMapping("/api/pagos/{idPago}/boleta-sunat")
    public BoletaRespuesta dePago(@PathVariable Long idPago) {
        return boletas.dePago(idPago).map(BoletaRespuesta::de).orElseThrow(
                () -> new RecursoNoEncontradoException("El pago " + idPago + " no tiene boleta de SUNAT registrada"));
    }

    @PostMapping("/api/pagos/{idPago}/boleta-sunat")
    @ResponseStatus(HttpStatus.CREATED)
    public BoletaRespuesta registrar(@PathVariable Long idPago, @RequestBody BoletaSolicitud solicitud,
                                     @AuthenticationPrincipal DatosToken usuario) {
        return BoletaRespuesta.de(boletas.registrar(idPago, solicitud.serie(), solicitud.numero(),
                solicitud.fechaEmision(), decodificar(solicitud.pdfBase64()), usuario.nombreUsuario()));
    }

    @GetMapping("/api/pagos/{idPago}/boleta-sunat.pdf")
    public ResponseEntity<byte[]> pdfDePago(@PathVariable Long idPago) {
        return ArchivoRespuesta.descarga(boletas.pdfDePago(idPago));
    }

    @GetMapping("/api/publico/pago/boleta-sunat")
    public BoletaRespuesta delComprador(@RequestHeader(PublicoController.ENCABEZADO_TOKEN) String token) {
        SesionEnlace sesion = sesion(token);
        return TenantContext.ejecutarEn(sesion.identificadorNegocio(), () -> boletas.delComprador(sesion))
                .map(BoletaRespuesta::de)
                .orElseThrow(() -> new RecursoNoEncontradoException("Este pedido todavía no tiene boleta"));
    }

    @GetMapping("/api/publico/pago/boleta-sunat.pdf")
    public ResponseEntity<byte[]> pdfDelComprador(@RequestHeader(PublicoController.ENCABEZADO_TOKEN) String token) {
        SesionEnlace sesion = sesion(token);
        return ArchivoRespuesta.descarga(
                TenantContext.ejecutarEn(sesion.identificadorNegocio(), () -> boletas.pdfDelComprador(sesion)));
    }

    private SesionEnlace sesion(String token) {
        return enlaces.resolver(token)
                .filter(s -> s.tipoEnlace() == TipoEnlace.COMPRADOR)
                .orElseThrow(() -> new RecursoNoEncontradoException("El enlace no es válido o ya venció"));
    }

    private static byte[] decodificar(String base64) {
        if (base64 == null || base64.isBlank()) {
            return new byte[0];
        }
        try {
            return Base64.getDecoder().decode(base64.strip());
        } catch (IllegalArgumentException e) {
            throw new DominioException("El archivo no llegó completo. Vuelve a adjuntarlo.");
        }
    }

    public record BoletaSolicitud(String serie, Integer numero, LocalDate fechaEmision, String pdfBase64) {
    }

    public record BoletaRespuesta(Long idPago, String numero, LocalDate fechaEmision, String usuarioRegistro,
                                  Instant fechaRegistro) {
        static BoletaRespuesta de(BoletaSunat b) {
            return new BoletaRespuesta(b.idPago(), b.numeroCompleto(), b.fechaEmision(), b.usuarioRegistro(),
                    b.fechaRegistro());
        }
    }
}
