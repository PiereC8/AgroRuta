package pe.agroruta.infrastructure.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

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
import org.springframework.test.web.servlet.ResultActions;

import pe.agroruta.domain.model.BorradorLote;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.RecomendacionVenta;
import pe.agroruta.domain.model.ResumenAlertas;
import pe.agroruta.domain.model.RespuestaAsistente;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.in.InterpretarLoteUseCase;
import pe.agroruta.domain.port.in.PreguntarAsistenteUseCase;
import pe.agroruta.domain.port.in.RecomendarVentaUseCase;
import pe.agroruta.domain.port.in.ResumirAlertasUseCase;
import pe.agroruta.domain.port.in.TranscribirVozUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;

@WebMvcTest(controllers = AsistenteController.class)
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, AsistenteWebTest.Reloj.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8"})
class AsistenteWebTest {

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.parse("2026-12-07T15:00:00Z"), ZoneId.of("America/Lima"));
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    PreguntarAsistenteUseCase asistente;
    @MockitoBean
    InterpretarLoteUseCase interpretarLote;
    @MockitoBean
    RecomendarVentaUseCase recomendarVenta;
    @MockitoBean
    ResumirAlertasUseCase resumirAlertas;
    @MockitoBean
    TranscribirVozUseCase transcribirVoz;

    private static final Instant GENERADO = Instant.parse("2026-12-07T15:00:00Z");

    private ResultActions preguntar(String token, String cuerpo)
            throws Exception {
        var pedido = post("/api/asistente").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        return mvc.perform(token == null ? pedido : pedido.header("Authorization", "Bearer " + token));
    }

    @Test
    void sin_sesion_responde_401() throws Exception {
        preguntar(null, "{\"pregunta\":\"hola\"}").andExpect(status().isUnauthorized());
        verify(asistente, never()).preguntar(anyString(), any(), anyString());
    }

    @Test
    void el_dueno_y_el_operador_preguntan_y_el_rol_sale_del_token() throws Exception {
        when(asistente.preguntar(anyString(), any(), anyString()))
                .thenReturn(new RespuestaAsistente("Hubo 3 entregas [Este mes].", "datos", false, 19, false));

        preguntar(jwt.emitir("empresa_demo", "operador.uno", Rol.OPERADOR),
                "{\"pregunta\":\"¿Cuántas entregas?\",\"rol\":\"DUENO\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuesta").value("Hubo 3 entregas [Este mes]."))
                .andExpect(jsonPath("$.fueraDeAlcance").value(false));
        verify(asistente).preguntar("empresa_demo/operador.uno", Rol.OPERADOR, "¿Cuántas entregas?");

        preguntar(jwt.emitir("empresa_demo", "dueno.empresa", Rol.DUENO), "{\"pregunta\":\"¿Cuánto me deben?\"}")
                .andExpect(status().isOk());
        verify(asistente).preguntar(eq("empresa_demo/dueno.empresa"), eq(Rol.DUENO), eq("¿Cuánto me deben?"));
    }

    private ResultActions pedir(String ruta, String token) throws Exception {
        return mvc.perform(get(ruta).header("Authorization", "Bearer " + token));
    }

    @Test
    void el_registro_por_voz_devuelve_el_borrador_con_los_kilos_sin_notacion_cientifica() throws Exception {
        when(interpretarLote.interpretar(anyString(), anyString())).thenReturn(new BorradorLote("Papa",
                new BigDecimal("1500.000"), LocalDate.of(2026, 12, 6), null, true));

        var pedido = post("/api/asistente/lote").contentType(MediaType.APPLICATION_JSON)
                .content("{\"texto\":\"1.5 toneladas de papa ayer\"}")
                .header("Authorization", "Bearer " + jwt.emitir("empresa_demo", "operador.uno", Rol.OPERADOR));
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productoLote").value("Papa"))
                .andExpect(jsonPath("$.cantidadKg").value(1500.000))
                .andExpect(jsonPath("$.fechaCosecha").value("2026-12-06"))
                .andExpect(jsonPath("$.completo").value(false))
                .andExpect(jsonPath("$.conIa").value(true));
        verify(interpretarLote).interpretar("empresa_demo/operador.uno", "1.5 toneladas de papa ayer");
    }

    @Test
    void el_dictado_por_voz_devuelve_el_texto_y_rechaza_una_grabacion_rota() throws Exception {
        when(transcribirVoz.transcribir(anyString(), any(), anyString())).thenReturn("300 kilos de papa");
        String token = jwt.emitir("empresa_demo", "operador.uno", Rol.OPERADOR);

        mvc.perform(post("/api/asistente/voz").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"audio\":\"AQID\",\"tipo\":\"audio/webm\"}").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.texto").value("300 kilos de papa"));
        verify(transcribirVoz).transcribir(eq("empresa_demo/operador.uno"), eq(new byte[] {1, 2, 3}), eq("audio/webm"));

        mvc.perform(post("/api/asistente/voz").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"audio\":\"%%%\",\"tipo\":\"audio/webm\"}").header("Authorization", "Bearer " + token))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.error").value("La grabación no llegó bien. Inténtalo otra vez"));
        mvc.perform(post("/api/asistente/voz").contentType(MediaType.APPLICATION_JSON).content("{\"audio\":\"AQID\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void hoy_conviene_vender_es_solo_para_el_dueno() throws Exception {
        when(recomendarVenta.recomendar("empresa_demo")).thenReturn(new RecomendacionVenta(List.of(
                new RecomendacionVenta.Sugerencia(2L, "Papa", new BigDecimal("500"), 12, true, "Mercado Arequipa",
                        Dinero.de("3.00"), Dinero.de("0.50"), Dinero.de("100.00"), null, null)),
                "Vende la papa.", false, GENERADO));

        pedir("/api/asistente/hoy-conviene", jwt.emitir("empresa_demo", "operador.uno", Rol.OPERADOR))
                .andExpect(status().isForbidden());
        verify(recomendarVenta, never()).recomendar(anyString());

        pedir("/api/asistente/hoy-conviene", jwt.emitir("empresa_demo", "dueno.empresa", Rol.DUENO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sugerencias[0].idLote").value(2))
                .andExpect(jsonPath("$.sugerencias[0].urgente").value(true))
                .andExpect(jsonPath("$.sugerencias[0].gananciaNeta").value(100.00))
                .andExpect(jsonPath("$.explicacion").value("Vende la papa."));
    }

    @Test
    void las_alertas_usan_el_rol_del_token() throws Exception {
        when(resumirAlertas.resumir("empresa_demo", Rol.OPERADOR)).thenReturn(new ResumenAlertas(List.of(
                new ResumenAlertas.Alerta(ResumenAlertas.Prioridad.ALTA, "SOAT", "1 SOAT vencido.", "/transporte.html")),
                "Revisa el SOAT.", false, GENERADO));

        pedir("/api/asistente/alertas", jwt.emitir("empresa_demo", "operador.uno", Rol.OPERADOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertas[0].prioridad").value("ALTA"))
                .andExpect(jsonPath("$.alertas[0].enlace").value("/transporte.html"))
                .andExpect(jsonPath("$.resumen").value("Revisa el SOAT."));
        verify(resumirAlertas).resumir("empresa_demo", Rol.OPERADOR);

        mvc.perform(get("/api/asistente/alertas")).andExpect(status().isUnauthorized());
    }
}
