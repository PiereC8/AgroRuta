package pe.agroruta.infrastructure.adapter.out.clima;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.PanoramaClima;

/** Las zonas de SENAMHI llegan con miles de puntos: se leen, se aligeran y no se pierde el aviso. */
class PanoramaClimaLecturaTest {

    @Test
    void lee_los_avisos_y_deja_como_mucho_300_puntos_por_borde_redondeados() {
        ObjectMapper json = new ObjectMapper();
        ObjectNode raiz = json.createObjectNode().put("datosCompletos", true);
        ObjectNode aviso = raiz.putArray("avisos").addObject().put("nivel", 3).put("color", "Naranja")
                .put("titulo", "Lluvias").put("emitido", "2026-12-07").put("desactualizado", false)
                .put("fuente", "SENAMHI");
        // Un polígono con un borde de 2,000 puntos y un hueco (que no se usa).
        ArrayNode poligono = aviso.putArray("zonas").addArray();
        ArrayNode borde = poligono.addArray();
        for (int i = 0; i < 2000; i++) {
            double angulo = 2 * Math.PI * i / 2000;
            borde.addArray().add(-12 + Math.sin(angulo) * 0.5123456).add(-76 + Math.cos(angulo) * 0.5123456);
        }
        poligono.addArray().addArray().add(-12.0).add(-76.0);

        PanoramaClima p = ClimaIntegracionesAdapter.leerPanorama(raiz);

        assertThat(p.estado()).isEqualTo(ClimaRuta.Estado.CON_AVISOS);
        assertThat(p.zonas()).singleElement().satisfies(z -> {
            assertThat(z.nivel()).isEqualTo(3);
            assertThat(z.anillos()).singleElement().satisfies(a -> {
                assertThat(a).hasSizeLessThanOrEqualTo(ClimaIntegracionesAdapter.MAXIMO_PUNTOS).hasSizeGreaterThan(100);
                assertThat(String.valueOf(a.get(0).latitud()).length()).isLessThanOrEqualTo(8);
            });
            assertThat(z.contiene(new Coordenada(-12, -76))).isTrue();
            assertThat(z.contiene(new Coordenada(-13, -76))).isFalse();
        });
    }

    @Test
    void sin_avisos_es_sin_avisos() {
        ObjectNode raiz = new ObjectMapper().createObjectNode().put("datosCompletos", false);
        raiz.putArray("avisos");
        PanoramaClima p = ClimaIntegracionesAdapter.leerPanorama(raiz);
        assertThat(p.estado()).isEqualTo(ClimaRuta.Estado.SIN_AVISOS);
        assertThat(p.datosCompletos()).isFalse();
    }
}
