package pe.agroruta.infrastructure.adapter.out.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.ResultadoTelegram;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/** Prueba el adaptador contra un Telegram falso local: qué manda a cada método y cómo lee las respuestas. */
class TelegramBotAdapterTest {

    private final List<String> rutas = Collections.synchronizedList(new ArrayList<>());
    private final AtomicReference<String> cuerpo = new AtomicReference<>();
    private final AtomicReference<String> respuesta = new AtomicReference<>("{\"ok\":true}");
    private final AtomicInteger estado = new AtomicInteger(200);
    private HttpServer servidor;
    private TelegramBotAdapter adaptador;

    @BeforeEach
    void arrancar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            String ruta = intercambio.getRequestURI().getPath();
            rutas.add(ruta);
            String recibido = new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes;
            int codigo;
            if (ruta.endsWith("/getMe")) {
                codigo = 200;
                bytes = "{\"ok\":true,\"result\":{\"username\":\"agroruta_bot\"}}".getBytes(StandardCharsets.UTF_8);
            } else {
                cuerpo.set(recibido);
                codigo = estado.get();
                bytes = respuesta.get().getBytes(StandardCharsets.UTF_8);
            }
            intercambio.sendResponseHeaders(codigo, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
        adaptador = new TelegramBotAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(2)),
                "http://127.0.0.1:" + servidor.getAddress().getPort(), "123:ABC");
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    @Test
    void el_enlace_usa_el_nombre_del_bot_y_lo_pregunta_una_sola_vez() {
        assertThat(adaptador.enlaceDeInicio("abc")).isEqualTo("https://t.me/agroruta_bot?start=abc");
        assertThat(adaptador.enlaceDeInicio("def")).isEqualTo("https://t.me/agroruta_bot?start=def");
        assertThat(rutas).containsExactly("/bot123:ABC/getMe");
    }

    @Test
    void manda_el_viaje_con_el_boton_del_enlace_y_el_de_recibido() throws IOException {
        assertThat(adaptador.enviarViaje(42L, "Nuevo viaje", "https://x.pe/conductor.html#t=1", "r:neg:7"))
                .isEqualTo(ResultadoTelegram.ENVIADO);

        assertThat(rutas).containsExactly("/bot123:ABC/sendMessage");
        JsonNode enviado = new ObjectMapper().readTree(cuerpo.get());
        assertThat(enviado.path("chat_id").asLong()).isEqualTo(42L);
        assertThat(enviado.path("text").asText()).isEqualTo("Nuevo viaje");
        JsonNode botones = enviado.path("reply_markup").path("inline_keyboard");
        assertThat(botones.get(0).get(0).path("url").asText()).isEqualTo("https://x.pe/conductor.html#t=1");
        assertThat(botones.get(1).get(0).path("callback_data").asText()).isEqualTo("r:neg:7");
    }

    @Test
    void bloqueado_o_chat_inexistente_es_chat_no_disponible_y_lo_demas_no_disponible() {
        estado.set(403);
        assertThat(adaptador.enviarViaje(1L, "t", "https://x.pe", "r:n:1")).isEqualTo(ResultadoTelegram.CHAT_NO_DISPONIBLE);
        estado.set(400);
        respuesta.set("{\"ok\":false,\"description\":\"Bad Request: chat not found\"}");
        assertThat(adaptador.enviarViaje(1L, "t", "https://x.pe", "r:n:1")).isEqualTo(ResultadoTelegram.CHAT_NO_DISPONIBLE);
        estado.set(500);
        assertThat(adaptador.enviarViaje(1L, "t", "https://x.pe", "r:n:1")).isEqualTo(ResultadoTelegram.NO_DISPONIBLE);
        servidor.stop(0);
        assertThat(adaptador.enviarViaje(1L, "t", "https://x.pe", "r:n:1")).isEqualTo(ResultadoTelegram.NO_DISPONIBLE);
    }

    @Test
    void registra_el_webhook_con_la_clave_y_solo_mensajes_y_botones() throws IOException {
        assertThat(adaptador.registrarWebhook("https://api.x.pe/api/webhooks/telegram", "clave_1")).isTrue();

        JsonNode enviado = new ObjectMapper().readTree(cuerpo.get());
        assertThat(rutas).containsExactly("/bot123:ABC/setWebhook");
        assertThat(enviado.path("secret_token").asText()).isEqualTo("clave_1");
        assertThat(enviado.path("allowed_updates").toString()).isEqualTo("[\"message\",\"callback_query\"]");
        estado.set(401);
        assertThat(adaptador.registrarWebhook("https://api.x.pe/api/webhooks/telegram", "clave_1")).isFalse();
    }
}
