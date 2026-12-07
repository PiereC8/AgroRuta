package pe.agroruta.infrastructure.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.RetoCaptcha;

class RetosCaptchaEnMemoriaTest {

    private static final Instant T0 = Instant.parse("2026-12-06T15:00:00Z");

    @Test
    void cada_reto_se_entrega_una_sola_vez() {
        RetosCaptchaEnMemoria retos = new RetosCaptchaEnMemoria();
        retos.guardar(new RetoCaptcha("a", 140, T0.plusSeconds(180)), T0);

        assertThat(retos.tomar("a")).map(RetoCaptcha::posicionHueco).contains(140);
        assertThat(retos.tomar("a")).isEmpty();
        assertThat(retos.tomar(null)).isEmpty();
    }
}
