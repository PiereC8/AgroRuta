package pe.agroruta.infrastructure.adapter.out.transporte;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.out.PadronTransportePort.Datos;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/** Las respuestas son copia de lo que devuelve agroruta-integraciones en modo simulado. */
class TransporteIntegracionesAdapterTest {

    private HttpServer servidor;
    private final Map<String, String> porRuta = new ConcurrentHashMap<>();
    private volatile int estado = 200;
    private volatile String clave;
    private TransporteIntegracionesAdapter adaptador;

    @BeforeEach
    void arrancar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            clave = x.getRequestHeaders().getFirst("X-Clave-Servicio");
            byte[] bytes = porRuta.getOrDefault(x.getRequestURI().getPath(), "{}").getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(estado, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        servidor.start();
        adaptador = new TransporteIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                "http://127.0.0.1:" + servidor.getAddress().getPort() + "/", "secreta");
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    @Test
    void lee_el_soat() {
        porRuta.put("/api/transporte/soat", """
                {"encontrado":true,"simulado":true,"soat":{"placa":"ABC120","aseguradora":"RIMAC","inicio":"2025-11-23",
                 "fin":"2026-11-23","estado":"VENCIDO","poliza":"P-1"}}""");

        assertThat(adaptador.soat("ABC-120"))
                .contains(new Datos("RIMAC · póliza P-1", LocalDate.of(2026, 11, 23), "VENCIDO", true));
        assertThat(clave).isEqualTo("secreta");

        porRuta.put("/api/transporte/soat", "{\"encontrado\":false,\"simulado\":false,\"soat\":null}");
        assertThat(adaptador.soat("ABC-129")).isEmpty();
        assertThat(adaptador.simulado()).isFalse();
    }

    @Test
    void de_varias_licencias_toma_la_que_vence_mas_tarde() {
        porRuta.put("/api/transporte/licencia", """
                {"encontrado":true,"simulado":false,"nombre":"ANA","licencias":[
                 {"numero":"Q1","categoria":"B IIa","vencimiento":"2025-01-01","estado":"VENCIDO","restricciones":null},
                 {"numero":"Q2","categoria":"A IIIc","vencimiento":"2028-12-03","estado":"VIGENTE",
                  "restricciones":"SIN RESTRICCIONES"}]}""");

        assertThat(adaptador.licencia("12345678")).contains(new Datos(
                "Licencia Q2 · categoría A IIIc · sin restricciones", LocalDate.of(2028, 12, 3), "VIGENTE", false));
    }

    @Test
    void un_error_o_una_respuesta_rara_es_servicio_no_disponible() {
        estado = 503;
        assertThatThrownBy(() -> adaptador.soat("ABC123")).isInstanceOf(ServicioExternoNoDisponibleException.class);
        estado = 200;
        porRuta.put("/api/transporte/licencia", "{\"mensaje\":\"otra cosa\"}");
        assertThatThrownBy(() -> adaptador.licencia("12345678"))
                .isInstanceOf(ServicioExternoNoDisponibleException.class);
    }
}
