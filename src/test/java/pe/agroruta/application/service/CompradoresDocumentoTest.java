package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.Falsos.CompradoresEnMemoria;
import pe.agroruta.domain.model.Comprador;
import pe.agroruta.domain.model.DocumentoNoEncontradoException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.ResultadoDocumento.Estado;
import pe.agroruta.domain.model.TipoComprador;

class CompradoresDocumentoTest {

    private static final Instant AHORA = Instant.parse("2026-12-01T15:00:00Z");

    private final CompradoresEnMemoria repositorio = new CompradoresEnMemoria();
    private final List<String> consultados = new ArrayList<>();
    private ResultadoDocumento respuesta = encontrado("ANA QUISPE MAMANI", false);
    private final AdministrarCompradoresService servicio = new AdministrarCompradoresService(repositorio, d -> {
        consultados.add(d);
        return respuesta;
    }, Clock.fixed(AHORA, ZoneId.of("America/Lima")));

    private static ResultadoDocumento encontrado(String nombre, boolean simulado) {
        return new ResultadoDocumento(Estado.ENCONTRADO, nombre, null, null, null, simulado);
    }

    private Comprador registrar(String documento, boolean sinVerificar) {
        return servicio.registrar("Anita", TipoComprador.MERCADO, documento, null, "Tacna", null, sinVerificar);
    }

    @Test
    void guarda_el_nombre_oficial_y_la_fecha_de_verificacion() {
        Comprador c = registrar("12345678", false);

        assertThat(c.nombreComprador()).isEqualTo("ANA QUISPE MAMANI");
        assertThat(c.documentoVerificadoEn()).isEqualTo(AHORA);
        assertThat(repositorio.compradores).containsExactly(c);
    }

    @Test
    void sin_documento_no_se_consulta_nada() {
        assertThat(registrar(null, false).documentoVerificadoEn()).isNull();
        assertThat(consultados).isEmpty();
    }

    @Test
    void si_no_existe_no_se_guarda_salvo_que_se_acepte_sin_verificar() {
        respuesta = ResultadoDocumento.de(Estado.NO_ENCONTRADO);
        assertThatThrownBy(() -> registrar("12345678", false)).isInstanceOf(DocumentoNoEncontradoException.class)
                .hasMessageContaining("RENIEC");
        assertThatThrownBy(() -> registrar("20131312955", false)).hasMessageContaining("SUNAT");
        assertThat(repositorio.compradores).isEmpty();

        Comprador c = registrar("12345678", true);
        assertThat(c.nombreComprador()).isEqualTo("Anita");
        assertThat(c.documentoVerificadoEn()).isNull();
    }

    @Test
    void si_el_padron_no_responde_o_es_simulado_se_guarda_sin_verificar() {
        respuesta = ResultadoDocumento.de(Estado.NO_DISPONIBLE);
        assertThat(registrar("12345678", false).documentoVerificadoEn()).isNull();
        respuesta = encontrado("PERSONA DE PRUEBA", true);
        Comprador c = registrar("87654321", false);
        assertThat(c.documentoVerificadoEn()).isNull();
        assertThat(c.nombreComprador()).isEqualTo("Anita");
    }

    @Test
    void al_editar_solo_se_vuelve_a_consultar_si_cambia_el_documento_o_el_nombre() {
        Comprador c = registrar("12345678", false);
        servicio.actualizar(c.idComprador(), c.nombreComprador(), TipoComprador.MERCADO, "12345678", "987654321",
                "Ilo", null, false);
        assertThat(consultados).hasSize(1);
        assertThat(repositorio.compradores.get(0).documentoVerificadoEn()).isEqualTo(AHORA);

        respuesta = ResultadoDocumento.de(Estado.NO_DISPONIBLE);
        Comprador cambiado = servicio.actualizar(c.idComprador(), "Otro nombre", TipoComprador.MERCADO, "87654321",
                null, "Ilo", null, false);
        assertThat(consultados).hasSize(2);
        assertThat(cambiado.documentoVerificadoEn()).as("ya no está verificado").isNull();
    }

    @Test
    void consultar_exige_un_documento_bien_formado() {
        assertThatThrownBy(() -> servicio.consultarDocumento("123")).isInstanceOf(DominioException.class);
        assertThat(servicio.consultarDocumento(" 12345678 ").estado()).isEqualTo(Estado.ENCONTRADO);
    }
}
