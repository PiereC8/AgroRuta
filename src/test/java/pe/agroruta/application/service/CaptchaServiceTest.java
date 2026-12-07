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
import pe.agroruta.domain.port.in.CaptchaUseCase.Pase;
import pe.agroruta.domain.port.in.CaptchaUseCase.Reto;
import pe.agroruta.domain.port.out.DibujoCaptchaPort.Dibujo;
import pe.agroruta.infrastructure.adapter.out.seguridad.CifradoAesAdapter;
import pe.agroruta.infrastructure.adapter.out.seguridad.RetosCaptchaSellados;

class CaptchaServiceTest {

    private final RelojMutable reloj = new RelojMutable(Instant.parse("2026-12-06T15:00:00Z"));
    /** Guarda dónde se mandó dibujar el hueco: es la única forma de saberlo. */
    private int huecoX = -1;
    private int huecoY = -1;
    private final CaptchaService servicio = nuevoServicio();

    private CaptchaService nuevoServicio() {
        return new CaptchaService(new RetosCaptchaSellados(new CifradoAesAdapter("secreto-de-prueba")), (x, y) -> {
            huecoX = x;
            huecoY = y;
            return new Dibujo("fondo-" + x, "pieza-" + y);
        }, new Falsos.GeneradorTokenFalso(), new Random(7), reloj);
    }

    @Test
    void el_reto_trae_las_imagenes_y_la_altura_pero_no_la_posicion_del_hueco() {
        for (int i = 0; i < 300; i++) {
            Reto reto = servicio.nuevo();

            assertThat(reto.fondo()).isEqualTo("fondo-" + huecoX);
            assertThat(reto.pieza()).isEqualTo("pieza-" + huecoY);
            assertThat(reto.alturaPieza()).isEqualTo(huecoY);
            assertThat(reto.ancho()).isEqualTo(ReglasCaptcha.ANCHO);
            assertThat(reto.alto()).isEqualTo(ReglasCaptcha.ALTO);
            assertThat(reto.ladoPieza()).isEqualTo(ReglasCaptcha.CAJA_PIEZA);
            // El identificador va sellado: no deja ver la posición del hueco.
            assertThat(reto.idReto()).doesNotContain("|" + huecoX + "|");
            // El hueco nunca está donde empieza la pieza y la pieza cabe entera en la imagen.
            assertThat(huecoX).isBetween(ReglasCaptcha.HUECO_MINIMO, ReglasCaptcha.HUECO_MAXIMO);
            assertThat(huecoY).isBetween(0, ReglasCaptcha.ALTO - ReglasCaptcha.CAJA_PIEZA);
        }
    }

    @Test
    void con_la_pieza_en_el_hueco_entrega_un_pase_y_el_reto_no_se_puede_volver_a_usar() {
        Reto reto = servicio.nuevo();

        Pase pase = servicio.verificar(reto.idReto(), huecoX);

        assertThat(pase.pase()).isNotBlank();
        assertThat(pase.segundos()).isEqualTo(ReglasCaptcha.VIGENCIA_PASE.toSeconds());
        int x = huecoX;
        assertThatThrownBy(() -> servicio.verificar(reto.idReto(), x))
                .isInstanceOf(DominioException.class).hasMessage(ReglasCaptcha.VENCIDO);
    }

    @Test
    void el_pase_sirve_para_un_solo_formulario() {
        Reto reto = servicio.nuevo();
        String pase = servicio.verificar(reto.idReto(), huecoX).pase();

        assertThatCode(() -> servicio.comprobar(pase)).doesNotThrowAnyException();
        assertThatThrownBy(() -> servicio.comprobar(pase))
                .isInstanceOf(DominioException.class).hasMessage(ReglasCaptcha.SIN_VERIFICAR);
    }

    @Test
    void el_identificador_del_reto_no_sirve_como_pase() {
        Reto reto = servicio.nuevo();

        assertThatThrownBy(() -> servicio.comprobar(reto.idReto())).isInstanceOf(DominioException.class);
    }

    @Test
    void acepta_unos_pixeles_de_error_hacia_cada_lado() {
        Reto antes = servicio.nuevo();
        assertThatCode(() -> servicio.verificar(antes.idReto(), huecoX - ReglasCaptcha.TOLERANCIA))
                .doesNotThrowAnyException();
        Reto despues = servicio.nuevo();
        assertThatCode(() -> servicio.verificar(despues.idReto(), huecoX + ReglasCaptcha.TOLERANCIA))
                .doesNotThrowAnyException();
    }

    @Test
    void lejos_del_hueco_falla_y_gasta_el_reto() {
        Reto reto = servicio.nuevo();
        int x = huecoX;

        assertThatThrownBy(() -> servicio.verificar(reto.idReto(), x + ReglasCaptcha.TOLERANCIA + 1))
                .isInstanceOf(DominioException.class).hasMessage(ReglasCaptcha.INCORRECTO);
        // No se puede seguir probando con el mismo reto hasta acertar.
        assertThatThrownBy(() -> servicio.verificar(reto.idReto(), x)).isInstanceOf(DominioException.class);
    }

    @Test
    void sin_reto_sin_posicion_o_con_un_reto_inventado_falla() {
        Reto reto = servicio.nuevo();

        assertThatThrownBy(() -> servicio.verificar(null, huecoX)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.verificar("inventado", huecoX)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.verificar(reto.idReto(), null)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.comprobar(null)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> servicio.comprobar("inventado")).isInstanceOf(DominioException.class);
    }

    @Test
    void a_los_3_minutos_el_reto_ya_vencio() {
        Reto reto = servicio.nuevo();
        reloj.avanzar(ReglasCaptcha.VIGENCIA);

        assertThatThrownBy(() -> servicio.verificar(reto.idReto(), huecoX))
                .isInstanceOf(DominioException.class).hasMessage(ReglasCaptcha.VENCIDO);
    }

    @Test
    void un_segundo_antes_de_vencer_todavia_sirve() {
        Reto reto = servicio.nuevo();
        reloj.avanzar(ReglasCaptcha.VIGENCIA.minus(Duration.ofSeconds(1)));

        assertThatCode(() -> servicio.verificar(reto.idReto(), huecoX)).doesNotThrowAnyException();
    }

    @Test
    void el_pase_vence() {
        Reto reto = servicio.nuevo();
        String pase = servicio.verificar(reto.idReto(), huecoX).pase();
        reloj.avanzar(ReglasCaptcha.VIGENCIA_PASE);

        assertThatThrownBy(() -> servicio.comprobar(pase))
                .isInstanceOf(DominioException.class).hasMessage(ReglasCaptcha.SIN_VERIFICAR);
    }

    @Test
    void el_reto_sigue_sirviendo_si_el_servidor_se_reinicia() {
        Reto reto = servicio.nuevo();
        int x = huecoX;

        // Otro servicio con la misma clave y sin nada en memoria, como tras despertar en Render.
        CaptchaService tras = nuevoServicio();
        String pase = tras.verificar(reto.idReto(), x).pase();

        assertThatCode(() -> nuevoServicio().comprobar(pase)).doesNotThrowAnyException();
    }
}
