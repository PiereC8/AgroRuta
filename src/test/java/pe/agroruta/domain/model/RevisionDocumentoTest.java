package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.ResultadoDocumento.Estado;
import pe.agroruta.domain.model.ResultadoDocumento.Local;

class RevisionDocumentoTest {

    private static ResultadoDocumento ruc(String estado, String condicion, List<Local> locales) {
        return new ResultadoDocumento(Estado.ENCONTRADO, "AGROEXPORT DEL SUR S.A.C.", estado, condicion, "TACNA",
                false, null, locales);
    }

    @Test
    void el_nombre_coincide_sin_importar_tildes_mayusculas_orden_ni_sac() {
        assertThat(ComparadorNombres.coincide("José Pérez", "PEREZ QUISPE JOSE")).isTrue();
        assertThat(ComparadorNombres.coincide("ana maria quispe", "QUISPE MAMANI ANA MARIA")).isTrue();
        assertThat(ComparadorNombres.coincide("Agroexport del Sur SAC", "AGROEXPORT DEL SUR S.A.C.")).isTrue();
        assertThat(ComparadorNombres.coincide("Muñoz", "MUNOZ RIOS LUIS")).isTrue();

        assertThat(ComparadorNombres.coincide("Juan Pérez", "PEREZ QUISPE JOSE")).isFalse();
        assertThat(ComparadorNombres.coincide("SAC", "AGROEXPORT DEL SUR S.A.C.")).as("solo palabras vacías").isFalse();
        assertThat(ComparadorNombres.coincide("", "X")).isFalse();
    }

    @Test
    void sin_nombre_escrito_no_hay_comparacion() {
        assertThat(ruc("ACTIVO", "HABIDO", List.of()).nombreCoincide(" ")).isNull();
        assertThat(ResultadoDocumento.de(Estado.NO_ENCONTRADO).nombreCoincide("Ana")).isNull();
        assertThat(ruc("ACTIVO", "HABIDO", List.of()).nombreCoincide("Agroexport")).isTrue();
    }

    @Test
    void un_ruc_debe_estar_activo_y_habido() {
        assertThat(ruc("ACTIVO", "HABIDO", List.of()).observacionSunat()).isNull();
        assertThat(ruc("ACTIVO", "NO HABIDO", List.of()).observacionSunat()).contains("NO HABIDO");
        assertThat(ruc("BAJA DE OFICIO", "HABIDO", List.of()).observacionSunat()).contains("BAJA DE OFICIO");
        assertThat(ruc("SUSPENSION TEMPORAL", null, List.of()).observacionSunat()).contains("SUSPENSION");
        // Un DNI no trae estado de SUNAT: nada que observar.
        assertThat(new ResultadoDocumento(Estado.ENCONTRADO, "ANA", null, null, null, false).observacionSunat())
                .isNull();
    }

    @Test
    void dice_si_tiene_un_local_en_la_ciudad_del_comprador() {
        ResultadoDocumento r = ruc("ACTIVO", "HABIDO", List.of(
                new Local("DOMICILIO FISCAL", "AV. BOLOGNESI 100", "TACNA", "TACNA", "TACNA"),
                new Local("DEPOSITO", "CAR. SUR KM 5", "LURÍN", "LIMA", "LIMA")));

        assertThat(r.tieneLocalEn("Lurin")).isTrue();
        assertThat(r.tieneLocalEn("lima")).isTrue();
        assertThat(r.tieneLocalEn("Arequipa")).isFalse();
        assertThat(r.tieneLocalEn(null)).isNull();
        assertThat(ruc("ACTIVO", "HABIDO", List.of()).tieneLocalEn("Tacna")).as("sin locales no se sabe").isNull();
    }
}
