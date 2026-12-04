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
import pe.agroruta.domain.model.ConstanciaConsentimiento;
import pe.agroruta.domain.model.DocumentoNoEncontradoException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.MedioConsentimiento;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.ResultadoDocumento.Estado;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.RucObservadoException;
import pe.agroruta.domain.model.TipoComprador;

class CompradoresDocumentoTest {

    private static final PermisoVerificacion CON_PERMISO = new PermisoVerificacion(true, false,
            MedioConsentimiento.PRESENCIAL, "ana");
    private static final PermisoVerificacion RETIRO = new PermisoVerificacion(false, false,
            MedioConsentimiento.MENSAJE, "ana");
    private static final Instant AHORA = Instant.parse("2026-12-01T15:00:00Z");

    private final CompradoresEnMemoria repositorio = new CompradoresEnMemoria();
    private final List<String> consultados = new ArrayList<>();
    private ResultadoDocumento respuesta = encontrado("ANA QUISPE MAMANI", false);
    private final Falsos.ConstanciasEnMemoria constancias = new Falsos.ConstanciasEnMemoria();
    private final AdministrarCompradoresService servicio = new AdministrarCompradoresService(repositorio, d -> {
        consultados.add(d);
        return respuesta;
    }, constancias, Clock.fixed(AHORA, ZoneId.of("America/Lima")));

    private static ResultadoDocumento encontrado(String nombre, boolean simulado) {
        return new ResultadoDocumento(Estado.ENCONTRADO, nombre, null, null, null, simulado);
    }

    private Comprador registrar(String documento, boolean sinVerificar) {
        return servicio.registrar("Anita", TipoComprador.MERCADO, documento, null, "Tacna", null,
                new PermisoVerificacion(true, sinVerificar, MedioConsentimiento.PRESENCIAL, "ana"));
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
                "Ilo", null, CON_PERMISO);
        assertThat(consultados).hasSize(1);
        assertThat(repositorio.compradores.get(0).documentoVerificadoEn()).isEqualTo(AHORA);

