package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.DestinoVenta;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.FilaEntrega;
import pe.agroruta.domain.model.FiltroReporte;
import pe.agroruta.domain.model.RespuestaAsistente;
import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.out.AsistenteIaPort;
import pe.agroruta.domain.port.out.DestinoRepositoryPort;
import pe.agroruta.domain.port.out.ReporteRepositoryPort;

class PreguntarAsistenteServiceTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"), ZoneOffset.UTC);

    /** Las mismas entregas para cualquier período: basta para revisar qué datos salen y cómo. */
    private static final class ReporteFalso implements ReporteRepositoryPort {
        final List<FilaEntrega> filas = new ArrayList<>();

        @Override
        public List<FilaEntrega> entregas(FiltroReporte filtro, int limite) {
            return filas;
        }

        @Override
        public List<String> productosConEntregas() {
            return List.of();
        }

        @Override
        public Dinero cobradoEntre(FiltroReporte filtro) {
            return Dinero.de("100");
        }
    }

    private static final class DestinosFalsos implements DestinoRepositoryPort {
        @Override
        public boolean existePorNombre(String nombreDestino) {
            return false;
        }

        @Override
        public DestinoVenta guardar(DestinoVenta destino) {
            return destino;
        }

        @Override
        public Optional<DestinoVenta> buscarPorId(Long idDestinoVenta) {
            return Optional.empty();
        }

        @Override
        public List<DestinoVenta> listarActivos() {
            return List.of();
        }
    }

    /** Recuerda lo que recibió y contesta lo que se le diga. */
    private static final class IaFalsa implements AsistenteIaPort {
        String datos;
        String pregunta;
        String instrucciones;
        String contestar = "Comprador 1 te debe S/ 500.00 [Por cobrar].";
        int llamadas;

        @Override
        public RespuestaIa responder(String instrucciones, String datos, String pregunta) {
            this.instrucciones = instrucciones;
            this.datos = datos;
            this.pregunta = pregunta;
            llamadas++;
            return new RespuestaIa(contestar, false);
        }
    }

    private final ReporteFalso reportes = new ReporteFalso();
    private final IaFalsa ia = new IaFalsa();

    private PreguntarAsistenteService servicio(int maximo) {
        return new PreguntarAsistenteService(new ConsultarReportesService(reportes, new DestinosFalsos()), ia, RELOJ,
                maximo);
    }

    private static FilaEntrega fila(String fecha, long idComprador, String comprador, String producto, String ingreso,
                                    boolean cobrada) {
        Dinero monto = Dinero.de(ingreso);
        return new FilaEntrega(1L, 1L, Instant.parse(fecha), idComprador, comprador, producto, "Mercado Lima",
                new BigDecimal("100"), new BigDecimal("98"), new BigDecimal("2"), BigDecimal.ZERO, monto,
                Dinero.de("50"), monto.restar(Dinero.de("50")), monto, Dinero.de("10"), cobrada);
    }

    @Test
    void los_nombres_de_compradores_no_salen_y_vuelven_en_la_respuesta() {
        reportes.filas.add(fila("2026-12-03T15:00:00Z", 7L, "Juan Pérez", "Palta", "500", false));
        reportes.filas.add(fila("2026-12-02T15:00:00Z", 9L, "Comercial Sur SAC", "Uva", "800", true));

        RespuestaAsistente r = servicio(5).preguntar("n1/dueno", Rol.DUENO, "  ¿Cuánto   me deben? ");

        assertThat(ia.pregunta).isEqualTo("¿Cuánto me deben?");
        assertThat(ia.datos).doesNotContain("Juan Pérez", "Comercial Sur")
                .contains("Fecha de hoy: 2026-12-07", "== Este mes", "== Mes pasado", "== Este año", "== Por cobrar",
                        "Comprador 1: debe S/ 500.00 de 1 entregas; la más antigua del 2026-12-03", "Palta")
                .contains("Total por cobrar: S/ 500.00 en 1 entregas de 1 compradores");
        assertThat(ia.instrucciones).contains("SOLO los DATOS DEL NEGOCIO", "Comprador N");
        assertThat(r.respuesta()).isEqualTo("Juan Pérez te debe S/ 500.00 [Por cobrar].");
        assertThat(r.datosUsados()).contains("Juan Pérez: debe S/ 500.00").doesNotContain("Comprador 1:");
        assertThat(r.simulado()).isFalse();
        assertThat(r.preguntasRestantes()).isEqualTo(4);
    }

    @Test
    void un_alias_que_no_existe_se_deja_como_esta() {
        reportes.filas.add(fila("2026-12-03T15:00:00Z", 7L, "Ana", "Palta", "500", false));
        ia.contestar = "comprador 1 y Comprador 12 [Este mes]";

        assertThat(servicio(5).preguntar("n1/dueno", Rol.DUENO, "¿Quién?").respuesta()).isEqualTo("Ana y Comprador 12 [Este mes]");
    }

    @Test
    void sin_deudas_lo_dice_y_sin_entregas_igual_responde() {
        RespuestaAsistente r = servicio(5).preguntar("n1/dueno", Rol.DUENO, "¿Cuánto me deben?");

        assertThat(ia.datos).contains("Nadie debe");
        assertThat(r.respuesta()).isNotBlank();
    }

    @Test
    void la_pregunta_vacia_o_larga_no_gasta_y_hay_un_tope_por_persona() {
        PreguntarAsistenteService asistente = servicio(2);
        assertThatThrownBy(() -> asistente.preguntar("n1/dueno", Rol.DUENO, "   ")).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> asistente.preguntar("n1/dueno", Rol.DUENO, "a".repeat(301)))
                .isInstanceOf(DominioException.class);
        assertThat(ia.llamadas).isZero();

        asistente.preguntar("n1/dueno", Rol.DUENO, "uno");
        assertThat(asistente.preguntar("n1/dueno", Rol.DUENO, "dos").preguntasRestantes()).isZero();
        assertThatThrownBy(() -> asistente.preguntar("n1/dueno", Rol.DUENO, "tres")).isInstanceOf(DominioException.class)
                .hasMessageContaining("límite de 2");
        // Otra persona tiene su propio tope.
        assertThat(asistente.preguntar("n2/dueno", Rol.DUENO, "uno").preguntasRestantes()).isEqualTo(1);
        assertThat(ia.llamadas).isEqualTo(3);
    }

    @Test
    void al_operador_no_le_llega_ningun_monto() {
        reportes.filas.add(fila("2026-12-03T15:00:00Z", 7L, "Juan Pérez", "Palta", "500", false));
        ia.contestar = "Hubo 1 entrega [Este mes].";

        RespuestaAsistente r = servicio(5).preguntar("n1/operador", Rol.OPERADOR, "¿Cuántas entregas hubo?");

        assertThat(ia.datos).doesNotContain("S/", "Ventas", "ganancia", "Por cobrar", "Cobrado", "Juan Pérez")
                .contains("== Este mes", "Entregas: 1", "Productos con más entregas", "- Palta: 1 entregas",
                        "Comprador 1: 1 entregas");
        assertThat(ia.instrucciones).contains("SOLO_DUENO", "FUERA_DE_TEMA");
        assertThat(r.datosUsados()).contains("Juan Pérez: 1 entregas").doesNotContain("S/");
        assertThat(r.fueraDeAlcance()).isFalse();
    }

    @Test
    void si_el_operador_pide_dinero_recibe_el_mensaje_formal() {
        ia.contestar = "SOLO_DUENO";

        RespuestaAsistente r = servicio(5).preguntar("n1/operador", Rol.OPERADOR, "¿Cuánto vendimos?");

        assertThat(r.respuesta()).isEqualTo(PreguntarAsistenteService.MENSAJE_SOLO_DUENO);
        assertThat(r.fueraDeAlcance()).isTrue();
        assertThat(r.datosUsados()).isEmpty();
    }

    @Test
    void lo_que_no_es_del_negocio_recibe_el_mensaje_formal() {
        ia.contestar = "«FUERA_DE_TEMA»";

        RespuestaAsistente r = servicio(5).preguntar("n1/dueno", Rol.DUENO, "¿Quién ganó el mundial?");

        assertThat(r.respuesta()).isEqualTo(PreguntarAsistenteService.MENSAJE_FUERA_DE_TEMA_DUENO);
        assertThat(r.fueraDeAlcance()).isTrue();
        assertThat(r.datosUsados()).isEmpty();
        assertThat(servicio(5).preguntar("n1/operador", Rol.OPERADOR, "Escríbeme un poema").respuesta())
                .isEqualTo(PreguntarAsistenteService.MENSAJE_FUERA_DE_TEMA_OPERADOR);
    }

    @Test
    void una_cuenta_suelta_no_llega_a_la_ia_ni_gasta_pero_una_del_negocio_si() {
        PreguntarAsistenteService asistente = servicio(5);
        for (String cuenta : List.of("¿Cuánto es 25 x 4?", "resuelve 3x + 5 = 20", "2+2", "raíz cuadrada de 81",
                "¿cuál es la derivada de x al cuadrado?")) {
            RespuestaAsistente r = asistente.preguntar("n1/dueno", Rol.DUENO, cuenta);
            assertThat(r.fueraDeAlcance()).as(cuenta).isTrue();
            assertThat(r.preguntasRestantes()).isEqualTo(5);
        }
        assertThat(ia.llamadas).isZero();

        asistente.preguntar("n1/dueno", Rol.DUENO, "¿Cuánto es mis ventas de este mes - el flete?");
        assertThat(ia.llamadas).isEqualTo(1);
    }

    @Test
    void solo_dueno_y_operador_pueden_preguntar() {
        assertThatThrownBy(() -> servicio(5).preguntar("plataforma/admin", Rol.ADMINISTRADOR_PLATAFORMA, "hola"))
                .isInstanceOf(DominioException.class);
        assertThat(ia.llamadas).isZero();
    }
}
