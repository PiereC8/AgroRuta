package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Random;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.ReglasCaptcha;
import pe.agroruta.domain.port.in.CaptchaUseCase.Reto;
import pe.agroruta.infrastructure.adapter.out.seguridad.RetosCaptchaEnMemoria;

class CaptchaServiceTest {

    private final RelojMutable reloj = new RelojMutable(Instant.parse("2026-12-06T15:00:00Z"));
    /** Guarda la posición que se mandó dibujar: es la única forma de saber dónde quedó la bandera. */
    private int bandera = -1;
    private final CaptchaService servicio = new CaptchaService(new RetosCaptchaEnMemoria(), posicion -> {
        bandera = posicion;
        return "imagen-" + posicion;
    }, new Falsos.GeneradorTokenFalso(), new Random(7), reloj);

    @Test
    void el_reto_trae_la_imagen_y_el_camion_nunca_empieza_mirando_a_la_bandera() {
        for (int i = 0; i < 200; i++) {
            Reto reto = servicio.nuevo();

            assertThat(reto.imagen()).isEqualTo("imagen-" + bandera);
            assertThat(reto.posiciones()).isEqualTo(ReglasCaptcha.POSICIONES);
            assertThat(reto.posicionInicial()).isBetween(0, ReglasCaptcha.POSICIONES - 1).isNotEqualTo(bandera);
            assertThat(bandera).isBetween(0, ReglasCaptcha.POSICIONES - 1);
        }
    }

    @Test
    void con_el_camion_hacia_la_bandera_pasa_y_el_reto_no_se_puede_volver_a_usar() {
        Reto reto = servicio.nuevo();

        assertThatCode(() -> servicio.comprobar(reto.idReto(), bandera)).doesNotThrowAnyException();
        int posicion = bandera;
        assertThatThrownBy(() -> servicio.comprobar(reto.idReto(), posicion))
                .isInstanceOf(DominioException.class).hasMessage(ReglasCaptcha.INCORRECTO);
    }

    @Test
    void una_vuelta_completa_de_mas_tambien_cuenta() {
        Reto reto = servicio.nuevo();

        assertThatCode(() -> servicio.comprobar(reto.idReto(), bandera + ReglasCaptcha.POSICIONES))
                .doesNotThrowAnyException();
    }

    @Test
    void mirando_a_otro_lado_falla_y_gasta_el_reto() {
        Reto reto = servicio.nuevo();
        int correcta = bandera;

        assertThatThrownBy(() -> servicio.comprobar(reto.idReto(), correcta + 1))
                .isInstanceOf(DominioException.class).hasMessage(ReglasCaptcha.INCORRECTO);
        // No se puede seguir probando con el mismo reto hasta acertar.
        assertThatThrownBy(() -> servicio.comprobar(reto.idReto(), correcta)).isInstanceOf(DominioException.class);
    }

    @Test
    void sin_reto_sin_posicion_o_con_un_reto_inventado_falla() {
        Reto reto = servicio.nuevo();

        assertThatThrownBy(() -> servicio.comprobar(null, bandera)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.comprobar("inventado", bandera)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.comprobar(reto.idReto(), null)).isInstanceOf(DominioException.class);
    }

    @Test
    void a_los_3_minutos_el_reto_ya_vencio() {
        Reto reto = servicio.nuevo();
        reloj.avanzar(ReglasCaptcha.VIGENCIA);

        assertThatThrownBy(() -> servicio.comprobar(reto.idReto(), bandera)).isInstanceOf(DominioException.class);
    }

    @Test
    void un_segundo_antes_de_vencer_todavia_sirve() {
        Reto reto = servicio.nuevo();
        reloj.avanzar(ReglasCaptcha.VIGENCIA.minus(Duration.ofSeconds(1)));

        assertThatCode(() -> servicio.comprobar(reto.idReto(), bandera)).doesNotThrowAnyException();
    }
}
