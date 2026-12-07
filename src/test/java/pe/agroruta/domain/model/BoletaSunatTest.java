package pe.agroruta.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class BoletaSunatTest {

    private static final Instant AHORA = Instant.parse("2026-12-06T15:00:00Z");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 6);
    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1'};

    private static BoletaSunat registrar(String serie, Integer numero, LocalDate fecha, byte[] pdf) {
        return BoletaSunat.registrar(5L, serie, numero, fecha, pdf, "dueno", AHORA, HOY);
    }

    @Test
    void registra_la_boleta_con_la_serie_en_mayusculas() {
        BoletaSunat boleta = registrar(" eb01 ", 15, HOY, PDF);

        assertThat(boleta.numeroCompleto()).isEqualTo("EB01-15");
        assertThat(boleta.idPago()).isEqualTo(5L);
        assertThat(boleta.usuarioRegistro()).isEqualTo("dueno");
        assertThat(boleta.conId(9L).idBoletaSunat()).isEqualTo(9L);
    }

    @Test
    void rechaza_series_y_numeros_invalidos() {
        assertThatThrownBy(() -> registrar("EB1", 15, HOY, PDF)).hasMessageContaining("serie");
        assertThatThrownBy(() -> registrar(null, 15, HOY, PDF)).hasMessageContaining("serie");
        assertThatThrownBy(() -> registrar("EB01", 0, HOY, PDF)).hasMessageContaining("número");
        assertThatThrownBy(() -> registrar("EB01", null, HOY, PDF)).hasMessageContaining("número");
        assertThatThrownBy(() -> registrar("EB01", 100_000_000, HOY, PDF)).hasMessageContaining("número");
    }

    @Test
    void la_fecha_es_obligatoria_y_no_puede_ser_futura() {
        assertThatThrownBy(() -> registrar("EB01", 1, null, PDF)).hasMessageContaining("fecha");
        assertThatThrownBy(() -> registrar("EB01", 1, HOY.plusDays(1), PDF)).hasMessageContaining("futura");
    }

    @Test
    void solo_acepta_un_pdf_de_hasta_2_mb() {
        assertThatThrownBy(() -> registrar("EB01", 1, HOY, null)).hasMessageContaining("Adjunta");
        assertThatThrownBy(() -> registrar("EB01", 1, HOY, new byte[0])).hasMessageContaining("Adjunta");
        assertThatThrownBy(() -> registrar("EB01", 1, HOY, new byte[] {'P', 'K', 3, 4}))
                .hasMessageContaining("no es un PDF");
        assertThatThrownBy(() -> registrar("EB01", 1, HOY, new byte[] {'%', 'P'}))
                .hasMessageContaining("no es un PDF");
        byte[] grande = new byte[BoletaSunat.TAMANO_MAXIMO_PDF + 1];
        grande[0] = '%';
        assertThatThrownBy(() -> registrar("EB01", 1, HOY, grande)).hasMessageContaining("2 MB");
    }
}
