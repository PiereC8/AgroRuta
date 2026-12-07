package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class ReglasCaptchaTest {

    @Test
    void encaja_con_unos_pixeles_de_error_y_no_mas() {
        assertThat(ReglasCaptcha.encaja(150, 150)).isTrue();
        assertThat(ReglasCaptcha.encaja(150 - ReglasCaptcha.TOLERANCIA, 150)).isTrue();
        assertThat(ReglasCaptcha.encaja(150 + ReglasCaptcha.TOLERANCIA, 150)).isTrue();
        assertThat(ReglasCaptcha.encaja(150 - ReglasCaptcha.TOLERANCIA - 1, 150)).isFalse();
        assertThat(ReglasCaptcha.encaja(150 + ReglasCaptcha.TOLERANCIA + 1, 150)).isFalse();
    }

    @Test
    void el_hueco_siempre_cabe_y_queda_lejos_del_inicio_de_la_pieza() {
        assertThat(ReglasCaptcha.CAJA_PIEZA).isEqualTo(ReglasCaptcha.LADO_PIEZA + ReglasCaptcha.SALIENTE);
        assertThat(ReglasCaptcha.HUECO_MINIMO).isGreaterThan(ReglasCaptcha.CAJA_PIEZA + ReglasCaptcha.TOLERANCIA);
        assertThat(ReglasCaptcha.HUECO_MAXIMO + ReglasCaptcha.CAJA_PIEZA).isLessThanOrEqualTo(ReglasCaptcha.ANCHO);
        // Al azar se acierta menos de 1 de cada 20.
        int posibles = ReglasCaptcha.ANCHO - ReglasCaptcha.CAJA_PIEZA + 1;
        assertThat((2.0 * ReglasCaptcha.TOLERANCIA + 1) / posibles).isLessThan(0.05);
    }

    @Test
    void un_reto_se_resuelve_solo_con_posicion_y_antes_de_vencer() {
        Instant vence = Instant.parse("2026-12-06T15:03:00Z");
        RetoCaptcha reto = new RetoCaptcha("r", 170, vence);

        assertThat(reto.resueltoCon(172, vence.minusSeconds(1))).isTrue();
        assertThat(reto.resueltoCon(170, vence)).isFalse();
        assertThat(reto.resueltoCon(null, vence.minusSeconds(1))).isFalse();
        assertThat(reto.resueltoCon(200, vence.minusSeconds(1))).isFalse();
    }
}
