package pe.agroruta.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pe.agroruta.domain.model.Archivo;
import pe.agroruta.domain.model.BoletaSunat;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.port.in.AutenticarEnlaceUseCase;
import pe.agroruta.domain.port.in.BoletaSunatUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;
import pe.agroruta.infrastructure.config.TenantContext;

@WebMvcTest(controllers = BoletaSunatController.class)
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, BoletaSunatWebTest.Configuracion.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8"})
class BoletaSunatWebTest {

    @TestConfiguration
    static class Configuracion {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.parse("2026-12-06T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    private static final Instant AHORA = Instant.parse("2026-12-06T15:00:00Z");
    private static final byte[] PDF = {'%', 'P', 'D', 'F', '-', '1'};
    private static final BoletaSunat BOLETA = new BoletaSunat(1L, 5L, "EB01", 15, LocalDate.of(2026, 12, 6),
            "operador.demo", AHORA);
    private static final SesionEnlace COMPRADOR = new SesionEnlace("empresa_demo", 7L, TipoEnlace.COMPRADOR);
    private static final String TOKEN = PublicoController.ENCABEZADO_TOKEN;

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    BoletaSunatUseCase boletas;
    @MockitoBean
    AutenticarEnlaceUseCase enlaces;

    private String bearer(Rol rol) {
        return "Bearer " + jwt.emitir("empresa_demo", "operador.demo", rol);
    }

    @Test
    void registra_la_boleta_con_el_pdf_en_base64_y_el_usuario_del_token() throws Exception {
        when(boletas.registrar(eq(5L), eq("EB01"), eq(15), eq(LocalDate.of(2026, 12, 6)), any(), eq("operador.demo")))
                .thenReturn(BOLETA);
        String cuerpo = "{\"serie\":\"EB01\",\"numero\":15,\"fechaEmision\":\"2026-12-06\",\"pdfBase64\":\""
                + Base64.getEncoder().encodeToString(PDF) + "\"}";

        mvc.perform(post("/api/pagos/5/boleta-sunat").header("Authorization", bearer(Rol.OPERADOR))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value("EB01-15"))
                .andExpect(jsonPath("$.idPago").value(5));

        ArgumentCaptor<byte[]> pdf = ArgumentCaptor.forClass(byte[].class);
        verify(boletas).registrar(eq(5L), eq("EB01"), eq(15), any(), pdf.capture(), eq("operador.demo"));
        assertThat(pdf.getValue()).isEqualTo(PDF);
    }

    @Test
    void un_archivo_mal_codificado_se_rechaza_sin_llegar_al_servicio() throws Exception {
        mvc.perform(post("/api/pagos/5/boleta-sunat").header("Authorization", bearer(Rol.DUENO))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serie\":\"EB01\",\"numero\":15,\"fechaEmision\":\"2026-12-06\",\"pdfBase64\":\"@@@\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El archivo no llegó completo. Vuelve a adjuntarlo."));

        verify(boletas, never()).registrar(any(), anyString(), any(), any(), any(), anyString());
    }

    @Test
    void sin_sesion_no_se_puede_registrar() throws Exception {
        mvc.perform(post("/api/pagos/5/boleta-sunat").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void lista_consulta_y_descarga_las_boletas() throws Exception {
        when(boletas.listar()).thenReturn(List.of(BOLETA));
        when(boletas.dePago(5L)).thenReturn(Optional.of(BOLETA));
        when(boletas.dePago(6L)).thenReturn(Optional.empty());
        when(boletas.pdfDePago(5L)).thenReturn(new Archivo("boleta-sunat-EB01-15.pdf", "application/pdf", PDF));

        mvc.perform(get("/api/pagos/boletas-sunat").header("Authorization", bearer(Rol.DUENO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numero").value("EB01-15"));
        mvc.perform(get("/api/pagos/5/boleta-sunat").header("Authorization", bearer(Rol.DUENO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioRegistro").value("operador.demo"));
        mvc.perform(get("/api/pagos/6/boleta-sunat").header("Authorization", bearer(Rol.DUENO)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/pagos/5/boleta-sunat.pdf").header("Authorization", bearer(Rol.DUENO)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"boleta-sunat-EB01-15.pdf\""))
                .andExpect(content().bytes(PDF));
    }

    @Test
    void el_comprador_ve_su_boleta_en_el_negocio_de_su_enlace() throws Exception {
        when(enlaces.resolver("tok-comp")).thenReturn(Optional.of(COMPRADOR));
        when(boletas.delComprador(COMPRADOR)).thenAnswer(i -> {
            assertThat(TenantContext.actual()).contains("empresa_demo");
            return Optional.of(BOLETA);
        });
        when(boletas.pdfDelComprador(COMPRADOR))
                .thenReturn(new Archivo("boleta-sunat-EB01-15.pdf", "application/pdf", PDF));

        mvc.perform(get("/api/publico/pago/boleta-sunat").header(TOKEN, "tok-comp"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value("EB01-15"));
        mvc.perform(get("/api/publico/pago/boleta-sunat.pdf").header(TOKEN, "tok-comp"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
    }

    @Test
    void sin_boleta_o_con_un_enlace_que_no_es_del_comprador_responde_404() throws Exception {
        when(enlaces.resolver("tok-comp")).thenReturn(Optional.of(COMPRADOR));
        when(enlaces.resolver("tok-cond"))
                .thenReturn(Optional.of(new SesionEnlace("empresa_demo", 7L, TipoEnlace.CONDUCTOR)));
        when(boletas.delComprador(COMPRADOR)).thenReturn(Optional.empty());

        mvc.perform(get("/api/publico/pago/boleta-sunat").header(TOKEN, "tok-comp"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/publico/pago/boleta-sunat").header(TOKEN, "tok-cond"))
                .andExpect(status().isNotFound());
    }
}
