package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.Falsos.TransporteEnMemoria;
import pe.agroruta.domain.model.ConstanciaConductor;
import pe.agroruta.domain.model.ConstanciaConsentimiento;
import pe.agroruta.domain.model.DocumentoNoEncontradoException;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.MedioConsentimiento;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.ResultadoDocumento.Estado;
import pe.agroruta.domain.model.Transportista;

class ConductoresDniTest {

    private static final PermisoVerificacion CON_PERMISO = new PermisoVerificacion(true, false,
            MedioConsentimiento.PRESENCIAL, "ana");
    private static final Instant AHORA = Instant.parse("2026-12-09T15:00:00Z");

    private final TransporteEnMemoria transporte = new TransporteEnMemoria();
    private final List<String> consultados = new ArrayList<>();
    private ResultadoDocumento respuesta = encontrado("JUAN CONDORI TICONA", false);
    private final AdministrarTransporteService servicio = new AdministrarTransporteService(transporte, d -> {
        consultados.add(d);
        return respuesta;
    }, Clock.fixed(AHORA, ZoneId.of("America/Lima")));

    private static ResultadoDocumento encontrado(String nombre, boolean simulado) {
        return new ResultadoDocumento(Estado.ENCONTRADO, nombre, null, null, null, simulado);
    }

    private Transportista registrar(String dni, PermisoVerificacion permiso) {
        return servicio.registrarTransportista("Juan", "963 118 245", dni, permiso);
    }

    @Test
    void con_autorizacion_guarda_el_nombre_de_reniec_y_la_constancia() {
        Transportista t = registrar("12345678", CON_PERMISO);

        assertThat(t.nombreTransportista()).isEqualTo("JUAN CONDORI TICONA");
        assertThat(t.dniVerificadoEn()).isEqualTo(AHORA);
        assertThat(t.autorizacionDatosEn()).isEqualTo(AHORA);
        ConstanciaConductor constancia = transporte.constancias.get(0);
        assertThat(constancia.accion()).isEqualTo(ConstanciaConsentimiento.Accion.OTORGA);
        assertThat(constancia.texto()).isEqualTo(ConstanciaConductor.TEXTO_VIGENTE).contains("RENIEC", "Ley 29733");
        assertThat(constancia.registradaPor()).isEqualTo("ana");
    }

    @Test
    void sin_autorizacion_no_consulta_a_reniec() {
        Transportista t = registrar("12345678", PermisoVerificacion.NINGUNO);

        assertThat(consultados).isEmpty();
        assertThat(t.nombreTransportista()).isEqualTo("Juan");
        assertThat(t.dniVerificadoEn()).isNull();
        assertThat(transporte.constancias).isEmpty();
    }

    @Test
    void si_reniec_no_tiene_el_dni_avisa_y_no_guarda() {
        respuesta = ResultadoDocumento.de(Estado.NO_ENCONTRADO);

        assertThatThrownBy(() -> registrar("12345678", CON_PERMISO))
                .isInstanceOf(DocumentoNoEncontradoException.class)
                .hasMessageContaining("RENIEC");
        assertThat(transporte.transportistas).isEmpty();
    }

    @Test
    void si_el_usuario_acepta_lo_guarda_sin_verificar() {
        respuesta = ResultadoDocumento.de(Estado.NO_ENCONTRADO);

        Transportista t = registrar("12345678",
                new PermisoVerificacion(true, true, MedioConsentimiento.PRESENCIAL, "ana"));

        assertThat(t.dniVerificadoEn()).isNull();
        assertThat(t.nombreTransportista()).isEqualTo("Juan");
    }

    @Test
    void un_dato_simulado_o_una_caida_no_dan_por_verificado() {
        respuesta = encontrado("PERSONA DE PRUEBA", true);
        assertThat(registrar("12345678", CON_PERMISO).dniVerificadoEn()).isNull();

        respuesta = ResultadoDocumento.de(Estado.NO_DISPONIBLE);
        assertThat(registrar("87654321", CON_PERMISO).dniVerificadoEn()).isNull();
    }

    @Test
    void para_autorizar_hace_falta_el_medio() {
        assertThatThrownBy(() -> registrar("12345678", new PermisoVerificacion(true, false, null, "ana")))
                .isInstanceOf(DominioException.class);
        assertThat(consultados).isEmpty();
    }

    @Test
    void al_editar_sin_cambiar_dni_ni_nombre_no_vuelve_a_consultar() {
        Transportista t = registrar("12345678", CON_PERMISO);

        Transportista editado = servicio.editarTransportista(t.idTransportista(), t.nombreTransportista(),
                "952 000 111", "12345678", CON_PERMISO);

        assertThat(consultados).hasSize(1);
        assertThat(editado.dniVerificadoEn()).isEqualTo(AHORA);
        assertThat(transporte.constancias).hasSize(1);
    }

    @Test
    void si_cambia_el_dni_vuelve_a_consultar() {
        Transportista t = registrar("12345678", CON_PERMISO);
        respuesta = encontrado("PEDRO MAMANI QUISPE", false);

        Transportista editado = servicio.editarTransportista(t.idTransportista(), t.nombreTransportista(), null,
                "87654321", CON_PERMISO);

        assertThat(consultados).containsExactly("12345678", "87654321");
        assertThat(editado.nombreTransportista()).isEqualTo("PEDRO MAMANI QUISPE");
        assertThat(transporte.constancias).hasSize(2);
    }

    @Test
    void retirar_la_autorizacion_deja_constancia() {
        Transportista t = registrar("12345678", CON_PERMISO);

        Transportista editado = servicio.editarTransportista(t.idTransportista(), t.nombreTransportista(), null,
                "12345678", new PermisoVerificacion(false, false, MedioConsentimiento.MENSAJE, "ana"));

        assertThat(editado.autorizacionDatosEn()).isNull();
        assertThat(servicio.constancias(t.idTransportista())).extracting(ConstanciaConductor::accion)
                .containsExactlyInAnyOrder(ConstanciaConsentimiento.Accion.OTORGA,
                        ConstanciaConsentimiento.Accion.RETIRA);
    }

    @Test
    void la_busqueda_pide_autorizacion() {
        assertThatThrownBy(() -> servicio.consultarDni("12345678", false)).isInstanceOf(DominioException.class);
        assertThat(servicio.consultarDni("12345678", true).nombre()).isEqualTo("JUAN CONDORI TICONA");
    }
}
