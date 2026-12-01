package pe.agroruta.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.Plan;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

class ReenvioConsultasFiltroTest {

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile Headers cabeceras;
    private volatile String direccion;
    private final AtomicBoolean contestoElNucleo = new AtomicBoolean();
    private ReenvioConsultasFiltro filtro;

    @BeforeEach
    void preparar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            cabeceras = x.getRequestHeaders();
            direccion = x.getRequestURI().toString();
            byte[] cuerpo = {1, 2, (byte) 0xFF};
            x.getResponseHeaders().set("Content-Type", "application/pdf");
            x.getResponseHeaders().set("Content-Disposition", "attachment; filename=r.pdf");
            x.sendResponseHeaders(estado, cuerpo.length);
            x.getResponseBody().write(cuerpo);
            x.close();
        });
        servidor.start();
        NegocioRepositoryPort negocios = mock(NegocioRepositoryPort.class);
        when(negocios.buscarActivoPorIdentificador(any()))
                .thenReturn(Optional.of(new Negocio(1L, "chacra_demo", "Chacra Ñandú", Plan.CHACRA, true)));
        filtro = new ReenvioConsultasFiltro(HttpClient.newHttpClient(), "http://"
                + servidor.getAddress().getHostString() + ":" + servidor.getAddress().getPort() + "/", "secreta",
                negocios);
        entrar(new DatosToken("dueño.demo", "chacra_demo", Rol.DUENO, "s"));
    }

    @AfterEach
    void limpiar() {
        servidor.stop(0);
        SecurityContextHolder.clearContext();
    }

    private static void entrar(DatosToken usuario) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(usuario, null, List.of()));
    }

    private MockHttpServletResponse pedir(String metodo, String ruta, String consulta) throws Exception {
        contestoElNucleo.set(false);
        MockHttpServletRequest pedido = new MockHttpServletRequest(metodo, ruta);
        pedido.setQueryString(consulta);
        // Lo que mande el navegador en estas cabeceras no cuenta.
        pedido.addHeader("X-Negocio", "otro_negocio");
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(pedido, respuesta, (p, r) -> contestoElNucleo.set(true));
        return respuesta;
    }

    @Test
    void reenvia_con_la_clave_y_el_usuario_de_la_sesion_y_devuelve_los_bytes_tal_cual() throws Exception {
        MockHttpServletResponse respuesta = pedir("GET", "/api/reportes/exportar", "formato=pdf&producto=Palta%20Hass");

        assertThat(contestoElNucleo).isFalse();
        assertThat(direccion).isEqualTo("/api/reportes/exportar?formato=pdf&producto=Palta%20Hass");
        assertThat(cabeceras.get("X-Clave-Servicio")).containsExactly("secreta");
        assertThat(cabeceras.get("X-Negocio")).containsExactly("chacra_demo");
        assertThat(cabeceras.get("X-Usuario")).containsExactly("due%C3%B1o.demo");
        assertThat(cabeceras.get("X-Negocio-Nombre")).containsExactly("Chacra+%C3%91and%C3%BA");
        assertThat(cabeceras.get("X-Rol")).containsExactly("DUENO");
        assertThat(respuesta.getContentAsByteArray()).containsExactly(1, 2, 0xFF);
        assertThat(respuesta.getContentType()).isEqualTo("application/pdf");
        assertThat(respuesta.getHeader("Content-Disposition")).contains("r.pdf");
    }

    @Test
    void un_400_se_devuelve_y_los_demas_errores_los_resuelve_el_nucleo() throws Exception {
        estado = 400;
        assertThat(pedir("GET", "/api/panel/resumen", null).getStatus()).isEqualTo(400);
        assertThat(contestoElNucleo).isFalse();
        for (int error : new int[] {401, 403, 404, 500, 503}) {
            estado = error;
            pedir("GET", "/api/panel/resumen", null);
            assertThat(contestoElNucleo).as("estado " + error).isTrue();
        }
        servidor.stop(0);
        pedir("GET", "/api/panel/resumen", null);
        assertThat(contestoElNucleo).as("caído").isTrue();
    }

    @Test
    void no_reenvia_otras_rutas_ni_sin_sesion_de_un_negocio() throws Exception {
        pedir("GET", "/api/envios/1", null);
        assertThat(contestoElNucleo).isTrue();
        pedir("POST", "/api/reportes/resumen", null);
        assertThat(contestoElNucleo).isTrue();
        entrar(new DatosToken("admin", null, Rol.ADMINISTRADOR_PLATAFORMA));
        pedir("GET", "/api/panel/resumen", null);
        assertThat(contestoElNucleo).isTrue();
        SecurityContextHolder.clearContext();
        pedir("GET", "/api/panel/resumen", null);
        assertThat(contestoElNucleo).isTrue();
        assertThat(direccion).isNull();
    }
}
