package pe.agroruta.infrastructure.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.domain.port.out.NegocioRepositoryPort;
import pe.agroruta.infrastructure.adapter.in.web.ReenvioConsultasFiltro;

/** Conecta el núcleo con agroruta-consultas. Sin dirección configurada no se reenvía nada. */
@Configuration
public class ReenvioConsultasConfig {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ReenvioConsultasConfig.class);

    @Bean
    FilterRegistrationBean<ReenvioConsultasFiltro> reenvioConsultas(
            @Value("${agroruta.consultas.url-base:}") String urlBase,
            @Value("${agroruta.consultas.clave:}") String clave, NegocioRepositoryPort negocios) {
        if (!urlBase.isBlank() && clave.isBlank()) {
            throw new IllegalStateException("Con CONSULTAS_URL_BASE hay que definir también CONSULTAS_CLAVE");
        }
        REGISTRO.info("Consultas: {}", urlBase.isBlank() ? "EN EL NÚCLEO" : urlBase);
        HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2)).build();
        FilterRegistrationBean<ReenvioConsultasFiltro> registro = new FilterRegistrationBean<>(
                new ReenvioConsultasFiltro(http, urlBase.trim(), clave.trim(), negocios));
        registro.setEnabled(!urlBase.isBlank());
        // Después de la cadena de seguridad.
        registro.setOrder(SecurityProperties.DEFAULT_FILTER_ORDER + 10);
        registro.addUrlPatterns("/api/panel/*", "/api/reportes/*");
        return registro;
    }
}
