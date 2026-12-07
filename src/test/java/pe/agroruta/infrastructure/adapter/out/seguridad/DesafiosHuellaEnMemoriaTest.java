package pe.agroruta.infrastructure.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.DesafioHuella;

class DesafiosHuellaEnMemoriaTest {

    private static final Instant T0 = Instant.parse("2026-12-06T15:00:00Z");
    private final DesafiosHuellaEnMemoria desafios = new DesafiosHuellaEnMemoria();

    private static DesafioHuella desafio(String id, Instant vence) {
        return new DesafioHuella(id, DesafioHuella.Tipo.ENTRADA, "chacra_demo", 1L, "ana", "d-" + id, vence);
    }

    @Test
    void cada_desafio_se_entrega_una_sola_vez() {
        desafios.guardar(desafio("a", T0.plusSeconds(300)), T0);

        assertThat(desafios.tomar("a")).isPresent();
        assertThat(desafios.tomar("a")).isEmpty();
        assertThat(desafios.tomar(null)).isEmpty();
    }

    @Test
    void al_llegar_al_tope_borra_los_vencidos_y_si_no_alcanza_no_guarda_mas() {
        for (int i = 0; i < DesafiosHuellaEnMemoria.MAXIMO; i++) {
            desafios.guardar(desafio("v" + i, T0.plusSeconds(1)), T0);
        }
        // Ya vencieron todos: se borran y entra el nuevo.
        desafios.guardar(desafio("nuevo", T0.plusSeconds(400)), T0.plusSeconds(2));
        assertThat(desafios.tomar("v0")).isEmpty();
        assertThat(desafios.tomar("nuevo")).isPresent();

        for (int i = 0; i < DesafiosHuellaEnMemoria.MAXIMO; i++) {
            desafios.guardar(desafio("w" + i, T0.plusSeconds(600)), T0);
        }
        DesafioHuella demas = desafio("demas", T0.plusSeconds(600));
        assertThatThrownBy(() -> desafios.guardar(demas, T0)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sirve_solo_para_su_tipo_su_negocio_y_antes_de_vencer() {
        DesafioHuella d = desafio("a", T0.plusSeconds(300));

        assertThat(d.sirvePara(DesafioHuella.Tipo.ENTRADA, "chacra_demo", T0)).isTrue();
        assertThat(d.sirvePara(DesafioHuella.Tipo.REGISTRO, "chacra_demo", T0)).isFalse();
        assertThat(d.sirvePara(DesafioHuella.Tipo.ENTRADA, "otro", T0)).isFalse();
        assertThat(d.sirvePara(DesafioHuella.Tipo.ENTRADA, "chacra_demo", T0.plusSeconds(300))).isFalse();
    }
}
