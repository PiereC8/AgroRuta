package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class ReglasCaptchaTest {

    @Test
    void normalizar_lleva_cualquier_giro_a_una_de_las_12_posiciones() {
        assertThat(ReglasCaptcha.normalizar(0)).isZero();
        assertThat(ReglasCaptcha.normalizar(12)).isZero();
        assertThat(ReglasCaptcha.normalizar(-1)).isEqualTo(11);
        assertThat(ReglasCaptcha.normalizar(-13)).isEqualTo(11);
        assertThat(ReglasCaptcha.normalizar(25)).isEqualTo(1);
    }

    @Test
    void apunta_solo_si_mira_exactamente_a_la_bandera() {
        assertThat(ReglasCaptcha.apunta(3, 3)).isTrue();
        assertThat(ReglasCaptcha.apunta(15, 3)).isTrue();
        assertThat(ReglasCaptcha.apunta(-9, 3)).isTrue();
        assertThat(ReglasCaptcha.apunta(2, 3)).isFalse();
        assertThat(ReglasCaptcha.apunta(4, 3)).isFalse();
        assertThat(ReglasCaptcha.GRADOS_POR_PASO).isEqualTo(30);
    }

    @Test
    void un_reto_se_resuelve_solo_con_posicion_y_antes_de_vencer() {
        Instant vence = Instant.parse("2026-12-06T15:03:00Z");
        RetoCaptcha reto = new RetoCaptcha("r", 7, vence);

        assertThat(reto.resueltoCon(7, vence.minusSeconds(1))).isTrue();
        assertThat(reto.resueltoCon(7, vence)).isFalse();
        assertThat(reto.resueltoCon(null, vence.minusSeconds(1))).isFalse();
        assertThat(reto.resueltoCon(8, vence.minusSeconds(1))).isFalse();
    }
}
