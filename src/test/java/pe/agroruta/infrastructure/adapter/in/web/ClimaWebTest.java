package pe.agroruta.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pe.agroruta.domain.model.AvisoClima;
import pe.agroruta.domain.model.ClimaEnvio;
import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.EnvioEnMapa;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.MapaClima;
import pe.agroruta.domain.model.PanoramaClima;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.model.ZonaClima;
import pe.agroruta.domain.port.in.AutenticarEnlaceUseCase;
import pe.agroruta.domain.port.in.ConsultarClimaEnvioUseCase;
import pe.agroruta.domain.port.in.VerMapaClimaUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;
import pe.agroruta.infrastructure.config.TenantContext;

@WebMvcTest(controllers = ClimaController.class)
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, ClimaWebTest.Reloj.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8"})
class ClimaWebTest {

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.now(), ZoneOffset.UTC);
        }
    }

    private static final ClimaEnvio CLIMA = new ClimaEnvio(7L, ClimaEnvio.Alcance.RUTA,
            new ClimaRuta(ClimaRuta.Estado.CON_AVISOS, List.of(new AvisoClima(3, "Naranja", "Quebradas", "Lluvias",
                    null, 12.8, LocalDate.of(2026, 12, 1), false, null)), true));

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    ConsultarClimaEnvioUseCase clima;
    @MockitoBean
    AutenticarEnlaceUseCase enlaces;
    @MockitoBean
    VerMapaClimaUseCase mapa;

    @Test
    void el_mapa_de_clima_es_para_el_negocio_con_sesion() throws Exception {
        when(mapa.mapa()).thenReturn(new MapaClima(PanoramaClima.de(true, List.of(new ZonaClima(3, "Naranja",
                "Lluvias", null, null, LocalDate.of(2026, 12, 7), false, "SENAMHI", List.of(List.of(
                new Coordenada(-12, -76), new Coordenada(-12, -75), new Coordenada(-13, -75)))))),
                List.of(new EnvioEnMapa(7L, EstadoEnvio.PROGRAMADO, "Lima", new Coordenada(-12.06, -76.95), null,
                        List.of(), 0))));

        mvc.perform(get("/api/envios/mapa-clima")
                        .header("Authorization", "Bearer " + jwt.emitir("empresa_demo", "operador.demo", Rol.OPERADOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clima.estado").value("CON_AVISOS"))
                .andExpect(jsonPath("$.clima.zonas[0].anillos[0][1].longitud").value(-75.0))
                .andExpect(jsonPath("$.envios[0].nombreDestino").value("Lima"));
        mvc.perform(get("/api/envios/mapa-clima")).andExpect(status().isUnauthorized());
    }

    @Test
    void el_negocio_ve_el_clima_de_su_envio_con_sesion() throws Exception {
        when(clima.consultar(7L)).thenReturn(CLIMA);

        mvc.perform(get("/api/envios/7/clima")
                        .header("Authorization", "Bearer " + jwt.emitir("empresa_demo", "operador.demo", Rol.OPERADOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CON_AVISOS"))
                .andExpect(jsonPath("$.alcance").value("RUTA"))
                .andExpect(jsonPath("$.nivelMaximo").value(3))
                .andExpect(jsonPath("$.avisos[0].kmHastaZona").value(12.8));
        mvc.perform(get("/api/envios/7/clima")).andExpect(status().isUnauthorized());
    }

    @Test
    void el_conductor_ve_el_clima_con_su_enlace_y_en_su_negocio() throws Exception {
        AtomicReference<String> negocio = new AtomicReference<>();
        when(enlaces.resolver("tok-cond"))
                .thenReturn(Optional.of(new SesionEnlace("empresa_demo", 7L, TipoEnlace.CONDUCTOR)));
        when(clima.consultar(7L)).thenAnswer(x -> {
            negocio.set(TenantContext.actual().orElse(null));
            return CLIMA;
        });

        mvc.perform(get("/api/publico/clima").header(PublicoController.ENCABEZADO_TOKEN, "tok-cond"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.avisos[0].color").value("Naranja"));
        assertThat(negocio.get()).isEqualTo("empresa_demo");
    }

    @Test
    void un_enlace_de_comprador_o_desconocido_no_sirve() throws Exception {
        when(enlaces.resolver("tok-comp"))
                .thenReturn(Optional.of(new SesionEnlace("empresa_demo", 7L, TipoEnlace.COMPRADOR)));
        when(enlaces.resolver("nada")).thenReturn(Optional.empty());

        for (String token : List.of("tok-comp", "nada")) {
            mvc.perform(get("/api/publico/clima").header(PublicoController.ENCABEZADO_TOKEN, token))
                    .andExpect(status().isNotFound());
        }
    }
}
