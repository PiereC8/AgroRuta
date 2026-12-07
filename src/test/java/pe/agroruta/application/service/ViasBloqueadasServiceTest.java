package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.Envio;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.ViaBloqueada;
import pe.agroruta.domain.port.out.ViaBloqueadaRepositoryPort;

/** Vías bloqueadas: reportes del negocio y del conductor, vencimiento a las 24 h, tope y quién puede quitarlas. */
class ViasBloqueadasServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");
    private static final Coordenada KM_120 = new Coordenada(-11.78, -76.21);

    private final ViasEnMemoria vias = new ViasEnMemoria();
    private final Falsos.EnviosEnMemoria envios = new Falsos.EnviosEnMemoria();
    private Clock reloj = Clock.fixed(AHORA, ZoneId.of("America/Lima"));
    private ViasBloqueadasService servicio;

    @BeforeEach
    void preparar() {
        servicio = new ViasBloqueadasService(vias, envios, reloj);
        envios.guardarNuevo(new Envio(null, 1L, 1L, 1L, 1L, EstadoEnvio.EN_RUTA, AHORA, AHORA, null, "operador"));
    }

    @Test
    void el_negocio_reporta_y_todos_lo_ven_pero_solo_el_lo_puede_quitar() {
        ViaBloqueada via = servicio.reportarDesdeNegocio("sol", "dueno", KM_120, TipoVia.HUAICO, "  km 120 ");

        assertThat(via.fechaVence()).isEqualTo(AHORA.plus(ViaBloqueada.VIGENCIA));
        assertThat(via.descripcion()).isEqualTo("km 120");
        assertThat(servicio.vigentes("sol")).singleElement().satisfies(v -> assertThat(v.propia()).isTrue());
        assertThat(servicio.vigentes("otro")).singleElement().satisfies(v -> assertThat(v.propia()).isFalse());

        assertThatThrownBy(() -> servicio.retirar("otro", via.idVia())).isInstanceOf(ConflictoDominioException.class);
        servicio.retirar("sol", via.idVia());
        assertThat(servicio.vigentes("sol")).isEmpty();
    }

    @Test
    void el_conductor_reporta_solo_con_su_viaje_activo() {
        ViaBloqueada via = servicio.reportarDesdeConductor("sol", 1L, KM_120, TipoVia.BLOQUEO, null);

        assertThat(via.origen()).isEqualTo(ViaBloqueada.Origen.CONDUCTOR);
        assertThat(via.idEnvio()).isEqualTo(1L);
        assertThat(via.reportadoPor()).isEqualTo("Conductor del envío 1");

        envios.envios.clear();
        envios.guardarNuevo(new Envio(null, 1L, 1L, 1L, 1L, EstadoEnvio.ENTREGADO, AHORA, AHORA, AHORA, "operador"));
        assertThatThrownBy(() -> servicio.reportarDesdeConductor("sol", 1L, KM_120, TipoVia.BLOQUEO, null))
                .isInstanceOf(ConflictoDominioException.class);
    }

    @Test
    void vence_a_las_24_horas() {
        servicio.reportarDesdeNegocio("sol", "dueno", KM_120, TipoVia.OBRAS, null);
        servicio = new ViasBloqueadasService(vias, envios,
                Clock.fixed(AHORA.plus(ViaBloqueada.VIGENCIA).plusSeconds(1), ZoneId.of("America/Lima")));
        assertThat(servicio.vigentes("sol")).isEmpty();
    }

    @Test
    void valida_el_punto_el_detalle_y_el_tope_por_hora() {
        assertThatThrownBy(() -> servicio.reportarDesdeNegocio("sol", "d", new Coordenada(40.4, -3.7), TipoVia.OTRO,
                null)).isInstanceOf(DominioException.class).hasMessageContaining("Perú");
        assertThatThrownBy(() -> servicio.reportarDesdeNegocio("sol", "d", KM_120, null, null))
                .isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.reportarDesdeNegocio("sol", "d", KM_120, TipoVia.OTRO, "x".repeat(201)))
                .isInstanceOf(DominioException.class);

        for (int i = 0; i < ViasBloqueadasService.MAXIMO_POR_HORA; i++) {
            servicio.reportarDesdeNegocio("sol", "d", KM_120, TipoVia.OTRO, null);
        }
        assertThatThrownBy(() -> servicio.reportarDesdeNegocio("sol", "d", KM_120, TipoVia.OTRO, null))
                .isInstanceOf(DominioException.class).hasMessageContaining("muchas");
        // El tope es por negocio: otro negocio sí puede.
        assertThat(servicio.reportarDesdeNegocio("otro", "d", KM_120, TipoVia.OTRO, null)).isNotNull();
    }

    static class ViasEnMemoria implements ViaBloqueadaRepositoryPort {
        final Map<Long, ViaBloqueada> vias = new HashMap<>();
        final List<Long> retiradas = new ArrayList<>();

        @Override
        public ViaBloqueada guardar(ViaBloqueada via) {
            ViaBloqueada guardada = via.conId((long) vias.size() + 1);
            vias.put(guardada.idVia(), guardada);
            return guardada;
        }

        @Override
        public List<ViaBloqueada> vigentes(Instant ahora) {
            return vias.values().stream().filter(v -> v.fechaVence().isAfter(ahora))
                    .filter(v -> !retiradas.contains(v.idVia())).toList();
        }

        @Override
        public Optional<ViaBloqueada> buscar(Long idVia) {
            return Optional.ofNullable(vias.get(idVia)).filter(v -> !retiradas.contains(idVia));
        }

        @Override
        public void retirar(Long idVia, Instant ahora) {
            retiradas.add(idVia);
        }

        @Override
        public int contarDesde(String identificadorNegocio, Instant desde) {
            return (int) vias.values().stream().filter(v -> v.identificadorNegocio().equals(identificadorNegocio))
                    .filter(v -> !v.fechaReporte().isBefore(desde)).count();
        }
    }
}
