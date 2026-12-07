package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.CobrosPendientes;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.EnvioEnCurso;
import pe.agroruta.domain.model.EnvioEnMapa;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.EstadoLote;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.LoteConStock;
import pe.agroruta.domain.model.MapaClima;
import pe.agroruta.domain.model.PanoramaClima;
import pe.agroruta.domain.model.Panel;
import pe.agroruta.domain.model.ResumenAlertas;
import pe.agroruta.domain.model.ResumenAlertas.Alerta;
import pe.agroruta.domain.model.ResumenAlertas.Prioridad;
import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.ViaBloqueada;
import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.port.in.ConsultarLotesUseCase;
import pe.agroruta.domain.port.in.ConsultarPanelUseCase;
import pe.agroruta.domain.port.in.ReportarViaUseCase;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.domain.port.in.VerMapaClimaUseCase;
import pe.agroruta.domain.port.out.AsistenteIaPort;

class ResumirAlertasServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");
    private static final Clock RELOJ = Clock.fixed(AHORA, ZoneOffset.UTC);
    /** Un punto de la Panamericana Sur, cerca de Tacna. */
    private static final Coordenada RUTA = new Coordenada(-17.80, -70.50);

    private final ConsultarPanelUseCase panel = mock(ConsultarPanelUseCase.class);
    private final VerMapaClimaUseCase mapaClima = mock(VerMapaClimaUseCase.class);
    private final ReportarViaUseCase vias = mock(ReportarViaUseCase.class);
    private final RevisarTransporteUseCase transporte = mock(RevisarTransporteUseCase.class);
    private final ConsultarLotesUseCase lotes = mock(ConsultarLotesUseCase.class);
    private final AsistenteIaPort ia = mock(AsistenteIaPort.class);
    private final ResumirAlertasService servicio = new ResumirAlertasService(panel, mapaClima, vias, transporte, lotes,
            ia, RELOJ);

    @BeforeEach
    void preparar() {
        when(mapaClima.mapa()).thenReturn(new MapaClima(PanoramaClima.sinDatos(), List.of()));
        when(panel.consultar(any())).thenReturn(panel(List.of(), new CobrosPendientes(Dinero.CERO, 0)));
        when(ia.responder(anyString(), anyString(), anyString())).thenReturn(new RespuestaIa("Atiende la vía.", false));
    }

    private static Panel panel(List<EnvioEnCurso> envios, CobrosPendientes cobros) {
        return new Panel(YearMonth.of(2026, 12), Dinero.CERO, Dinero.CERO, BigDecimal.ZERO, BigDecimal.ZERO,
                Dinero.CERO, envios, cobros, List.of());
    }

    private static EnvioEnMapa envio(long id, int nivelClima) {
        return new EnvioEnMapa(id, EstadoEnvio.EN_RUTA, "Mercado Tacna", new Coordenada(-18.01, -70.25), null,
                List.of(new Coordenada(-17.70, -70.60), RUTA), nivelClima);
    }

    private static ReportarViaUseCase.ViaVista via(Coordenada punto) {
        return new ReportarViaUseCase.ViaVista(ViaBloqueada.nueva("n1", punto, TipoVia.HUAICO, null,
                ViaBloqueada.Origen.NEGOCIO, null, "ana", AHORA), true);
    }

    /** Un envío programado hace 5 horas, cobros pendientes y un lote de hace 10 días. */
    private void negocioConDeTodo() {
        when(panel.consultar(any())).thenReturn(panel(
                List.of(new EnvioEnCurso(7L, EstadoEnvio.PROGRAMADO, "Mercado Lima", "Comprador", BigDecimal.TEN,
                        AHORA.minusSeconds(5 * 3600))),
                new CobrosPendientes(Dinero.de("800"), 2)));
        when(lotes.listar(anyInt(), anyInt())).thenReturn(List.of(new LoteConStock(new Lote(1L, "Palta",
                new BigDecimal("100"), LocalDate.of(2026, 11, 27), "Chacra Norte", EstadoLote.REGISTRADO, "ana", AHORA),
                BigDecimal.ZERO)));
        when(transporte.vigencias(VigenciaDocumento.Tipo.SOAT)).thenReturn(Map.of(3L, new VigenciaDocumento(
                VigenciaDocumento.Tipo.SOAT, 3L, null, LocalDate.of(2026, 12, 1), "VIGENTE", false, AHORA)));
    }

    @Test
    void ordena_de_alta_a_baja_y_el_dueno_ve_los_cobros() {
        negocioConDeTodo();
        when(mapaClima.mapa()).thenReturn(new MapaClima(PanoramaClima.sinDatos(), List.of(envio(5L, 2))));

        ResumenAlertas r = servicio.resumir("n1", Rol.DUENO);

        assertThat(r.alertas()).extracting(Alerta::prioridad).isSortedAccordingTo(Enum::compareTo);
        assertThat(r.alertas()).extracting(Alerta::tema)
                .containsExactly("SOAT", "Envío retrasado", "Lotes", "Clima", "Cobros");
        assertThat(r.alertas().get(0).prioridad()).isEqualTo(Prioridad.ALTA);
        assertThat(r.alertas()).filteredOn(a -> a.tema().equals("Cobros")).singleElement()
                .extracting(Alerta::texto).isEqualTo("2 entregas pendientes de cobro por S/ 800.00.");
        assertThat(r.resumen()).isEqualTo("Atiende la vía.");
    }

    @Test
    void al_operador_no_le_llegan_los_cobros_y_la_ia_no_los_ve() {
        negocioConDeTodo();

        ResumenAlertas r = servicio.resumir("n1", Rol.OPERADOR);

        assertThat(r.alertas()).extracting(Alerta::tema).doesNotContain("Cobros").contains("Envío retrasado");
        verify(ia).responder(anyString(),
                org.mockito.ArgumentMatchers.argThat(d -> !d.contains("cobro") && !d.contains("S/")), anyString());
    }

    @Test
    void una_fuente_que_falla_no_deja_sin_las_demas() {
        negocioConDeTodo();
        when(mapaClima.mapa()).thenThrow(new IllegalStateException("integraciones caído"));
        when(transporte.vigencias(any())).thenThrow(new ServicioExternoNoDisponibleException("sin json"));

        ResumenAlertas r = servicio.resumir("n1", Rol.DUENO);

        assertThat(r.alertas()).extracting(Alerta::tema).containsExactly("Envío retrasado", "Lotes", "Cobros");
    }

    @Test
    void una_via_bloqueada_cerca_de_la_ruta_es_alta_y_una_lejana_no_avisa() {
        when(mapaClima.mapa()).thenReturn(new MapaClima(PanoramaClima.sinDatos(), List.of(envio(5L, 0))));
        // A unos 1,1 km de un punto de la ruta, y otra en Lima.
        when(vias.vigentes("n1")).thenReturn(List.of(via(new Coordenada(-17.81, -70.50)),
                via(new Coordenada(-12.05, -77.04))));

        ResumenAlertas r = servicio.resumir("n1", Rol.OPERADOR);

        assertThat(r.alertas()).singleElement().satisfies(a -> {
            assertThat(a.prioridad()).isEqualTo(Prioridad.ALTA);
            assertThat(a.tema()).isEqualTo("Vía bloqueada");
            assertThat(a.texto()).contains("Envío 5", "1 vía reportada");
        });
    }

    @Test
    void el_aviso_rojo_de_senamhi_es_alto_y_el_naranja_medio() {
        when(mapaClima.mapa()).thenReturn(new MapaClima(PanoramaClima.sinDatos(), List.of(envio(5L, 4), envio(6L, 3))));

        assertThat(servicio.resumir("n1", Rol.DUENO).alertas())
                .extracting(Alerta::prioridad, Alerta::texto)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(Prioridad.ALTA,
                                "Envío 5 a Mercado Tacna: aviso rojo de SENAMHI en su ruta o destino."),
                        org.assertj.core.groups.Tuple.tuple(Prioridad.MEDIA,
                                "Envío 6 a Mercado Tacna: aviso naranja de SENAMHI en su ruta o destino."));
    }

    @Test
    void sin_alertas_no_llama_a_la_ia_y_sin_ia_usa_un_texto_fijo() {
        ResumenAlertas vacio = servicio.resumir("n1", Rol.DUENO);
        assertThat(vacio.alertas()).isEmpty();
        assertThat(vacio.resumen()).startsWith("Todo en orden");
        verify(ia, times(0)).responder(anyString(), anyString(), anyString());

        negocioConDeTodo();
        when(ia.responder(anyString(), anyString(), anyString()))
                .thenThrow(new ServicioExternoNoDisponibleException("sin IA"));
        ResumenAlertas sinIa = servicio.resumir("n1", Rol.OPERADOR);
        assertThat(sinIa.resumen()).startsWith("Hay 3 alertas, 1 de prioridad alta. Empieza por: 1 SOAT vencido");
    }

    @Test
    void se_guarda_por_negocio_y_rol() {
        negocioConDeTodo();

        ResumenAlertas primero = servicio.resumir("n1", Rol.DUENO);
        assertThat(servicio.resumir("n1", Rol.DUENO)).isSameAs(primero);
        assertThat(servicio.resumir("n1", Rol.OPERADOR)).isNotSameAs(primero);
        verify(ia, times(2)).responder(anyString(), anyString(), anyString());
    }

    @Test
    void solo_el_dueno_y_el_operador() {
        assertThatThrownBy(() -> servicio.resumir("n1", Rol.ADMINISTRADOR_PLATAFORMA)).isInstanceOf(DominioException.class);
    }
}
