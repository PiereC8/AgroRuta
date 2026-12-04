package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ArchivoTest {

    @Test
    void dos_archivos_con_el_mismo_contenido_son_iguales() {
        Archivo uno = new Archivo("reporte.pdf", "application/pdf", new byte[] {1, 2, 3});
        Archivo otro = new Archivo("reporte.pdf", "application/pdf", new byte[] {1, 2, 3});

        assertThat(uno).isEqualTo(otro).hasSameHashCodeAs(otro);
        assertThat(uno).isNotEqualTo(new Archivo("reporte.pdf", "application/pdf", new byte[] {9}));
        assertThat(uno.toString()).isEqualTo("Archivo[reporte.pdf, application/pdf, 3 bytes]");
    }
}
