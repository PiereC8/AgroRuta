package pe.agroruta.infrastructure.adapter.out.ruta;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FabricaRutasTest {

    @Test
    void lineaRectaCuandoElProveedorEsLineal() {
        assertThat(FabricaRutas.crear("lineal", "http://x")).isInstanceOf(RutaLinealAdapter.class);
        assertThat(FabricaRutas.crear("  LINEAL ", "http://x")).isInstanceOf(RutaLinealAdapter.class);
    }

    @Test
    void osrmEnCualquierOtroCaso() {
        assertThat(FabricaRutas.crear("osrm", "http://x")).isInstanceOf(RutaOsrmAdapter.class);
    }
}
