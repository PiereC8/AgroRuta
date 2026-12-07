package pe.agroruta.infrastructure.adapter.in.web;

/*
 * VÍAS BLOQUEADAS. ADAPTADOR DE ENTRADA (web):
 *   GET    /api/vias            -> Dueño y Operador: reportes vigentes (de todos los negocios, sin decir de quién)
 *   POST   /api/vias            -> Dueño y Operador: reportar un punto del mapa
 *   DELETE /api/vias/{id}       -> Dueño y Operador: «ya pasó» (solo los reportes propios)
 *   GET    /api/publico/vias    -> conductor, con el token de su enlace
 *   POST   /api/publico/vias    -> conductor: reporta donde está
 */

import java.time.Instant;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.ViaBloqueada;
import pe.agroruta.domain.port.in.AutenticarEnlaceUseCase;
import pe.agroruta.domain.port.in.ReportarViaUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;
import pe.agroruta.infrastructure.config.TenantContext;

@RestController
public class ViasController {

    private final ReportarViaUseCase vias;
    private final AutenticarEnlaceUseCase enlaces;

    public ViasController(ReportarViaUseCase vias, AutenticarEnlaceUseCase enlaces) {
        this.vias = vias;
        this.enlaces = enlaces;
    }

    public record PedidoVia(Double latitud, Double longitud, String tipo, String descripcion) {

        Coordenada punto() {
            if (latitud == null || longitud == null) {
                throw new DominioException("Falta el punto de la vía");
            }
            return new Coordenada(latitud, longitud);
        }

        TipoVia tipoVia() {
            try {
                return TipoVia.valueOf(tipo == null ? "" : tipo);
            } catch (IllegalArgumentException e) {
                throw new DominioException("Indica qué le pasa a la vía");
            }
        }
    }

    /** Quién reportó solo se ve en los reportes propios. */
    public record ViaRespuesta(Long idVia, double latitud, double longitud, TipoVia tipo, String tipoTexto,
                               String descripcion, ViaBloqueada.Origen origen, String reportadoPor,
                               Instant fechaReporte, Instant fechaVence, boolean propia) {

        static ViaRespuesta de(ViaBloqueada v, boolean propia) {
            return new ViaRespuesta(v.idVia(), v.punto().latitud(), v.punto().longitud(), v.tipo(),
                    v.tipo().etiqueta(), v.descripcion(), v.origen(), propia ? v.reportadoPor() : null,
                    v.fechaReporte(), v.fechaVence(), propia);
        }
    }

    @GetMapping("/api/vias")
    public List<ViaRespuesta> vigentes(@AuthenticationPrincipal DatosToken usuario) {
        return vias.vigentes(usuario.identificadorNegocio()).stream()
                .map(v -> ViaRespuesta.de(v.via(), v.propia())).toList();
    }

    @PostMapping("/api/vias")
    public ViaRespuesta reportar(@AuthenticationPrincipal DatosToken usuario, @RequestBody PedidoVia pedido) {
        return ViaRespuesta.de(vias.reportarDesdeNegocio(usuario.identificadorNegocio(), usuario.nombreUsuario(),
                pedido.punto(), pedido.tipoVia(), pedido.descripcion()), true);
    }

    @DeleteMapping("/api/vias/{idVia}")
    public void retirar(@AuthenticationPrincipal DatosToken usuario, @PathVariable Long idVia) {
        vias.retirar(usuario.identificadorNegocio(), idVia);
    }

    @GetMapping("/api/publico/vias")
    public List<ViaRespuesta> paraConductor(@RequestHeader(PublicoController.ENCABEZADO_TOKEN) String token) {
        SesionEnlace sesion = conductor(token);
        return vias.vigentes(sesion.identificadorNegocio()).stream()
                .map(v -> ViaRespuesta.de(v.via(), false)).toList();
    }

    @PostMapping("/api/publico/vias")
    public ViaRespuesta reportarConductor(@RequestHeader(PublicoController.ENCABEZADO_TOKEN) String token,
                                          @RequestBody PedidoVia pedido) {
        SesionEnlace sesion = conductor(token);
        return TenantContext.ejecutarEn(sesion.identificadorNegocio(),
                () -> ViaRespuesta.de(vias.reportarDesdeConductor(sesion.identificadorNegocio(), sesion.idEnvio(),
                        pedido.punto(), pedido.tipoVia(), pedido.descripcion()), false));
    }

    /** Solo el enlace del conductor sirve (el del comprador no reporta vías). */
    private SesionEnlace conductor(String token) {
        return enlaces.resolver(token).filter(s -> s.tipoEnlace() == TipoEnlace.CONDUCTOR)
                .orElseThrow(() -> new RecursoNoEncontradoException("El enlace no es válido o ya venció"));
    }
}
