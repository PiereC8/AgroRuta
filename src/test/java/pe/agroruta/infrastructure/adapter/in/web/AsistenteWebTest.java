package pe.agroruta.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import pe.agroruta.domain.model.RespuestaAsistente;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.in.PreguntarAsistenteUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;

@WebMvcTest(controllers = AsistenteController.class)
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, AsistenteWebTest.Reloj.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8"})
class AsistenteWebTest {

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"), ZoneId.of("America/Lima"));
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    PreguntarAsistenteUseCase asistente;

    private ResultActions preguntar(String token, String cuerpo)
            throws Exception {
        var pedido = post("/api/asistente").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        return mvc.perform(token == null ? pedido : pedido.header("Authorization", "Bearer " + token));
    }

    @Test
    void sin_sesion_responde_401() throws Exception {
        preguntar(null, "{\"pregunta\":\"hola\"}").andExpect(status().isUnauthorized());
        verify(asistente, never()).preguntar(anyString(), any(), anyString());
    }

    @Test
    void el_dueno_y_el_operador_preguntan_y_el_rol_sale_del_token() throws Exception {
        when(asistente.preguntar(anyString(), any(), anyString()))
                .thenReturn(new RespuestaAsistente("Hubo 3 entregas [Este mes].", "datos", false, 19, false));

        preguntar(jwt.emitir("empresa_demo", "operador.uno", Rol.OPERADOR),
                "{\"pregunta\":\"¿Cuántas entregas?\",\"rol\":\"DUENO\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuesta").value("Hubo 3 entregas [Este mes]."))
                .andExpect(jsonPath("$.fueraDeAlcance").value(false));
        verify(asistente).preguntar("empresa_demo/operador.uno", Rol.OPERADOR, "¿Cuántas entregas?");

        preguntar(jwt.emitir("empresa_demo", "dueno.empresa", Rol.DUENO), "{\"pregunta\":\"¿Cuánto me deben?\"}")
                .andExpect(status().isOk());
        verify(asistente).preguntar(eq("empresa_demo/dueno.empresa"), eq(Rol.DUENO), eq("¿Cuánto me deben?"));
    }
}
