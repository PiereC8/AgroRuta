package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class NombreUnificadoTest {

    @Test
    void limpia_espacios_y_pone_mayuscula_inicial() {
        assertThat(NombreUnificado.limpio("  palta   hass ")).isEqualTo("Palta hass");
        assertThat(NombreUnificado.limpio("ají amarillo")).isEqualTo("Ají amarillo");
        assertThat(NombreUnificado.limpio("Uva Red Globe")).isEqualTo("Uva Red Globe");
        assertThat(NombreUnificado.limpio("   ")).isEmpty();
        assertThat(NombreUnificado.limpio(null)).isNull();
    }

    @Test
    void la_clave_ignora_mayusculas_tildes_y_espacios() {
        assertThat(NombreUnificado.clave(" PALTA  Hass")).isEqualTo(NombreUnificado.clave("palta hass"));
        assertThat(NombreUnificado.clave("Ají")).isEqualTo(NombreUnificado.clave("aji"));
        assertThat(NombreUnificado.clave("Palta")).isNotEqualTo(NombreUnificado.clave("Palta Hass"));
    }

    @Test
    void unificar_usa_el_nombre_ya_registrado_o_el_nuevo_limpio() {
        List<String> registrados = List.of("Ají amarillo", "Palta Hass");

        assertThat(NombreUnificado.unificar("palta HASS", registrados)).isEqualTo("Palta Hass");
        assertThat(NombreUnificado.unificar("AJI  AMARILLO", registrados)).isEqualTo("Ají amarillo");
        assertThat(NombreUnificado.unificar("mango", registrados)).isEqualTo("Mango");
        assertThat(NombreUnificado.unificar(null, registrados)).isNull();
    }

    @Test
    void el_lote_guarda_el_producto_limpio() {
        Lote lote = Lote.nuevo(" palta  fuerte ", new java.math.BigDecimal("5"), java.time.LocalDate.of(2026, 11, 5),
                "Chacra Sur", "operador.demo", java.time.Instant.parse("2026-11-06T15:00:00Z"),
                java.time.LocalDate.of(2026, 11, 6));

        assertThat(lote.productoLote()).isEqualTo("Palta fuerte");
    }
}
