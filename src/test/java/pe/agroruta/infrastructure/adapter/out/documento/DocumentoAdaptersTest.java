package pe.agroruta.infrastructure.adapter.out.documento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.ResultadoDocumento.Estado;
import pe.agroruta.infrastructure.adapter.out.cache.DocumentoPortConMemoria;
import pe.agroruta.infrastructure.adapter.out.cache.MemoriaConExpiracion;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;
import pe.agroruta.infrastructure.config.TenantContext;

class DocumentoAdaptersTest {

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String respuesta = "";
    private volatile String recibido;
    private volatile String clave;
    private DocumentoIntegracionesAdapter adaptador;

    @BeforeEach
    void arrancar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/api/documentos/consultar", x -> {
            clave = x.getRequestHeaders().getFirst("X-Clave-Servicio");
            recibido = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(estado, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        servidor.start();
        adaptador = new DocumentoIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(2)),
                "http://" + servidor.getAddress().getHostString() + ":" + servidor.getAddress().getPort(), "secreta");
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    @Test
    void lee_lo_encontrado_y_lo_no_encontrado() {
        respuesta = "{\"encontrado\":true,\"simulado\":false,\"nombre\":\"EMPRESA SAC\",\"estado\":\"ACTIVO\","
                + "\"condicion\":\"HABIDO\",\"ciudad\":\"TACNA\"}";
        assertThat(adaptador.consultar("20131312955")).isEqualTo(
                new ResultadoDocumento(Estado.ENCONTRADO, "EMPRESA SAC", "ACTIVO", "HABIDO", "TACNA", false));
        assertThat(recibido).isEqualTo("{\"numero\":\"20131312955\"}");
        assertThat(clave).isEqualTo("secreta");

        respuesta = "{\"encontrado\":false,\"simulado\":false}";
        assertThat(adaptador.consultar("12345678").estado()).isEqualTo(Estado.NO_ENCONTRADO);
    }

    @Test
    void lee_el_representante_y_los_locales_del_ruc() {
        respuesta = "{\"encontrado\":true,\"simulado\":false,\"nombre\":\"EMPRESA SAC\",\"estado\":\"ACTIVO\","
                + "\"condicion\":\"HABIDO\",\"ciudad\":\"TACNA\",\"representante\":{\"nombre\":\"ANA QUISPE\","
                + "\"cargo\":\"GERENTE\"},\"locales\":[{\"tipo\":\"DEPOSITO\",\"direccion\":\"CAR. SUR KM 5\","
                + "\"distrito\":\"LURIN\",\"provincia\":\"LIMA\",\"departamento\":\"LIMA\"},{\"tipo\":\"X\"}]}";

        ResultadoDocumento r = adaptador.consultar("20131312955");

        assertThat(r.representante()).isEqualTo(new ResultadoDocumento.Representante("ANA QUISPE", "GERENTE"));
        assertThat(r.locales()).as("un local sin dirección no sirve").containsExactly(
                new ResultadoDocumento.Local("DEPOSITO", "CAR. SUR KM 5", "LURIN", "LIMA", "LIMA"));
    }

    @Test
    void si_no_dice_que_es_real_se_toma_como_simulado() {
        respuesta = "{\"encontrado\":true,\"nombre\":\"X\"}";
        assertThat(adaptador.consultar("12345678").verifica()).isFalse();
    }

    @Test
    void cualquier_falla_es_no_disponible() {
        for (String rara : new String[] {"", "<html>", "{}", "{\"encontrado\":true}"}) {
            respuesta = rara;
            assertThat(adaptador.consultar("12345678").estado()).as(rara).isEqualTo(Estado.NO_DISPONIBLE);
        }
        estado = 503;
        assertThat(adaptador.consultar("12345678").estado()).isEqualTo(Estado.NO_DISPONIBLE);
        servidor.stop(0);
        assertThat(adaptador.consultar("12345678").estado()).isEqualTo(Estado.NO_DISPONIBLE);
    }

    @Test
    void la_memoria_evita_repetir_consultas_y_hay_un_tope_diario_por_negocio() {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-01T15:00:00Z"), ZoneId.of("America/Lima"));
        AtomicInteger llamadas = new AtomicInteger();
        var puerto = new DocumentoPortConMemoria(d -> {
            llamadas.incrementAndGet();
            return new ResultadoDocumento(Estado.ENCONTRADO, "X", null, null, null, false);
        }, new MemoriaConExpiracion(Duration.ofMinutes(10), reloj), 2, reloj);

        TenantContext.ejecutarEn("a", () -> {
            puerto.consultar("11111111");
            puerto.consultar("11111111");
            assertThat(llamadas).hasValue(1);
            puerto.consultar("22222222");
            assertThat(puerto.consultar("33333333").estado()).isEqualTo(Estado.NO_DISPONIBLE);
            assertThat(puerto.consultar("11111111").estado()).isEqualTo(Estado.ENCONTRADO);
            return null;
        });
        TenantContext.ejecutarEn("b", () -> {
            assertThat(puerto.consultar("33333333").estado()).isEqualTo(Estado.ENCONTRADO);
            return null;
        });
        assertThat(llamadas).hasValue(3);
    }
}