        respuesta = ResultadoDocumento.de(Estado.NO_DISPONIBLE);
        Comprador cambiado = servicio.actualizar(c.idComprador(), "Otro nombre", TipoComprador.MERCADO, "87654321",
                null, "Ilo", null, CON_PERMISO);
        assertThat(consultados).hasSize(2);
        assertThat(cambiado.documentoVerificadoEn()).as("ya no está verificado").isNull();
    }

    @Test
    void sin_autorizacion_no_se_consulta_a_una_persona_y_se_guarda_sin_verificar() {
        for (String personal : List.of("12345678", "10123456789", "15123456789")) {
            assertThatThrownBy(() -> servicio.consultarDocumento(personal, false))
                    .isInstanceOf(DominioException.class).hasMessageContaining("autorizó");
            Comprador c = servicio.registrar("Anita", TipoComprador.MERCADO, personal, null, "Tacna", null,
                    PermisoVerificacion.NINGUNO);
            assertThat(c.documentoVerificadoEn()).isNull();
            assertThat(c.autorizacionDatosEn()).isNull();
            assertThat(c.nombreComprador()).isEqualTo("Anita");
        }
        assertThat(consultados).isEmpty();
    }

    @Test
    void el_ruc_de_una_empresa_no_pide_autorizacion() {
        assertThat(servicio.registrar("X SAC", TipoComprador.EMPRESA, "20131312955", null, "Tacna", null,
                PermisoVerificacion.NINGUNO).documentoVerificadoEn()).isEqualTo(AHORA);
    }

    @Test
    void la_autorizacion_queda_con_su_fecha_se_puede_retirar_y_no_pasa_a_otra_persona() {
        Comprador c = registrar("12345678", false);
        assertThat(c.autorizacionDatosEn()).isEqualTo(AHORA);

        Comprador retirada = servicio.actualizar(c.idComprador(), c.nombreComprador(), TipoComprador.MERCADO,
                "12345678", null, "Tacna", null, RETIRO);
        assertThat(retirada.autorizacionDatosEn()).isNull();

        int antes = consultados.size();
        Comprador otra = servicio.actualizar(c.idComprador(), "Otra persona", TipoComprador.MERCADO, "87654321",
                null, "Tacna", null, PermisoVerificacion.NINGUNO);
        assertThat(consultados).hasSize(antes);
        assertThat(otra.documentoVerificadoEn()).isNull();
        assertThat(otra.autorizacionDatosEn()).isNull();
    }

    @Test
    void al_autorizar_y_al_retirar_queda_una_constancia_con_texto_medio_y_usuario() {
        Comprador c = registrar("12345678", false);
        // Editar sin tocar la autorización no agrega constancias.
        servicio.actualizar(c.idComprador(), c.nombreComprador(), TipoComprador.MERCADO, "12345678", null, "Ilo",
                null, CON_PERMISO);
        assertThat(constancias.constancias).hasSize(1);
        ConstanciaConsentimiento otorga = constancias.constancias.get(0);
        assertThat(otorga.accion()).isEqualTo(ConstanciaConsentimiento.Accion.OTORGA);
        assertThat(otorga.texto()).isEqualTo(ConstanciaConsentimiento.TEXTO_VIGENTE).contains("Ley 29733");
        assertThat(otorga.versionTexto()).isEqualTo(ConstanciaConsentimiento.VERSION_VIGENTE);
        assertThat(otorga.medio()).isEqualTo(MedioConsentimiento.PRESENCIAL);
        assertThat(otorga.registradaPor()).isEqualTo("ana");
        assertThat(otorga.registradaEn()).isEqualTo(AHORA);
        assertThat(otorga.documento()).isEqualTo("12345678");

        servicio.actualizar(c.idComprador(), c.nombreComprador(), TipoComprador.MERCADO, "12345678", null, "Ilo",
                null, RETIRO);
        assertThat(constancias.constancias).extracting(ConstanciaConsentimiento::accion)
                .containsExactly(ConstanciaConsentimiento.Accion.OTORGA, ConstanciaConsentimiento.Accion.RETIRA);
        assertThat(constancias.constancias.get(1).medio()).isEqualTo(MedioConsentimiento.MENSAJE);
        assertThat(servicio.constancias(c.idComprador())).hasSize(2);
    }

    @Test
    void autorizar_o_retirar_sin_decir_el_medio_no_se_acepta() {
        assertThatThrownBy(() -> servicio.registrar("Anita", TipoComprador.MERCADO, "12345678", null, "Tacna", null,
                new PermisoVerificacion(true, false))).isInstanceOf(DominioException.class)
                .hasMessageContaining("cómo autorizó");
        Comprador c = registrar("12345678", false);
        assertThatThrownBy(() -> servicio.actualizar(c.idComprador(), c.nombreComprador(), TipoComprador.MERCADO,
                "12345678", null, "Tacna", null, PermisoVerificacion.NINGUNO)).isInstanceOf(DominioException.class);
        assertThat(repositorio.compradores.get(0).autorizacionDatosEn()).as("no cambió nada").isEqualTo(AHORA);
    }

    @Test
    void un_ruc_no_activo_o_no_habido_se_avisa_antes_de_guardar() {
        respuesta = new ResultadoDocumento(Estado.ENCONTRADO, "EMPRESA SAC", "ACTIVO", "NO HABIDO", "TACNA", false);
        assertThatThrownBy(() -> registrar("20131312955", false)).isInstanceOf(RucObservadoException.class)
                .hasMessageContaining("NO HABIDO");
        assertThat(repositorio.compradores).isEmpty();

        Comprador c = registrar("20131312955", true);
        assertThat(c.nombreComprador()).isEqualTo("EMPRESA SAC");
        assertThat(c.documentoVerificadoEn()).as("existe: sí está verificado").isEqualTo(AHORA);
    }

    @Test
    void consultar_exige_un_documento_bien_formado() {
        assertThatThrownBy(() -> servicio.consultarDocumento("123", true)).isInstanceOf(DominioException.class);
        assertThat(servicio.consultarDocumento(" 12345678 ", true).estado()).isEqualTo(Estado.ENCONTRADO);
    }
}
