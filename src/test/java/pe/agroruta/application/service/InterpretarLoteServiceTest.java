package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.BorradorLote;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.in.ConsultarLotesUseCase;
import pe.agroruta.domain.port.out.AsistenteIaPort;

class InterpretarLoteServiceTest {

    /** 10:00 en Lima del 7 de diciembre de 2026. */
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate HOY = LocalDate.of(2026, 12, 7);

    private final ConsultarLotesUseCase lotes = mock(ConsultarLotesUseCase.class);
    private final AsistenteIaPort ia = mock(AsistenteIaPort.class);
    private InterpretarLoteService servicio;

    @BeforeEach
    void preparar() {
        when(lotes.productos()).thenReturn(List.of());
        when(lotes.chacras()).thenReturn(List.of());
        servicio = new InterpretarLoteService(lotes, ia, RELOJ, 30);
    }

    @Test
    void una_frase_completa_se_entiende_sin_llamar_a_la_ia() {
        BorradorLote b = servicio.interpretar("n1/ana",
                "300 kilos de papa amarilla de la chacra Los Andes, cosechada ayer");

        assertThat(b.productoLote()).isEqualTo("Papa amarilla");
        assertThat(b.cantidadKg()).isEqualByComparingTo("300");
        assertThat(b.fechaCosecha()).isEqualTo(HOY.minusDays(1));
        assertThat(b.chacraOrigen()).contains("Los Andes");
        assertThat(b.completo()).isTrue();
        assertThat(b.conIa()).isFalse();
        verify(ia, never()).responder(anyString(), anyString(), anyString());
    }

    @Test
    void usa_los_nombres_ya_registrados_y_las_toneladas_salen_en_kilos_sin_notacion_cientifica() {
        when(lotes.productos()).thenReturn(List.of("Palta Hass"));
        when(lotes.chacras()).thenReturn(List.of("Fundo El Sol"));

        BorradorLote b = servicio.interpretar("n1/ana", "Hoy llegaron 1.5 toneladas de PALTA HASS del fundo el sol");

        assertThat(b.productoLote()).isEqualTo("Palta Hass");
        assertThat(b.chacraOrigen()).isEqualTo("Fundo El Sol");
        assertThat(b.fechaCosecha()).isEqualTo(HOY);
        // Antes salía 1.5E+3 en el JSON.
        assertThat(b.cantidadKg().toString()).isEqualTo("1500.000");
        assertThat(b.conIa()).isFalse();
    }

    @Test
    void mil_doscientos_cincuenta_con_coma_y_quintales() {
        BorradorLote b = servicio.interpretar("n1/ana", "1,250 kg de uva de la chacra Norte hace 3 días");

        assertThat(b.cantidadKg()).isEqualByComparingTo("1250");
        assertThat(b.productoLote()).isEqualTo("Uva");
        assertThat(b.fechaCosecha()).isEqualTo(HOY.minusDays(3));

        BorradorLote q = servicio.interpretar("n1/ana", "10 quintales de maíz de la chacra Sur hoy");
        assertThat(q.cantidadKg()).isEqualByComparingTo("460");
    }

    @Test
    void entiende_fechas_con_palabras_numeros_y_semanas() {
        assertThat(InterpretarLoteService.fecha("cosechado el 5 de diciembre", HOY)).isEqualTo(LocalDate.of(2026, 12, 5));
        // Sin año y en el futuro: es del año pasado.
        assertThat(InterpretarLoteService.fecha("cosechado el 20/12", HOY)).isEqualTo(LocalDate.of(2025, 12, 20));
        assertThat(InterpretarLoteService.fecha("hace dos semanas", HOY)).isEqualTo(HOY.minusWeeks(2));
        assertThat(InterpretarLoteService.fecha("anteayer", HOY)).isEqualTo(HOY.minusDays(2));
        assertThat(InterpretarLoteService.fecha("el 31/02", HOY)).isNull();
        assertThat(InterpretarLoteService.fecha("sin fecha", HOY)).isNull();
    }

    @Test
    void si_falta_un_dato_lo_completa_la_ia_sin_cambiar_lo_ya_entendido() {
        when(lotes.chacras()).thenReturn(List.of("Los Andes"));
        when(ia.responder(eq(InterpretarLoteService.INSTRUCCIONES), anyString(), eq("300 kilos de papa")))
                .thenReturn(new RespuestaIa("producto: Camote\nkg: 999\nfecha: 2026-12-06\nchacra: los andes", false));

        BorradorLote b = servicio.interpretar("n1/ana", "300 kilos de papa");

        assertThat(b.productoLote()).isEqualTo("Papa");
        assertThat(b.cantidadKg()).isEqualByComparingTo("300");
        assertThat(b.fechaCosecha()).isEqualTo(HOY.minusDays(1));
        assertThat(b.chacraOrigen()).isEqualTo("Los Andes");
        assertThat(b.conIa()).isTrue();
    }

    @Test
    void si_la_ia_falla_devuelve_lo_que_entendio_el_lector_propio() {
        when(ia.responder(anyString(), anyString(), anyString()))
                .thenThrow(new ServicioExternoNoDisponibleException("sin IA"));

        BorradorLote b = servicio.interpretar("n1/ana", "300 kilos de papa");

        assertThat(b.productoLote()).isEqualTo("Papa");
        assertThat(b.cantidadKg()).isEqualByComparingTo("300");
        assertThat(b.fechaCosecha()).isNull();
        assertThat(b.chacraOrigen()).isNull();
        assertThat(b.completo()).isFalse();
        assertThat(b.conIa()).isFalse();
    }

    @Test
    void una_fecha_futura_o_kilos_imposibles_de_la_ia_se_descartan() {
        when(ia.responder(anyString(), anyString(), anyString()))
                .thenReturn(new RespuestaIa("producto: -\nkg: -\nfecha: 2026-12-10\nchacra: -", false));

        BorradorLote b = servicio.interpretar("n1/ana", "300 kilos de papa");

        assertThat(b.fechaCosecha()).isNull();

        BorradorLote deIa = InterpretarLoteService.deLaIa("kg: 99999999\nfecha: 2026-12-01", HOY, List.of(), List.of());
        assertThat(deIa.cantidadKg()).isNull();
        assertThat(deIa.fechaCosecha()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    void al_llegar_al_tope_diario_no_llama_a_la_ia_y_devuelve_el_borrador_parcial() {
        servicio = new InterpretarLoteService(lotes, ia, RELOJ, 1);
        when(ia.responder(anyString(), anyString(), anyString())).thenReturn(new RespuestaIa("chacra: Sur", false));

        assertThat(servicio.interpretar("n1/ana", "300 kilos de papa").chacraOrigen()).isEqualTo("Sur");
        assertThat(servicio.interpretar("n1/ana", "300 kilos de papa").chacraOrigen()).isNull();
        verify(ia).responder(anyString(), anyString(), anyString());
    }

    @Test
    void el_texto_vacio_o_muy_largo_no_se_acepta() {
        assertThatThrownBy(() -> servicio.interpretar("n1/ana", "   ")).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.interpretar("n1/ana", null)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.interpretar("n1/ana", "a".repeat(301))).isInstanceOf(DominioException.class);
    }
}
