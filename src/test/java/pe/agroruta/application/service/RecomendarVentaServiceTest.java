package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.Cotizacion;
import pe.agroruta.domain.model.DestinoVenta;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.EstadoLote;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.LoteConStock;
import pe.agroruta.domain.model.RecomendacionVenta;
import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.in.ConsultarLotesUseCase;
import pe.agroruta.domain.port.in.CotizarFleteUseCase;
import pe.agroruta.domain.port.out.AsistenteIaPort;

class RecomendarVentaServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");
    private static final Clock RELOJ = Clock.fixed(AHORA, ZoneOffset.UTC);

    private final ConsultarLotesUseCase lotes = mock(ConsultarLotesUseCase.class);
    private final CotizarFleteUseCase cotizador = mock(CotizarFleteUseCase.class);
    private final AsistenteIaPort ia = mock(AsistenteIaPort.class);
    private final RecomendarVentaService servicio = new RecomendarVentaService(lotes, cotizador, ia, RELOJ);

    private static Lote lote(long id, String producto, LocalDate cosecha) {
        return new Lote(id, producto, new BigDecimal("500"), cosecha, "Chacra Norte", EstadoLote.REGISTRADO, "ana",
                AHORA);
    }

    private static Cotizacion.Opcion opcion(String destino, String ganancia) {
        return new Cotizacion.Opcion(new DestinoVenta(1L, destino, "Lima", false, true), Dinero.de("3.00"),
                Dinero.de("0.50"), Dinero.de("1500"), Dinero.de("250"), Dinero.de(ganancia));
    }

    private void cotiza(Lote lote, Cotizacion.Opcion... opciones) {
        when(cotizador.cotizar(lote.idLote()))
                .thenReturn(new Cotizacion(lote, new BigDecimal("500"), List.of(opciones), List.of()));
    }

    @Test
    void el_lote_urgente_va_primero_y_luego_la_mayor_ganancia() {
        Lote nuevoBueno = lote(1, "Palta", LocalDate.of(2026, 12, 5));
        Lote viejo = lote(2, "Papa", LocalDate.of(2026, 11, 25));
        Lote nuevoMenor = lote(3, "Uva", LocalDate.of(2026, 12, 6));
        Lote sinGanancia = lote(4, "Camote", LocalDate.of(2026, 12, 6));
        when(lotes.listar(anyInt(), anyInt())).thenReturn(List.of(new LoteConStock(nuevoBueno, BigDecimal.ZERO),
                new LoteConStock(viejo, BigDecimal.ZERO), new LoteConStock(nuevoMenor, BigDecimal.ZERO),
                new LoteConStock(sinGanancia, BigDecimal.ZERO)));
        cotiza(nuevoBueno, opcion("Mercado Lima", "900"), opcion("Mercado Tacna", "400"));
        cotiza(viejo, opcion("Mercado Arequipa", "100"));
        cotiza(nuevoMenor, opcion("Mercado Tacna", "300"));
        cotiza(sinGanancia, opcion("Mercado Tacna", "-5"));
        when(ia.responder(anyString(), anyString(), anyString())).thenReturn(new RespuestaIa(" Vende la papa. ", false));

        RecomendacionVenta r = servicio.recomendar("n1");

        assertThat(r.sugerencias()).extracting(RecomendacionVenta.Sugerencia::idLote).containsExactly(2L, 1L, 3L);
        RecomendacionVenta.Sugerencia primera = r.sugerencias().get(0);
        assertThat(primera.urgente()).isTrue();
        assertThat(primera.dias()).isEqualTo(12);
        assertThat(r.sugerencias().get(1).segundoDestino()).isEqualTo("Mercado Tacna");
        assertThat(r.explicacion()).isEqualTo("Vende la papa.");
        verify(ia).responder(eq(RecomendarVentaService.INSTRUCCIONES), org.mockito.ArgumentMatchers.contains(
                "1. Papa (lote 2): 500 kg libres; 12 días desde la cosecha (URGENTE)"), anyString());
    }

    @Test
    void si_el_cotizador_falla_con_un_lote_se_salta_y_sigue() {
        Lote malo = lote(1, "Palta", LocalDate.of(2026, 12, 5));
        Lote bueno = lote(2, "Papa", LocalDate.of(2026, 12, 5));
        when(lotes.listar(anyInt(), anyInt())).thenReturn(List.of(new LoteConStock(malo, BigDecimal.ZERO),
                new LoteConStock(bueno, BigDecimal.ZERO)));
        when(cotizador.cotizar(1L)).thenThrow(new DominioException("Sin precios"));
        cotiza(bueno, opcion("Mercado Lima", "200"));
        when(ia.responder(anyString(), anyString(), anyString())).thenReturn(new RespuestaIa("ok", false));

        assertThat(servicio.recomendar("n1").sugerencias()).extracting(RecomendacionVenta.Sugerencia::idLote)
                .containsExactly(2L);
    }

    @Test
    void los_lotes_sin_kilos_libres_no_se_cotizan() {
        Lote vendido = lote(1, "Palta", LocalDate.of(2026, 12, 5));
        when(lotes.listar(anyInt(), anyInt())).thenReturn(List.of(new LoteConStock(vendido, new BigDecimal("500"))));

        RecomendacionVenta r = servicio.recomendar("n1");

        assertThat(r.sugerencias()).isEmpty();
        assertThat(r.explicacion()).contains("Registra precios en Destinos");
        verify(cotizador, never()).cotizar(1L);
        verify(ia, never()).responder(anyString(), anyString(), anyString());
    }

    @Test
    void sin_ia_usa_un_texto_fijo() {
        Lote viejo = lote(2, "Papa", LocalDate.of(2026, 11, 25));
        when(lotes.listar(anyInt(), anyInt())).thenReturn(List.of(new LoteConStock(viejo, BigDecimal.ZERO)));
        cotiza(viejo, opcion("Mercado Arequipa", "100.00"));
        when(ia.responder(anyString(), anyString(), anyString()))
                .thenThrow(new ServicioExternoNoDisponibleException("sin IA"));

        RecomendacionVenta r = servicio.recomendar("n1");

        assertThat(r.explicacion()).isEqualTo("Conviene vender Papa (500 kg) en Mercado Arequipa: deja S/ 100.00 "
                + "después del flete. Lleva 12 días desde la cosecha; conviene moverlo pronto.");
        assertThat(r.simulado()).isFalse();
    }

    @Test
    void la_segunda_consulta_usa_lo_guardado_y_la_ia_se_llama_una_vez() {
        Lote viejo = lote(2, "Papa", LocalDate.of(2026, 11, 25));
        when(lotes.listar(anyInt(), anyInt())).thenReturn(List.of(new LoteConStock(viejo, BigDecimal.ZERO)));
        cotiza(viejo, opcion("Mercado Arequipa", "100"));
        when(ia.responder(anyString(), anyString(), anyString())).thenReturn(new RespuestaIa("Vende hoy.", false));

        RecomendacionVenta primera = servicio.recomendar("n1");
        RecomendacionVenta segunda = servicio.recomendar("n1");
        servicio.recomendar("n2");

        assertThat(segunda).isSameAs(primera);
        verify(ia, times(2)).responder(anyString(), anyString(), anyString());
    }
}
