package pe.agroruta.infrastructure.config;

import java.time.Clock;
import jakarta.servlet.DispatcherType;
import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.out.UsuarioRepositoryPort;
import pe.agroruta.infrastructure.adapter.in.web.FiltroJwt;
import pe.agroruta.infrastructure.adapter.in.web.LimiteIntentosFiltro;
import pe.agroruta.infrastructure.adapter.in.web.VerificadorUsuarioActivo;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;

@Configuration
public class ConfiguracionSeguridad {

    /** Política de seguridad del contenido (CSP) de todas las páginas. Debe ser igual a la de static/vercel.json. */
    static final String POLITICA = "default-src 'self'; "
            + "script-src 'self' https://cdnjs.cloudflare.com https://sdk.mercadopago.com "
            + "https://*.mlstatic.com; "
            + "style-src 'self' https://cdnjs.cloudflare.com https://*.mlstatic.com; "
            + "img-src 'self' data: https://tile.openstreetmap.org "
            + "https://*.tile.openstreetmap.org https://*.mlstatic.com https://*.mercadopago.com; "
            // El formulario de Mercado Pago baja sus textos de http2.mlstatic.com con fetch.
            + "connect-src 'self' ws: wss: https://*.mercadopago.com https://*.mercadolibre.com "
            + "https://*.mlstatic.com https://nominatim.openstreetmap.org; "
            + "font-src 'self' https://*.mlstatic.com; "
            + "frame-src https://*.mercadopago.com https://*.mercadolibre.com; "
            + "frame-ancestors 'none'; base-uri 'self'; form-action 'self'";

    /**
     * La página de pago, además, deja usar estilos en línea: el formulario de Mercado Pago (Bricks) pone sus propios
     * estilos así y, sin esto, se ve sin diseño. Solo esta página; los scripts siguen igual de cerrados.
     */
    static final String POLITICA_PAGO = POLITICA.replace("style-src 'self'", "style-src 'self' 'unsafe-inline'");

    @Bean
    ServicioJwt servicioJwt(@Value("${agroruta.jwt.secreto}") String secreto,
                            @Value("${agroruta.jwt.horas-validez}") long horasValidez,
                            Clock reloj) {
        return new ServicioJwt(secreto, Duration.ofHours(horasValidez), reloj);
    }

    @Bean
    // SonarQube (java:S4502): sin CSRF a propósito. El token viaja en la cabecera Authorization, no en una cookie,
    // así que otra página no puede hacer que el navegador lo envíe solo.
    @SuppressWarnings("java:S4502")
    SecurityFilterChain cadenaDeSeguridad(HttpSecurity http, ServicioJwt servicioJwt,
                                          ObjectProvider<UsuarioRepositoryPort> usuarios,
                                          ObjectProvider<pe.agroruta.domain.port.out.SesionUsuarioPort> sesiones,
                                          ObjectProvider<pe.agroruta.domain.port.out.GeneradorTokenPort> generador,
                                          Clock reloj,
                                          @Value("${agroruta.seguridad.intentos-auth-por-minuto:20}")
                                          int intentosPorMinuto)
            throws Exception {
        // Sin repositorio de usuarios (pruebas de controladores) solo se valida la firma del token.
        UsuarioRepositoryPort repositorio = usuarios.getIfAvailable();
        // RFF-01 (sesión única): con la tabla de sesiones, cada petición revisa que la sesión del token siga abierta.
        VerificadorUsuarioActivo verificador = repositorio == null ? null
                : new VerificadorUsuarioActivo(repositorio, sesiones.getIfAvailable(), generador.getIfAvailable(),
                        reloj);
        http
                .csrf(AbstractHttpConfigurer::disable)
                .headers(cabeceras -> cabeceras.addHeaderWriter((pedido, respuesta) -> respuesta.setHeader(
                        "Content-Security-Policy", "/pago.html".equals(pedido.getRequestURI()) ? POLITICA_PAGO : POLITICA)))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/auth/login", "/api/auth/recuperar", "/api/auth/restablecer",
                                "/api/auth/verificar", "/api/auth/reenviar-codigo", "/api/auth/huella",
                                "/api/auth/huella/opciones", "/api/auth/captcha", "/api/auth/captcha/verificar",
                                "/actuator/health").permitAll()
                        // Las páginas son públicas (los datos se piden a la API con el token), igual que sus recursos
                        // y el WebSocket (se autentica por token). Una página que no existe responde con la 404 propia.
                        .requestMatchers(HttpMethod.GET, "/", "/*.html").permitAll()
                        .requestMatchers("/js/**", "/css/**", "/img/**", "/fonts/**", "/favicon.ico", "/ws/**")
                        .permitAll()
                        // El enlace con token del comprador: el propio caso de uso valida el token.
                        .requestMatchers("/api/publico/**").permitAll()
                        // Notificaciones de la pasarela: no se confía en ellas, se verifican contra la pasarela.
                        .requestMatchers("/api/webhooks/**").permitAll()
                        .requestMatchers("/api/plataforma/**").hasRole(Rol.ADMINISTRADOR_PLATAFORMA.name())
                        .requestMatchers("/api/lotes/**").hasAnyRole(Rol.DUENO.name(), Rol.OPERADOR.name())
                        // El asistente: el servicio quita los datos de dinero cuando pregunta el Operador.
                        // «Hoy conviene vender» lleva precios y ganancias: solo el Dueño.
                        .requestMatchers("/api/asistente/hoy-conviene").hasRole(Rol.DUENO.name())
                        .requestMatchers("/api/asistente", "/api/asistente/**")
                        .hasAnyRole(Rol.DUENO.name(), Rol.OPERADOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/destinos/**")
                        .hasAnyRole(Rol.DUENO.name(), Rol.OPERADOR.name())
                        .requestMatchers("/api/destinos/**").hasRole(Rol.DUENO.name())
                        .requestMatchers("/api/reportes/**", "/api/equipo/**", "/api/notificaciones/**").hasRole(Rol.DUENO.name())
                        .requestMatchers("/api/compradores/**", "/api/pedidos/**", "/api/envios/**", "/api/vias/**",
                                "/api/liquidaciones/**", "/api/pagos/**", "/api/comprobantes/**", "/api/panel/**")
                        .hasAnyRole(Rol.DUENO.name(), Rol.OPERADOR.name())
                        .requestMatchers(HttpMethod.GET, "/api/transportistas/**", "/api/vehiculos/**")
                        .hasAnyRole(Rol.DUENO.name(), Rol.OPERADOR.name())
                        .requestMatchers("/api/transportistas/**", "/api/vehiculos/**").hasRole(Rol.DUENO.name())
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterBefore(new LimiteIntentosFiltro(intentosPorMinuto, reloj),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new FiltroJwt(servicioJwt, verificador), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
