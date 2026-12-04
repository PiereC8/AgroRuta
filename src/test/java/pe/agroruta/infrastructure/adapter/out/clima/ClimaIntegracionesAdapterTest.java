package pe.agroruta.infrastructure.adapter.out.clima;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.AvisoClima;
import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

class ClimaIntegracionesAdapterTest {

    private static final List<Coordenada> CAMINO = List.of(new Coordenada(-18.0, -70.2), new Coordenada(-17.6, -71.3));

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String respuesta = "";
    private volatile String recibido;
    private volatile String claveRecibida;

    @BeforeEach
    void arrancar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/api/clima/evaluar-ruta", x -> {
            recibido = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            claveRecibida = x.getRequestHeaders().getFirst("X-Clave-Servicio");
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(estado, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        servidor.start();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private ClimaRuta evaluar() {
        return new ClimaIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(2)),
                "http://" + servidor.getAddress().getHostString() + ":" + servidor.getAddress().getPort() + "/",
                "clave-de-prueba")
                .evaluar(CAMINO);
    }

    @Test
    void manda_solo_coordenadas_y_lee_los_avisos() {
        respuesta = """
                {"resultado":"CON_AVISOS","nivelMaximo":3,"datosCompletos":true,"cruces":[{"kmDesdeSalida":12.8,
                 "punto":{"latitud":-17.9,"longitud":-70.3},"aviso":{"id":"x","tipo":"QUEBRADAS","nivel":3,
                 "color":"Naranja","titulo":"Quebradas","descripcion":"Lluvias","emitido":"2026-11-30",
                 "desactualizado":false,"fuente":"SENAMHI vía FENIA"}}]}""";

        ClimaRuta clima = evaluar();

        assertThat(recibido).isEqualTo("{\"puntos\":[{\"latitud\":-18.0,\"longitud\":-70.2},"
                + "{\"latitud\":-17.6,\"longitud\":-71.3}]}");
        assertThat(claveRecibida).isEqualTo("clave-de-prueba");
        assertThat(clima.estado()).isEqualTo(ClimaRuta.Estado.CON_AVISOS);
        assertThat(clima.avisos()).containsExactly(new AvisoClima(3, "Naranja", "Quebradas", "Lluvias", null, 12.8,
                LocalDate.of(2026, 11, 30), false, "SENAMHI vía FENIA"));
    }

    @Test
    void sin_avisos_y_sin_datos_se_distinguen() {
        respuesta = "{\"resultado\":\"SIN_AVISOS\",\"datosCompletos\":true,\"cruces\":[]}";
        assertThat(evaluar().estado()).isEqualTo(ClimaRuta.Estado.SIN_AVISOS);

        respuesta = "{\"resultado\":\"SIN_DATOS\",\"datosCompletos\":false,\"cruces\":[]}";
        assertThat(evaluar().estado()).isEqualTo(ClimaRuta.Estado.SIN_DATOS);
    }

    @Test
    void cualquier_respuesta_rara_es_servicio_no_disponible() {
        for (String rara : List.of("", "<html>", "{}", "{\"resultado\":\"OTRO\"}",
                "{\"resultado\":\"CON_AVISOS\",\"cruces\":[]}")) {
            respuesta = rara;
            assertThatThrownBy(this::evaluar).as(rara).isInstanceOf(ServicioExternoNoDisponibleException.class);
        }
        estado = 503;
        assertThatThrownBy(this::evaluar).isInstanceOf(ServicioExternoNoDisponibleException.class);
        servidor.stop(0);
        assertThatThrownBy(this::evaluar).isInstanceOf(ServicioExternoNoDisponibleException.class);
    }
}
