package pe.agroruta.infrastructure.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.PaseCaptcha;
import pe.agroruta.domain.model.RetoCaptcha;

class RetosCaptchaSelladosTest {

    private static final Instant T0 = Instant.parse("2026-12-06T15:00:00Z");
    private final RetosCaptchaSellados retos = new RetosCaptchaSellados(new CifradoAesAdapter("secreto"));

    @Test
    void el_reto_se_abre_una_sola_vez_y_no_deja_ver_el_hueco() {
        String sellado = retos.sellar(new RetoCaptcha("a", 140, T0.plusSeconds(180)));

        assertThat(sellado).doesNotContain("140");
        assertThat(retos.abrirReto(sellado, T0)).map(RetoCaptcha::posicionHueco).contains(140);
        assertThat(retos.abrirReto(sellado, T0)).isEmpty();
        assertThat(retos.abrirReto(null, T0)).isEmpty();
        assertThat(retos.abrirReto("", T0)).isEmpty();
    }

    @Test
    void un_reto_no_sirve_como_pase_ni_un_pase_como_reto() {
        String reto = retos.sellar(new RetoCaptcha("a", 140, T0.plusSeconds(180)));
        String pase = retos.sellar(new PaseCaptcha("b", T0.plusSeconds(180)));

        assertThat(retos.abrirPase(reto, T0)).isEmpty();
        assertThat(retos.abrirReto(pase, T0)).isEmpty();
        assertThat(retos.abrirPase(pase, T0)).map(PaseCaptcha::idPase).contains("b");
    }

    @Test
    void con_otra_clave_o_alterado_no_se_abre() {
        String sellado = retos.sellar(new PaseCaptcha("b", T0.plusSeconds(180)));
        RetosCaptchaSellados otro = new RetosCaptchaSellados(new CifradoAesAdapter("otro-secreto"));

        assertThat(otro.abrirPase(sellado, T0)).isEmpty();
        char ultimo = sellado.charAt(sellado.length() - 1);
        String alterado = sellado.substring(0, sellado.length() - 1) + (ultimo == 'A' ? 'B' : 'A');
        assertThat(retos.abrirPase(alterado, T0)).isEmpty();
    }

    @Test
    void otro_servidor_con_la_misma_clave_lo_abre() {
        String sellado = retos.sellar(new RetoCaptcha("a", 140, T0.plusSeconds(180)));

        assertThat(new RetosCaptchaSellados(new CifradoAesAdapter("secreto")).abrirReto(sellado, T0)).isPresent();
    }
}
