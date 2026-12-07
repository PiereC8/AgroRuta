package pe.agroruta.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.ViaBloqueada;
import pe.agroruta.domain.port.in.AutenticarEnlaceUseCase;
import pe.agroruta.domain.port.in.ReportarViaUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;
import pe.agroruta.infrastructure.config.TenantContext;

@WebMvcTest(controllers = ViasController.class)
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, ViasWebTest.Reloj.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8"})
class ViasWebTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");
    private static final ViaBloqueada VIA = new ViaBloqueada(5L, "otro_negocio", new Coordenada(-11.78, -76.21),
            TipoVia.HUAICO, "km 120", ViaBloqueada.Origen.CONDUCTOR, 9L, "Conductor del envío 9", AHORA,
            AHORA.plus(ViaBloqueada.VIGENCIA));

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    ReportarViaUseCase vias;
    @MockitoBean
    AutenticarEnlaceUseCase enlaces;

    @Test
    void el_negocio_ve_los_reportes_de_todos_sin_saber_de_quien_son() throws Exception {
        when(vias.vigentes("sol")).thenReturn(List.of(new ReportarViaUseCase.ViaVista(VIA, false)));

        mvc.perform(get("/api/vias").header("Authorization", "Bearer " + jwt.emitir("sol", "op", Rol.OPERADOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipoTexto").value("Huaico o derrumbe"))
                .andExpect(jsonPath("$[0].propia").value(false))
                .andExpect(jsonPath("$[0].reportadoPor").doesNotExist())
                .andExpect(jsonPath("$[0].identificadorNegocio").doesNotExist());
        mvc.perform(get("/api/vias")).andExpect(status().isUnauthorized());
    }

    @Test
    void el_negocio_reporta_y_quita_con_su_usuario() throws Exception {
        when(vias.reportarDesdeNegocio(eq("sol"), eq("op"), any(), eq(TipoVia.BLOQUEO), isNull())).thenReturn(VIA);
        String token = "Bearer " + jwt.emitir("sol", "op", Rol.OPERADOR);

        mvc.perform(post("/api/vias").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitud\":-11.78,\"longitud\":-76.21,\"tipo\":\"BLOQUEO\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.propia").value(true));
        mvc.perform(post("/api/vias").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitud\":-11.78,\"longitud\":-76.21,\"tipo\":\"NADA\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/vias/5").header("Authorization", token)).andExpect(status().isOk());
        verify(vias).retirar("sol", 5L);
    }

    @Test
    void el_conductor_reporta_con_su_enlace_dentro_de_su_negocio_y_el_del_comprador_no_sirve() throws Exception {
        AtomicReference<String> negocio = new AtomicReference<>();
        when(enlaces.resolver("tok-cond")).thenReturn(Optional.of(new SesionEnlace("sol", 9L, TipoEnlace.CONDUCTOR)));
        when(enlaces.resolver("tok-comp")).thenReturn(Optional.of(new SesionEnlace("sol", 9L, null)));
        when(vias.reportarDesdeConductor(eq("sol"), eq(9L), any(), eq(TipoVia.HUAICO), anyString())).thenAnswer(x -> {
            negocio.set(TenantContext.actual().orElse(null));
            return VIA;
        });

        mvc.perform(post("/api/publico/vias").header(PublicoController.ENCABEZADO_TOKEN, "tok-cond")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitud\":-11.78,\"longitud\":-76.21,\"tipo\":\"HUAICO\",\"descripcion\":\"x\"}"))
                .andExpect(status().isOk());
        assertThat(negocio.get()).isEqualTo("sol");

        mvc.perform(post("/api/publico/vias").header(PublicoController.ENCABEZADO_TOKEN, "tok-comp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitud\":-11.78,\"longitud\":-76.21,\"tipo\":\"HUAICO\"}"))
                .andExpect(status().isNotFound());
        verify(vias, never()).reportarDesdeNegocio(any(), any(), any(), any(), any());
    }
}
