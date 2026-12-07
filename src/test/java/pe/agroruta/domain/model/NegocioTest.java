package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NegocioTest {

    @Test
    void crea_un_negocio_valido_y_recorta_el_nombre() {
        Negocio negocio = Negocio.nuevo("chacra_demo", "  Chacra Demo  ", Plan.CHACRA);

        assertThat(negocio.nombreNegocio()).isEqualTo("Chacra Demo");
        assertThat(negocio.negocioActivo()).isTrue();
        assertThat(negocio.idNegocio()).isNull();
    }

    @Test
    void el_codigo_se_guarda_en_minusculas_y_sin_espacios() {
        assertThat(Negocio.nuevo(" Chacra_Demo ", "Demo", Plan.EMPRESA).identificadorNegocio()).isEqualTo("chacra_demo");
        assertThat(Negocio.normalizar("CHACRA_demo")).isEqualTo("chacra_demo");
        assertThat(Negocio.normalizar(null)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ab", "1chacra", "chacra-demo", "chacra demo", "x`; DROP DATABASE y; --",
            "a1234567890123456789012345678901"})
    void rechaza_identificadores_invalidos(String identificadorNegocio) {
        assertThatThrownBy(() -> Negocio.nuevo(identificadorNegocio, "Demo", Plan.EMPRESA))
                .isInstanceOf(DominioException.class);
    }

    @Test
    void rechaza_nombre_vacio_y_plan_nulo() {
        assertThatThrownBy(() -> Negocio.nuevo("demo", " ", Plan.EMPRESA)).isInstanceOf(DominioException.class);
        assertThatThrownBy(() -> Negocio.nuevo("demo", "Demo", null)).isInstanceOf(DominioException.class);
    }
}

