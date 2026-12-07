package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.Falsos.EnviosEnMemoria;
import pe.agroruta.application.service.Falsos.LiquidacionesEnMemoria;
import pe.agroruta.application.service.Falsos.PagosEnMemoria;
import pe.agroruta.domain.model.Archivo;
import pe.agroruta.domain.model.BoletaSunat;
import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.Envio;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.EstadoLote;
import pe.agroruta.domain.model.EstadoPedido;
import pe.agroruta.domain.model.Liquidacion;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.Pago;
import pe.agroruta.domain.model.Pedido;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ResultadoCobro;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.port.out.BoletaSunatRepositoryPort;

/** Boleta emitida a mano en SUNAT: solo para pagos aprobados, una por pago y sin repetir el número. */
class BoletaSunatServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-06T15:00:00Z");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 6);
    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1', '.', '7'};
    private static final SesionEnlace COMPRADOR = new SesionEnlace("empresa_demo", 1L, TipoEnlace.COMPRADOR);
    private static final SesionEnlace CONDUCTOR = new SesionEnlace("empresa_demo", 1L, TipoEnlace.CONDUCTOR);

    static class BoletasEnMemoria implements BoletaSunatRepositoryPort {
        final List<BoletaSunat> boletas = new ArrayList<>();
        final Map<Long, byte[]> pdfs = new HashMap<>();

        @Override
        public BoletaSunat guardar(BoletaSunat boleta, byte[] pdf) {
            BoletaSunat guardada = boleta.conId((long) boletas.size() + 1);
            boletas.add(guardada);
            pdfs.put(boleta.idPago(), pdf);
            return guardada;
        }

        @Override
        public Optional<BoletaSunat> buscarPorPago(Long idPago) {
            return boletas.stream().filter(b -> b.idPago().equals(idPago)).findFirst();
        }

        @Override
        public boolean existeNumero(String serie, int numero) {
            return boletas.stream().anyMatch(b -> b.serie().equals(serie) && b.numero() == numero);
        }

        @Override
        public Optional<byte[]> pdfDePago(Long idPago) {
            return Optional.ofNullable(pdfs.get(idPago));
        }

        @Override
        public List<BoletaSunat> listar() {
            return List.copyOf(boletas);
        }
    }

    private final BoletasEnMemoria boletas = new BoletasEnMemoria();
    private final PagosEnMemoria pagos = new PagosEnMemoria();
    private final EnviosEnMemoria envios = new EnviosEnMemoria();
    private final LiquidacionesEnMemoria liquidaciones = new LiquidacionesEnMemoria();
    private BoletaSunatService servicio;
    private Liquidacion liquidacion;

    @BeforeEach
    void preparar() {
        servicio = new BoletaSunatService(boletas, pagos, envios, liquidaciones, new RelojMutable(T0));
        Lote lote = new Lote(1L, "Palta", new BigDecimal("100.000"), HOY, "Sur", EstadoLote.ENTREGADO, "dueno", T0);
        Pedido pedido = new Pedido(1L, 1L, lote.idLote(), 1L, new BigDecimal("100.000"), Dinero.de("5.00"),
                EstadoPedido.ENTREGADO, "dueno", T0);
        Envio envio = envios.guardarNuevo(new Envio(null, pedido.idPedido(), lote.idLote(), 1L, 1L,
                EstadoEnvio.ENTREGADO, T0, T0, T0, "operador"));
        liquidacion = liquidaciones.guardarNueva(Liquidacion.calcular(pedido, envio, new BigDecimal("100"),
                BigDecimal.ZERO, BigDecimal.ZERO, Dinero.de("0.50"), "operador", T0));
    }

    private Long pagoAprobado() {
        Pago pago = pagos.guardarNuevo(Pago.nuevo(liquidacion, "comprador@ejemplo.pe", "clave-operacion-1", T0));
        pagos.actualizar(pago.aplicar(ResultadoCobro.aprobado("cargo-1", "Visa", "4242", Map.of()), T0));
        return pago.idPago();
    }

    @Test
    void registra_la_boleta_de_un_pago_aprobado_y_la_deja_descargar() {
        Long idPago = pagoAprobado();

        BoletaSunat boleta = servicio.registrar(idPago, "eb01", 15, HOY, PDF, "dueno");

        assertThat(boleta.numeroCompleto()).isEqualTo("EB01-15");
        assertThat(servicio.dePago(idPago)).contains(boleta);
        assertThat(servicio.listar()).containsExactly(boleta);
        Archivo archivo = servicio.pdfDePago(idPago);
        assertThat(archivo.nombre()).isEqualTo("boleta-sunat-EB01-15.pdf");
        assertThat(archivo.contenido()).isEqualTo(PDF);
    }

    @Test
    void no_registra_dos_boletas_para_el_mismo_pago_ni_repite_el_numero() {
        Long idPago = pagoAprobado();
        servicio.registrar(idPago, "EB01", 15, HOY, PDF, "dueno");

        assertThatThrownBy(() -> servicio.registrar(idPago, "EB01", 16, HOY, PDF, "dueno"))
                .isInstanceOf(ConflictoDominioException.class).hasMessageContaining("ya tiene");

        boletas.boletas.clear();
        boletas.guardar(new BoletaSunat(null, 99L, "EB01", 15, HOY, "dueno", T0), PDF);
        assertThatThrownBy(() -> servicio.registrar(idPago, "EB01", 15, HOY, PDF, "dueno"))
                .isInstanceOf(ConflictoDominioException.class).hasMessageContaining("otro pago");
    }

    @Test
    void solo_se_registra_en_pagos_aprobados_que_existen() {
        Pago pendiente = pagos.guardarNuevo(Pago.nuevo(liquidacion, "comprador@ejemplo.pe", "clave-operacion-2", T0));

        assertThatThrownBy(() -> servicio.registrar(pendiente.idPago(), "EB01", 1, HOY, PDF, "dueno"))
                .isInstanceOf(ConflictoDominioException.class).hasMessageContaining("aprobado");
        assertThatThrownBy(() -> servicio.registrar(404L, "EB01", 1, HOY, PDF, "dueno"))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> servicio.pdfDePago(pendiente.idPago()))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void el_comprador_ve_y_descarga_su_boleta_con_su_enlace() {
        Long idPago = pagoAprobado();
        assertThat(servicio.delComprador(COMPRADOR)).isEmpty();
        assertThatThrownBy(() -> servicio.pdfDelComprador(COMPRADOR)).isInstanceOf(RecursoNoEncontradoException.class);

        servicio.registrar(idPago, "EB01", 15, HOY, PDF, "dueno");

        assertThat(servicio.delComprador(COMPRADOR)).map(BoletaSunat::numeroCompleto).contains("EB01-15");
        assertThat(servicio.pdfDelComprador(COMPRADOR).contenido()).isEqualTo(PDF);
    }

    @Test
    void el_enlace_del_conductor_no_sirve_para_ver_la_boleta() {
        assertThatThrownBy(() -> servicio.delComprador(CONDUCTOR)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.delComprador(null)).isInstanceOf(DominioException.class);
    }
}
