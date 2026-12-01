package pe.agroruta.infrastructure.adapter.in.web;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

/**
 * Reenvía el panel y los reportes al servicio agroruta-consultas. Corre después de la seguridad: aquí ya se sabe quién
 * pregunta y si tiene permiso. Si el servicio no responde bien, sigue el camino normal y contesta el núcleo.
 */
public class ReenvioConsultasFiltro extends OncePerRequestFilter {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ReenvioConsultasFiltro.class);
    private static final Duration TIEMPO_LIMITE = Duration.ofSeconds(15);

    private final HttpClient http;
    private final String urlBase;
    private final String clave;
    private final NegocioRepositoryPort negocios;

    public ReenvioConsultasFiltro(HttpClient http, String urlBase, String clave, NegocioRepositoryPort negocios) {
        this.http = http;
        this.urlBase = urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase;
        this.clave = clave;
        this.negocios = negocios;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest pedido) {
        String ruta = pedido.getRequestURI();
        return !"GET".equals(pedido.getMethod())
                || !(ruta.startsWith("/api/panel/") || ruta.startsWith("/api/reportes/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        HttpResponse<byte[]> recibida = consultar(pedido);
        // 400 es un filtro mal puesto por el usuario: el mensaje es el mismo. Lo demás lo resuelve el núcleo.
        if (recibida == null || (recibida.statusCode() != 200 && recibida.statusCode() != 400)) {
            cadena.doFilter(pedido, respuesta);
            return;
        }
        respuesta.setStatus(recibida.statusCode());
        for (String cabecera : List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.CONTENT_DISPOSITION,
                HttpHeaders.CACHE_CONTROL)) {
            recibida.headers().firstValue(cabecera).ifPresent(valor -> respuesta.setHeader(cabecera, valor));
        }
        respuesta.getOutputStream().write(recibida.body());
    }

    /** La respuesta del servicio, o null si no se pudo preguntar. */
    private HttpResponse<byte[]> consultar(HttpServletRequest pedido) {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || !(autenticacion.getPrincipal() instanceof DatosToken usuario)
                || usuario.identificadorNegocio() == null) {
            return null;
        }
        try {
            String consulta = pedido.getQueryString() == null ? "" : "?" + pedido.getQueryString();
            HttpRequest.Builder envio = HttpRequest.newBuilder(URI.create(urlBase + pedido.getRequestURI() + consulta))
                    .timeout(TIEMPO_LIMITE)
                    .header("X-Clave-Servicio", clave)
                    .header("X-Negocio", usuario.identificadorNegocio())
                    .header("X-Usuario", codificar(usuario.nombreUsuario()))
                    .header("X-Rol", usuario.rolUsuario().name())
                    .GET();
            if (pedido.getRequestURI().endsWith("/exportar")) {
                envio.header("X-Negocio-Nombre", codificar(
                        negocios.buscarActivoPorIdentificador(usuario.identificadorNegocio())
                                .map(Negocio::nombreNegocio).orElse(usuario.identificadorNegocio())));
            }
            HttpResponse<byte[]> recibida = http.send(envio.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (recibida.statusCode() != 200 && recibida.statusCode() != 400) {
                REGISTRO.warn("Consultas respondió {} en {}: contesta el núcleo", recibida.statusCode(),
                        pedido.getRequestURI());
            }
            return recibida;
        } catch (IOException | IllegalArgumentException e) {
            REGISTRO.warn("Consultas no respondió en {}: contesta el núcleo", pedido.getRequestURI());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8);
    }
}
