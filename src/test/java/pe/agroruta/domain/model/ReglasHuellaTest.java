package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class ReglasHuellaTest {

    @Test
    void el_nombre_del_equipo_se_limpia_y_tiene_un_largo_maximo() {
        assertThat(ReglasHuella.nombreEquipo(null)).isEqualTo(ReglasHuella.NOMBRE_POR_DEFECTO);
        assertThat(ReglasHuella.nombreEquipo("   ")).isEqualTo(ReglasHuella.NOMBRE_POR_DEFECTO);
        assertThat(ReglasHuella.nombreEquipo(" Laptop\t de  Ana ")).isEqualTo("Laptop de Ana");
        assertThat(ReglasHuella.nombreEquipo("x".repeat(80))).hasSize(ReglasHuella.LARGO_NOMBRE_EQUIPO);
    }

    @Test
    void solo_aplica_a_cuentas_de_un_negocio_y_el_identificador_no_lleva_datos_personales() {
        assertThat(ReglasHuella.aplicaA("chacra_demo")).isTrue();
        assertThat(ReglasHuella.aplicaA(null)).isFalse();
        assertThat(ReglasHuella.aplicaA(" ")).isFalse();
        assertThat(ReglasHuella.identificadorPersona(12L)).isEqualTo("YWdyb3J1dGEtMTI");
    }

    @Test
    void la_credencial_anota_su_uso() {
        Instant t0 = Instant.parse("2026-12-06T15:00:00Z");
        CredencialHuella c = CredencialHuella.nueva(1L, "id", "llave", 0, "", t0).conId(5L);

        CredencialHuella usada = c.conUso(3, t0.plusSeconds(60));

        assertThat(usada.idHuella()).isEqualTo(5L);
        assertThat(usada.nombreEquipo()).isEqualTo(ReglasHuella.NOMBRE_POR_DEFECTO);
        assertThat(usada.contadorFirmas()).isEqualTo(3);
        assertThat(usada.ultimoUso()).isEqualTo(t0.plusSeconds(60));
        assertThat(usada.fechaRegistro()).isEqualTo(t0);
    }
}
