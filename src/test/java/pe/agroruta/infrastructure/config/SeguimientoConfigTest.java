package pe.agroruta.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.port.out.RutaPort;
import pe.agroruta.infrastructure.adapter.out.ruta.RutaLinealAdapter;
import pe.agroruta.infrastructure.adapter.out.ruta.RutaOsrmAdapter;

class SeguimientoConfigTest {

    private final SeguimientoConfig config = new SeguimientoConfig();

    @Test
    void rutaPortUsaOsrmPorDefecto() {
        RutaPort ruta = config.rutaPort("osrm", "http://osrm.local");
        assertThat(ruta).isInstanceOf(RutaOsrmAdapter.class);
    }

    @Test
    void rutaPortUsaLineaRectaSiSeConfiguraLineal() {
        assertThat(config.rutaPort("lineal", "http://osrm.local")).isInstanceOf(RutaLinealAdapter.class);
    }
}
