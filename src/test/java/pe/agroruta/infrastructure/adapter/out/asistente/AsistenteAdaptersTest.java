package pe.agroruta.infrastructure.adapter.out.asistente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

class AsistenteAdaptersTest {

    private final AtomicReference<String> cuerpo = new AtomicReference<>();
    private final AtomicReference<String> clave = new AtomicReference<>();
    private final AtomicReference<String> respuesta = new AtomicReference<>();
    private final AtomicInteger estado = new AtomicInteger(200);
    private HttpServer servidor;
    private AsistenteIntegracionesAdapter adaptador;

    @BeforeEach
    void arrancar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/api/ia/responder", intercambio -> {
            cuerpo.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            clave.set(intercambio.getRequestHeaders().getFirst("X-Clave-Servicio"));
            byte[] bytes = respuesta.get().getBytes(StandardCharsets.UTF_8);
            intercambio.sendResponseHeaders(estado.get(), bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.createContext("/api/ia/transcribir", intercambio -> {
            cuerpo.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            clave.set(intercambio.getRequestHeaders().getFirst("X-Clave-Servicio"));
            byte[] bytes = respuesta.get().getBytes(StandardCharsets.UTF_8);
            intercambio.sendResponseHeaders(estado.get(), bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
        adaptador = new AsistenteIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(2)),
                "http://127.0.0.1:" + servidor.getAddress().getPort() + "/", "clave-servicio");
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    @Test
    void manda_reglas_datos_y_pregunta_con_la_clave_y_lee_la_respuesta() throws IOException {
        respuesta.set("{\"respuesta\":\" Te deben S/ 10.00 [Por cobrar] \",\"simulado\":false}");

        RespuestaIa r = adaptador.responder("reglas", "datos", "¿Cuánto?");

        assertThat(r).isEqualTo(new RespuestaIa("Te deben S/ 10.00 [Por cobrar]", false));
        JsonNode enviado = new ObjectMapper().readTree(cuerpo.get());
        assertThat(enviado.path("instrucciones").asText()).isEqualTo("reglas");
        assertThat(enviado.path("datos").asText()).isEqualTo("datos");
        assertThat(enviado.path("pregunta").asText()).isEqualTo("¿Cuánto?");
        assertThat(clave.get()).isEqualTo("clave-servicio");
    }

    @Test
    void manda_la_grabacion_en_base64_con_la_clave_y_lee_el_texto() throws IOException {
        respuesta.set("{\"texto\":\"300 kilos de papa\",\"simulado\":false}");

        assertThat(adaptador.transcribir(new byte[] {1, 2, 3}, "audio/webm")).isEqualTo("300 kilos de papa");

        JsonNode enviado = new ObjectMapper().readTree(cuerpo.get());
        assertThat(enviado.path("audio").asText()).isEqualTo("AQID");
        assertThat(enviado.path("tipo").asText()).isEqualTo("audio/webm");
        assertThat(clave.get()).isEqualTo("clave-servicio");
    }

    @Test
    void el_dictado_con_error_es_no_disponible_y_apagado_avisa() {
        estado.set(503);
        respuesta.set("{}");
        assertThatThrownBy(() -> adaptador.transcribir(new byte[] {1}, null))
                .isInstanceOf(ServicioExternoNoDisponibleException.class);
        estado.set(200);
        respuesta.set("no es json");
        assertThatThrownBy(() -> adaptador.transcribir(new byte[] {1}, "audio/ogg"))
                .isInstanceOf(ServicioExternoNoDisponibleException.class);
        assertThatThrownBy(() -> new AsistenteApagado().transcribir(new byte[] {1}, "audio/ogg"))
                .isInstanceOf(DominioException.class).hasMessageContaining("no está activado");
    }

    @Test
    void si_no_dice_que_es_real_se_toma_como_prueba() {
        respuesta.set("{\"respuesta\":\"hola\"}");
        assertThat(adaptador.responder("r", "d", "p").simulado()).isTrue();
    }

    @Test
    void cualquier_falla_es_no_disponible_y_apagado_avisa() {
        estado.set(503);
        respuesta.set("{\"mensaje\":\"sin saldo\"}");
        assertThatThrownBy(() -> adaptador.responder("r", "d", "p"))
                .isInstanceOf(ServicioExternoNoDisponibleException.class);

        estado.set(200);
        respuesta.set("{\"respuesta\":\"  \"}");
        assertThatThrownBy(() -> adaptador.responder("r", "d", "p"))
                .isInstanceOf(ServicioExternoNoDisponibleException.class);

        respuesta.set("no es json");
        assertThatThrownBy(() -> adaptador.responder("r", "d", "p"))
                .isInstanceOf(ServicioExternoNoDisponibleException.class);

        assertThatThrownBy(() -> new AsistenteApagado().responder("r", "d", "p"))
                .isInstanceOf(DominioException.class).hasMessageContaining("no está activado");
    }
}
