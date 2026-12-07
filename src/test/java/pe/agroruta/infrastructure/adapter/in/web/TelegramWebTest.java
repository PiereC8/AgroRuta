package pe.agroruta.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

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

import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.EnlaceTelegram;
import pe.agroruta.domain.model.MensajeTelegram;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.in.AtenderTelegramUseCase;
import pe.agroruta.domain.port.in.ConductorTelegramUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;

@WebMvcTest(controllers = {WebhookTelegramController.class, TelegramController.class})
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, TelegramWebTest.Reloj.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8",
        "agroruta.telegram.secreto-webhook=clave_del_webhook_123"})
class TelegramWebTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");
    private static final String MENSAJE = "{\"update_id\":1,\"message\":{\"chat\":{\"id\":42,\"type\":\"private\"},"
            + "\"text\":\"/start abc\"}}";

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneId.of("America/Lima"));
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    AtenderTelegramUseCase atender;
    @MockitoBean
    ConductorTelegramUseCase conductor;

    private org.springframework.test.web.servlet.ResultActions webhook(String clave, String cuerpo) throws Exception {
        var pedido = post("/api/webhooks/telegram").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        return mvc.perform(clave == null ? pedido : pedido.header("X-Telegram-Bot-Api-Secret-Token", clave));
    }

    @Test
    void sin_la_clave_o_con_otra_responde_401_y_no_atiende_nada() throws Exception {
        webhook(null, MENSAJE).andExpect(status().isUnauthorized());
        webhook("otra", MENSAJE).andExpect(status().isUnauthorized());
        verify(atender, never()).atender(any());
    }

    @Test
    void con_la_clave_atiende_mensajes_y_botones_de_chats_privados() throws Exception {
        webhook("clave_del_webhook_123", MENSAJE).andExpect(status().isOk());
        verify(atender).atender(new MensajeTelegram(42L, "/start abc", null, null));

        webhook("clave_del_webhook_123", "{\"callback_query\":{\"id\":\"b9\",\"from\":{\"id\":42},"
                + "\"message\":{\"chat\":{\"id\":42,\"type\":\"private\"}},\"data\":\"r:neg:7\"}}")
                .andExpect(status().isOk());
        verify(atender).atender(new MensajeTelegram(42L, null, "b9", "r:neg:7"));
    }

    @Test
    void ignora_grupos_y_responde_200_aunque_falle_por_dentro() throws Exception {
        webhook("clave_del_webhook_123", "{\"message\":{\"chat\":{\"id\":-5,\"type\":\"group\"},\"text\":\"/start\"}}")
                .andExpect(status().isOk());
        verify(atender, never()).atender(any());

        org.mockito.Mockito.doThrow(new IllegalStateException("x")).when(atender).atender(any());
        webhook("clave_del_webhook_123", MENSAJE).andExpect(status().isOk());
    }

    @Test
    void conectar_es_solo_del_duenio_y_ver_es_de_ambos() throws Exception {
        String dueno = "Bearer " + jwt.emitir("sol_de_tacna", "dueno", Rol.DUENO);
        String operador = "Bearer " + jwt.emitir("sol_de_tacna", "operador", Rol.OPERADOR);
        when(conductor.enlaceDeConexion("sol_de_tacna", 3L))
                .thenReturn(new EnlaceTelegram("https://t.me/agroruta_bot?start=abc", AHORA.plusSeconds(86400)));
        when(conductor.conectados("sol_de_tacna")).thenReturn(List.of(3L));
        when(conductor.avisos("sol_de_tacna")).thenReturn(List.of(
                new AvisoTelegram(40L, 3L, 42L, AHORA.minusSeconds(3600), null)));

        mvc.perform(post("/api/transportistas/3/telegram").header("Authorization", operador))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/transportistas/3/telegram").header("Authorization", operador))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/transportistas/3/telegram").header("Authorization", dueno))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://t.me/agroruta_bot?start=abc"));
        mvc.perform(get("/api/transportistas/telegram").header("Authorization", operador))
                .andExpect(status().isOk()).andExpect(jsonPath("$.conectados[0]").value(3));
        mvc.perform(get("/api/envios/telegram").header("Authorization", operador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idEnvio").value(40))
                .andExpect(jsonPath("$[0].sinConfirmar").value(true));
        mvc.perform(delete("/api/transportistas/3/telegram").header("Authorization", dueno))
                .andExpect(status().isOk());
        verify(conductor).desconectar("sol_de_tacna", 3L);
    }
}
