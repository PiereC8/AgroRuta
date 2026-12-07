package pe.agroruta.infrastructure.adapter.in.web;

/*
 * ASISTENTE. ADAPTADOR DE ENTRADA (web). Dueño y Operador (lo exige la seguridad); el rol sale del token, no de lo que
 * mande la página. Las preguntas y los textos van por POST para que no queden en la dirección ni en los registros.
 *   POST /api/asistente              pregunta libre sobre los datos del negocio
 *   POST /api/asistente/lote         registro por voz o texto libre: devuelve un borrador del lote (no guarda)
 *   GET  /api/asistente/hoy-conviene «Hoy conviene vender» (solo Dueño)
 *   GET  /api/asistente/alertas      resumen de alertas
 */

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.agroruta.domain.model.BorradorLote;
import pe.agroruta.domain.model.RecomendacionVenta;
import pe.agroruta.domain.model.ResumenAlertas;
import pe.agroruta.domain.model.RespuestaAsistente;
import pe.agroruta.domain.port.in.InterpretarLoteUseCase;
import pe.agroruta.domain.port.in.PreguntarAsistenteUseCase;
import pe.agroruta.domain.port.in.RecomendarVentaUseCase;
import pe.agroruta.domain.port.in.ResumirAlertasUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

@RestController
@RequestMapping("/api/asistente")
public class AsistenteController {

    public record Pregunta(String pregunta) {
    }

    public record TextoLote(String texto) {
    }

    public record BorradorRespuesta(String productoLote, BigDecimal cantidadKg, LocalDate fechaCosecha,
                                    String chacraOrigen, boolean completo, boolean conIa) {
        static BorradorRespuesta de(BorradorLote b) {
            return new BorradorRespuesta(b.productoLote(), b.cantidadKg(), b.fechaCosecha(), b.chacraOrigen(),
                    b.completo(), b.conIa());
        }
    }

    public record SugerenciaRespuesta(Long idLote, String producto, BigDecimal kgDisponibles, long dias,
                                      boolean urgente, String destino, BigDecimal precioPorKg, BigDecimal fletePorKg,
                                      BigDecimal gananciaNeta) {
        static SugerenciaRespuesta de(RecomendacionVenta.Sugerencia s) {
            return new SugerenciaRespuesta(s.idLote(), s.producto(), s.kgDisponibles(), s.dias(), s.urgente(),
                    s.destino(), s.precioPorKg().monto(), s.fletePorKg() == null ? null : s.fletePorKg().monto(),
                    s.gananciaNeta().monto());
        }
    }

    public record RecomendacionRespuesta(List<SugerenciaRespuesta> sugerencias, String explicacion, boolean simulado,
                                         Instant generado) {
    }

    public record AlertaRespuesta(String prioridad, String tema, String texto, String enlace) {
    }

    public record AlertasRespuesta(List<AlertaRespuesta> alertas, String resumen, boolean simulado, Instant generado) {
    }

    private final PreguntarAsistenteUseCase asistente;
    private final InterpretarLoteUseCase interpretarLote;
    private final RecomendarVentaUseCase recomendarVenta;
    private final ResumirAlertasUseCase resumirAlertas;

    public AsistenteController(PreguntarAsistenteUseCase asistente, InterpretarLoteUseCase interpretarLote,
                               RecomendarVentaUseCase recomendarVenta, ResumirAlertasUseCase resumirAlertas) {
        this.asistente = asistente;
        this.interpretarLote = interpretarLote;
        this.recomendarVenta = recomendarVenta;
        this.resumirAlertas = resumirAlertas;
    }

    @PostMapping
    public RespuestaAsistente preguntar(@AuthenticationPrincipal DatosToken usuario, @RequestBody Pregunta pregunta) {
        return asistente.preguntar(quien(usuario), usuario.rolUsuario(), pregunta.pregunta());
    }

    @PostMapping("/lote")
    public BorradorRespuesta lote(@AuthenticationPrincipal DatosToken usuario, @RequestBody TextoLote texto) {
        return BorradorRespuesta.de(interpretarLote.interpretar(quien(usuario), texto.texto()));
    }

    @GetMapping("/hoy-conviene")
    public RecomendacionRespuesta hoyConviene(@AuthenticationPrincipal DatosToken usuario) {
        RecomendacionVenta r = recomendarVenta.recomendar(usuario.identificadorNegocio());
        return new RecomendacionRespuesta(r.sugerencias().stream().map(SugerenciaRespuesta::de).toList(),
                r.explicacion(), r.simulado(), r.generado());
    }

    @GetMapping("/alertas")
    public AlertasRespuesta alertas(@AuthenticationPrincipal DatosToken usuario) {
        ResumenAlertas r = resumirAlertas.resumir(usuario.identificadorNegocio(), usuario.rolUsuario());
        return new AlertasRespuesta(r.alertas().stream()
                .map(a -> new AlertaRespuesta(a.prioridad().name(), a.tema(), a.texto(), a.enlace())).toList(),
                r.resumen(), r.simulado(), r.generado());
    }

    private static String quien(DatosToken usuario) {
        return usuario.identificadorNegocio() + "/" + usuario.nombreUsuario();
    }
}
