package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.Falsos.TransporteEnMemoria;
import pe.agroruta.domain.model.DocumentoTransporteVencidoException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.ReglasTransporte;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.model.VigenciaDocumento.Situacion;
import pe.agroruta.domain.model.VigenciaDocumento.Tipo;
import pe.agroruta.domain.port.out.PadronTransportePort;
import pe.agroruta.domain.port.out.VigenciaTransportePort;

class RevisarTransporteServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-03T15:00:00Z");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 3);

    private final TransporteEnMemoria transporte = new TransporteEnMemoria();
    private final VigenciasEnMemoria vigencias = new VigenciasEnMemoria();
    private final PadronFalso padron = new PadronFalso();
    private Clock reloj = Clock.fixed(AHORA, ZoneId.of("America/Lima"));
    private RevisarTransporteService servicio;

    @BeforeEach
    void preparar() {
        var admin = new AdministrarTransporteService(transporte);
        admin.registrarTransportista("Juan Quispe", "987654321", "12345678");
        admin.registrarTransportista("Sin DNI", null);
        admin.registrarVehiculo(1L, "ABC-123", new BigDecimal("8000"));
        admin.registrarVehiculo(2L, "XYZ-987", new BigDecimal("2000"));
        servicio = new RevisarTransporteService(transporte, padron, vigencias, reloj);
    }

    private static VigenciaDocumento vigencia(Tipo tipo, LocalDate vence, String estado) {
        return new VigenciaDocumento(tipo, 1L, null, vence, estado, false, AHORA);
    }

    @Test
    void la_situacion_mira_la_fecha_de_hoy_y_el_estado() {
        assertThat(vigencia(Tipo.SOAT, HOY.plusMonths(3), "VIGENTE").situacion(HOY)).isEqualTo(Situacion.VIGENTE);
        assertThat(vigencia(Tipo.SOAT, HOY.plusDays(15), "VIGENTE").situacion(HOY)).isEqualTo(Situacion.POR_VENCER);
        assertThat(vigencia(Tipo.SOAT, HOY, "VIGENTE").situacion(HOY)).isEqualTo(Situacion.POR_VENCER);
        // Revisado como vigente la semana pasada, pero ya pasó la fecha: vencido.
        assertThat(vigencia(Tipo.SOAT, HOY.minusDays(1), "VIGENTE").situacion(HOY)).isEqualTo(Situacion.VENCIDO);
        assertThat(vigencia(Tipo.LICENCIA, HOY.plusYears(1), "suspendida").situacion(HOY))
                .isEqualTo(Situacion.VENCIDO);
        assertThat(VigenciaDocumento.noEncontrado(Tipo.SOAT, 1L, false, AHORA).situacion(HOY))
                .isEqualTo(Situacion.NO_ENCONTRADO);
        assertThat(vigencia(Tipo.SOAT, LocalDate.of(2026, 11, 30), "VENCIDO").mensaje(HOY))
                .isEqualTo("El SOAT venció el 30/11/2026.");
    }

    @Test
    void el_despacho_se_bloquea_solo_con_lo_que_se_sabe_vencido() {
        Vehiculo vehiculo = transporte.buscarVehiculo(1L).orElseThrow();

        ReglasTransporte.verificarDespacho(vehiculo, Optional.empty(), Optional.empty(), HOY);
        ReglasTransporte.verificarDespacho(vehiculo,
                Optional.of(VigenciaDocumento.noEncontrado(Tipo.SOAT, 1L, false, AHORA)),
                Optional.of(vigencia(Tipo.LICENCIA, HOY.plusDays(3), "VIGENTE")), HOY);

        assertThatThrownBy(() -> ReglasTransporte.verificarDespacho(vehiculo,
                Optional.of(vigencia(Tipo.SOAT, LocalDate.of(2026, 11, 30), "VIGENTE")),
                Optional.of(vigencia(Tipo.LICENCIA, HOY.minusDays(2), "VENCIDO")), HOY))
                .isInstanceOf(DocumentoTransporteVencidoException.class)
                .hasMessageContaining("ABC-123")
                .hasMessage("No se puede despachar en el vehículo ABC-123: El SOAT venció el 30/11/2026 (revisado el "
                        + "03/12/2026). La licencia del conductor venció el 01/12/2026 (revisado el 03/12/2026). "
                        + "Cuando esté renovado, vuelve a revisarlo en Transporte.");
    }

    @Test
    void revisa_y_guarda_el_soat_y_la_licencia() {
        padron.soats.put("ABC-123", new PadronTransportePort.Datos("Rimac", HOY.minusDays(5), "VENCIDO", false));
        padron.licencias.put("12345678", new PadronTransportePort.Datos("Licencia Q1", HOY.plusYears(2), "VIGENTE",
                false));

        assertThat(servicio.revisarSoat(1L).situacion(HOY)).isEqualTo(Situacion.VENCIDO);
        assertThat(servicio.revisarLicencia(1L).situacion(HOY)).isEqualTo(Situacion.VIGENTE);
        assertThat(servicio.revisarSoat(2L).situacion(HOY)).isEqualTo(Situacion.NO_ENCONTRADO);

        assertThat(vigencias.buscar(Tipo.SOAT, 1L)).get().extracting(VigenciaDocumento::detalle).isEqualTo("Rimac");
        assertThat(servicio.vigencias(Tipo.SOAT)).containsOnlyKeys(1L, 2L);
        assertThatThrownBy(() -> servicio.revisarLicencia(2L)).isInstanceOf(DominioException.class)
                .hasMessageContaining("DNI");
    }

    @Test
    void si_el_proveedor_falla_se_queda_lo_guardado() {
        padron.soats.put("ABC-123", new PadronTransportePort.Datos("Rimac", HOY.plusMonths(6), "VIGENTE", false));
        servicio.revisarSoat(1L);
        padron.caido = true;

        assertThatThrownBy(() -> servicio.revisarSoat(1L)).isInstanceOf(ServicioExternoNoDisponibleException.class);
        assertThat(vigencias.buscar(Tipo.SOAT, 1L)).get().extracting(VigenciaDocumento::estado).isEqualTo("VIGENTE");
        assertThat(servicio.revisarAntiguas(10)).isZero();
    }

    private RevisarTransporteService elDia(int dias) {
        return new RevisarTransporteService(transporte, padron, vigencias,
                Clock.fixed(AHORA.plusSeconds(dias * 86_400L), ZoneId.of("America/Lima")));
    }

    @Test
    void la_revision_automatica_respeta_el_tope_y_no_repite_lo_recien_revisado() {
        // Primera vuelta: 2 vehículos y 1 conductor con DNI, nada revisado aún; el tope corta en 2.
        assertThat(servicio.revisarAntiguas(2)).isEqualTo(2);
        assertThat(servicio.revisarAntiguas(10)).isEqualTo(1);
        assertThat(padron.consultas).hasSize(3);
        assertThat(elDia(1).revisarAntiguas(10)).isZero();
    }

    @Test
    void cada_documento_se_consulta_como_mucho_una_vez_al_mes() {
        // ABC-123 vence en 6 meses, XYZ-987 en 20 días y la licencia no aparece en el padrón.
        padron.soats.put("ABC-123", new PadronTransportePort.Datos("Rimac", HOY.plusMonths(6), "VIGENTE", false));
        padron.soats.put("XYZ-987", new PadronTransportePort.Datos("Pacifico", HOY.plusDays(20), "VIGENTE", false));
        assertThat(servicio.revisarAntiguas(10)).isEqualTo(3);
        padron.consultas.clear();

        // A los 8 días XYZ-987 ya está por vencer, pero se revisó hace menos de un mes: no se consulta nada.
        assertThat(elDia(8).revisarAntiguas(10)).isZero();
        assertThat(padron.consultas).isEmpty();

        // Al mes: el SOAT por vencer y la licencia que no apareció se vuelven a consultar; el de 6 meses, no.
        assertThat(elDia(31).revisarAntiguas(10)).isEqualTo(2);
        assertThat(padron.consultas).containsExactlyInAnyOrder("SOAT XYZ-987", "LICENCIA 12345678");
    }

    @Test
    void solo_lo_vigente_con_fecha_lejana_se_salta_la_revision_mensual() {
        Instant hace8 = AHORA.minusSeconds(8 * 86_400L);
        Instant hace3 = AHORA.minusSeconds(3 * 86_400L);
        java.util.function.BiFunction<LocalDate, Instant, VigenciaDocumento> soat =
                (vence, revisado) -> new VigenciaDocumento(Tipo.SOAT, 1L, null, vence, "VIGENTE", false, revisado);

        assertThat(soat.apply(HOY.plusMonths(6), hace8).tocaRevisar(HOY, AHORA)).isFalse();
        Instant hace31 = AHORA.minusSeconds(31 * 86_400L);
        // Por vencer o vencido: como mucho una vez al mes, igual que lo demás.
        assertThat(soat.apply(HOY.plusDays(10), hace8).tocaRevisar(HOY, AHORA)).isFalse();
        assertThat(soat.apply(HOY.plusDays(10), hace3).tocaRevisar(HOY, AHORA)).isFalse();
        assertThat(soat.apply(HOY.plusDays(10), hace31).tocaRevisar(HOY, AHORA)).isTrue();
        assertThat(soat.apply(HOY.minusDays(1), hace8).tocaRevisar(HOY, AHORA)).isFalse();
        assertThat(soat.apply(HOY.minusDays(1), hace31).tocaRevisar(HOY, AHORA)).isTrue();
        assertThat(soat.apply(HOY.plusMonths(6), hace31).tocaRevisar(HOY, AHORA)).isFalse();
        assertThat(soat.apply(null, hace8).tocaRevisar(HOY, AHORA)).isFalse();
        assertThat(soat.apply(null, AHORA.minusSeconds(31 * 86_400L)).tocaRevisar(HOY, AHORA)).isTrue();
        assertThat(VigenciaDocumento.noEncontrado(Tipo.SOAT, 1L, false, hace8).tocaRevisar(HOY, AHORA)).isFalse();
    }

    static class PadronFalso implements PadronTransportePort {
        final Map<String, Datos> soats = new HashMap<>();
        final Map<String, Datos> licencias = new HashMap<>();
        final List<String> consultas = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<Datos> soat(String placa) {
            return consultar("SOAT " + placa, soats.get(placa));
        }

        @Override
        public Optional<Datos> licencia(String dni) {
            return consultar("LICENCIA " + dni, licencias.get(dni));
        }

        private Optional<Datos> consultar(String que, Datos datos) {
            if (caido) {
                throw new ServicioExternoNoDisponibleException("caído");
            }
            consultas.add(que);
            return Optional.ofNullable(datos);
        }

        @Override
        public boolean simulado() {
            return false;
        }
    }

    static class VigenciasEnMemoria implements VigenciaTransportePort {
        private final Map<String, VigenciaDocumento> datos = new HashMap<>();

        @Override
        public void guardar(VigenciaDocumento vigencia) {
            datos.put(vigencia.tipo() + "-" + vigencia.idRegistro(), vigencia);
        }

        @Override
        public Optional<VigenciaDocumento> buscar(Tipo tipo, Long idRegistro) {
            return Optional.ofNullable(datos.get(tipo + "-" + idRegistro));
        }

        @Override
        public Map<Long, VigenciaDocumento> todas(Tipo tipo) {
            Map<Long, VigenciaDocumento> todas = new HashMap<>();
            datos.values().stream().filter(v -> v.tipo() == tipo).forEach(v -> todas.put(v.idRegistro(), v));
            return todas;
        }
    }
}
