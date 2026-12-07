package pe.agroruta.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.HuellaNoValidaException;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.in.AutenticarEnlaceUseCase;
import pe.agroruta.domain.port.in.EntrarConHuellaUseCase;
import pe.agroruta.domain.port.in.EntrarConHuellaUseCase.OpcionesEntrada;
import pe.agroruta.domain.port.in.HuellasEquipoUseCase;
import pe.agroruta.domain.port.in.HuellasEquipoUseCase.OpcionesRegistro;
import pe.agroruta.domain.port.in.IniciarSesionUseCase.Resultado;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaEntrada;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaRegistro;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;
import pe.agroruta.infrastructure.config.TenantContext;

@WebMvcTest(controllers = {HuellaEquipoController.class, HuellaAccesoController.class})
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, HuellaWebTest.Configuracion.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8"})
class HuellaWebTest {

    @TestConfiguration
    static class Configuracion {
        @Bean
        Clock reloj() {
            return Clock.fixed(T0, ZoneOffset.UTC);
        }
    }

    private static final Instant T0 = Instant.parse("2026-12-06T15:00:00Z");
    private static final CredencialHuella HUELLA = new CredencialHuella(7L, 2L, "cred-1", "llave-secreta", 0,
            "Laptop de Ana", T0, null);

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    HuellasEquipoUseCase huellas;
    @MockitoBean
    EntrarConHuellaUseCase entrar;
    @MockitoBean
    AutenticarEnlaceUseCase enlaces;

    private String bearer(Rol rol) {
        return "Bearer " + jwt.emitir("chacra_demo", "dueno.demo", rol);
    }

    @Test
    void el_dueno_registra_lista_y_quita_huellas_sin_ver_la_llave() throws Exception {
        when(huellas.opcionesRegistro("chacra_demo", 2L)).thenReturn(new OpcionesRegistro("id-1", "desafio",
                "localhost", "persona", "ana", List.of()));
        when(huellas.registrar(eq("chacra_demo"), eq("id-1"), eq("Laptop de Ana"), any())).thenReturn(HUELLA);
        when(huellas.listar()).thenReturn(List.of(HUELLA));

        mvc.perform(post("/api/equipo/2/huellas/opciones").header("Authorization", bearer(Rol.DUENO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desafio").value("desafio"))
                .andExpect(jsonPath("$.dominio").value("localhost"));
        mvc.perform(post("/api/equipo/huellas").header("Authorization", bearer(Rol.DUENO))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idDesafio\":\"id-1\",\"nombreEquipo\":\"Laptop de Ana\","
                                + "\"objetoAtestacion\":\"oA\",\"datosCliente\":\"dC\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idHuella").value(7))
                .andExpect(jsonPath("$.llavePublica").doesNotExist());
        mvc.perform(get("/api/equipo/huellas").header("Authorization", bearer(Rol.DUENO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombreEquipo").value("Laptop de Ana"))
                .andExpect(jsonPath("$[0].idCredencial").doesNotExist());
        mvc.perform(delete("/api/equipo/huellas/7").header("Authorization", bearer(Rol.DUENO)))
                .andExpect(status().isNoContent());

        ArgumentCaptor<RespuestaRegistro> respuesta = ArgumentCaptor.forClass(RespuestaRegistro.class);
        verify(huellas).registrar(eq("chacra_demo"), eq("id-1"), eq("Laptop de Ana"), respuesta.capture());
        assertThat(respuesta.getValue()).isEqualTo(new RespuestaRegistro("oA", "dC"));
        verify(huellas).quitar(7L);
    }

    @Test
    void el_operador_no_registra_huellas() throws Exception {
        mvc.perform(post("/api/equipo/2/huellas/opciones").header("Authorization", bearer(Rol.OPERADOR)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/equipo/huellas"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void entra_con_huella_sin_sesion_previa_y_en_el_negocio_indicado() throws Exception {
        when(entrar.opciones("chacra_demo", "dueno.demo")).thenAnswer(i -> {
            assertThat(TenantContext.actual()).contains("chacra_demo");
            return new OpcionesEntrada("id-2", "desafio", "localhost", List.of("cred-1"));
        });
        when(entrar.entrar(eq("chacra_demo"), eq("id-2"), any()))
                .thenReturn(new Resultado("token-x", Rol.DUENO, "chacra_demo"));

        mvc.perform(post("/api/auth/huella/opciones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\" chacra_demo \",\"nombreUsuario\":\"dueno.demo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permitidas[0]").value("cred-1"));
        mvc.perform(post("/api/auth/huella").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"idDesafio\":\"id-2\","
                                + "\"idCredencial\":\"cred-1\",\"datosAutenticador\":\"aD\",\"datosCliente\":\"dC\","
                                + "\"firma\":\"f\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-x"))
                .andExpect(jsonPath("$.requiereCodigo").value(false));

        ArgumentCaptor<RespuestaEntrada> respuesta = ArgumentCaptor.forClass(RespuestaEntrada.class);
        verify(entrar).entrar(eq("chacra_demo"), eq("id-2"), respuesta.capture());
        assertThat(respuesta.getValue()).isEqualTo(new RespuestaEntrada("cred-1", "aD", "dC", "f"));
    }

    @Test
    void una_huella_que_no_cuadra_responde_401_y_faltan_datos_400() throws Exception {
        when(entrar.entrar(eq("chacra_demo"), eq("id-2"), any())).thenThrow(new HuellaNoValidaException());

        mvc.perform(post("/api/auth/huella").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"idDesafio\":\"id-2\","
                                + "\"idCredencial\":\"c\",\"datosAutenticador\":\"a\",\"datosCliente\":\"d\","
                                + "\"firma\":\"f\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value(HuellaNoValidaException.MENSAJE));
        mvc.perform(post("/api/auth/huella/opciones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\"}"))
                .andExpect(status().isBadRequest());
    }
}
