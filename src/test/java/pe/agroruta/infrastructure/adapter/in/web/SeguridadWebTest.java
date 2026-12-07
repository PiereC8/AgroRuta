package pe.agroruta.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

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

import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.Cotizacion;
import pe.agroruta.domain.model.Envio;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.EstadoPedido;
import pe.agroruta.domain.model.Pedido;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.CredencialesInvalidasException;
import pe.agroruta.domain.model.DestinoVenta;
import pe.agroruta.domain.model.Dinero;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.EstadoLote;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.LoteNoEncontradoException;
import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.Plan;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.Liquidacion;
import pe.agroruta.domain.port.in.ConsultarLiquidacionesUseCase;
import pe.agroruta.domain.port.in.RegistrarEntregaUseCase;
import pe.agroruta.domain.port.in.AdministrarCompradoresUseCase;
import pe.agroruta.domain.port.in.AdministrarDestinosUseCase;
import pe.agroruta.domain.port.in.AdministrarTransporteUseCase;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.domain.port.in.DespacharEnvioUseCase;
import pe.agroruta.domain.port.in.GestionarPedidosUseCase;
import pe.agroruta.domain.port.in.AltaNegocioUseCase;
import pe.agroruta.domain.port.in.ConsultarLotesUseCase;
import pe.agroruta.domain.port.in.CotizarFleteUseCase;
import pe.agroruta.domain.port.in.IniciarSesionUseCase;
import pe.agroruta.domain.port.in.RegistrarLoteUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt;
import pe.agroruta.infrastructure.config.ConfiguracionSeguridad;
import pe.agroruta.infrastructure.config.TenantContext;

@WebMvcTest(controllers = {NegocioController.class, AuthController.class, DespiertoController.class, LoteController.class,
        DestinoController.class, CotizacionController.class, CompradorController.class, PedidoController.class,
        TransporteController.class, EnvioController.class, LiquidacionController.class, SesionController.class})
@Import({ConfiguracionSeguridad.class, ManejadorErrores.class, SeguridadWebTest.Reloj.class})
@TestPropertySource(properties = {
        "agroruta.jwt.secreto=secreto-de-prueba-con-mas-de-32-caracteres!!",
        "agroruta.jwt.horas-validez=8"})
class SeguridadWebTest {

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock reloj() {
            return Clock.fixed(Instant.now(), ZoneOffset.UTC);
        }
    }

    private static final String ALTA = """
            {"identificadorNegocio":"chacra_demo","nombreNegocio":"Chacra Demo","planSuscripcion":"CHACRA",
             "nombreUsuarioDueno":"dueno.demo","claveInicialDueno":"clave-segura-1"}""";

    @Autowired
    MockMvc mvc;
    @Autowired
    ServicioJwt jwt;
    @MockitoBean
    AltaNegocioUseCase altaNegocio;
    @MockitoBean
    pe.agroruta.domain.port.in.RegistrarDatosFiscalesUseCase registrarDatosFiscales;
    @MockitoBean
    IniciarSesionUseCase iniciarSesion;
    @MockitoBean
    RegistrarLoteUseCase registrarLote;
    @MockitoBean
    ConsultarLotesUseCase consultarLotes;
    @MockitoBean
    AdministrarDestinosUseCase administrarDestinos;
    @MockitoBean
    pe.agroruta.domain.port.in.ConsultarCondicionesDestinosUseCase consultarCondicionesDestinos;
    @MockitoBean
    CotizarFleteUseCase cotizarFlete;
    @MockitoBean
    AdministrarCompradoresUseCase administrarCompradores;
    @MockitoBean
    GestionarPedidosUseCase gestionarPedidos;
    @MockitoBean
    pe.agroruta.domain.port.in.ConsultarCobroPedidosUseCase consultarCobroPedidos;
    @MockitoBean
    pe.agroruta.domain.port.in.ConsultarSeguimientoUseCase consultarSeguimiento;
    @MockitoBean
    AdministrarTransporteUseCase administrarTransporte;
    @MockitoBean
    RevisarTransporteUseCase revisarTransporte;
    @MockitoBean
    DespacharEnvioUseCase despacharEnvio;
    @MockitoBean
    pe.agroruta.domain.port.in.AvisarDespachoUseCase avisarDespacho;
    @MockitoBean
    RegistrarEntregaUseCase registrarEntrega;
    @MockitoBean
    ConsultarLiquidacionesUseCase consultarLiquidaciones;
    @MockitoBean
    pe.agroruta.domain.port.in.RecuperarClaveUseCase recuperarClave;
    @MockitoBean
    pe.agroruta.domain.port.in.VerificarCodigoUseCase verificarCodigo;
    @MockitoBean
    pe.agroruta.domain.port.in.CerrarSesionUseCase cerrarSesion;
    @MockitoBean
    pe.agroruta.domain.port.in.CaptchaUseCase captcha;

    private static final String LOTE = """
            {"productoLote":"Palta Hass","cantidadKg":1250.5,"fechaCosecha":"2026-11-05","chacraOrigen":"Chacra Sur"}""";

    private String bearer(String negocio, String usuario, Rol rol) {
        return "Bearer " + jwt.emitir(negocio, usuario, rol);
    }

    @Test
    void sin_token_el_alta_de_negocios_responde_401() throws Exception {
        mvc.perform(post("/api/plataforma/negocios").contentType(MediaType.APPLICATION_JSON).content(ALTA))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void con_un_token_falso_responde_401() throws Exception {
        mvc.perform(post("/api/plataforma/negocios").header("Authorization", "Bearer falso")
                        .contentType(MediaType.APPLICATION_JSON).content(ALTA))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void un_dueno_no_puede_dar_de_alta_negocios() throws Exception {
        mvc.perform(post("/api/plataforma/negocios").header("Authorization", bearer("chacra_demo", "dueno.demo", Rol.DUENO))
                        .contentType(MediaType.APPLICATION_JSON).content(ALTA))
                .andExpect(status().isForbidden());
    }

    @Test
    void el_administrador_de_plataforma_si_puede() throws Exception {
        when(altaNegocio.darDeAlta(any())).thenReturn(
                new Negocio(7L, "chacra_demo", "Chacra Demo", Plan.CHACRA, true));

        mvc.perform(post("/api/plataforma/negocios")
                        .header("Authorization", bearer(null, "admin", Rol.ADMINISTRADOR_PLATAFORMA))
                        .contentType(MediaType.APPLICATION_JSON).content(ALTA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idNegocio").value(7))
                .andExpect(jsonPath("$.identificadorNegocio").value("chacra_demo"));
    }

    @Test
    void el_login_es_publico_y_devuelve_el_token() throws Exception {
        when(iniciarSesion.iniciar(any())).thenReturn(
                new IniciarSesionUseCase.Resultado("el-token", Rol.DUENO, "chacra_demo"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"nombreUsuario\":\"dueno.demo\",\"clave\":\"x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("el-token"))
                .andExpect(jsonPath("$.rolUsuario").value("DUENO"));
    }

    @Test
    void el_dueno_con_correo_recibe_un_desafio_sin_token_y_lo_verifica_sin_estar_autenticado() throws Exception {
        when(iniciarSesion.iniciar(any())).thenReturn(IniciarSesionUseCase.Resultado.esperaCodigo(Rol.DUENO,
                "chacra_demo", "el-desafio", "d***o@chacra.pe"));
        when(verificarCodigo.verificar("chacra_demo", "el-desafio", "123456")).thenReturn(
                new IniciarSesionUseCase.Resultado("el-token", Rol.DUENO, "chacra_demo"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"nombreUsuario\":\"dueno.demo\",\"clave\":\"x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.requiereCodigo").value(true))
                .andExpect(jsonPath("$.desafio").value("el-desafio"))
                .andExpect(jsonPath("$.correoOculto").value("d***o@chacra.pe"));

        mvc.perform(post("/api/auth/verificar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"desafio\":\"el-desafio\",\"codigo\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("el-token"))
                .andExpect(jsonPath("$.requiereCodigo").value(false));
    }

    // RFF-01 (sesión única)
    @Test
    void con_otra_sesion_abierta_el_login_responde_409_con_el_aviso() throws Exception {
        when(iniciarSesion.iniciar(any())).thenThrow(new pe.agroruta.domain.model.SesionAbiertaException());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"nombreUsuario\":\"dueno.demo\",\"clave\":\"x\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(pe.agroruta.domain.model.ReglasSesion.SESION_ABIERTA));
    }

    @Test
    void salir_y_el_latido_piden_token_y_salir_cierra_la_sesion_del_token() throws Exception {
        mvc.perform(post("/api/auth/salir")).andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/auth/sesion"))
                .andExpect(status().isUnauthorized());

        String token = "Bearer " + jwt.emitir("chacra_demo", "dueno.demo", Rol.DUENO, "la-sesion");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/auth/sesion")
                        .header("Authorization", token))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/salir").header("Authorization", token)).andExpect(status().isNoContent());
        org.mockito.Mockito.verify(cerrarSesion).cerrar("chacra_demo", "dueno.demo", "la-sesion");
    }

    @Test
    void un_login_fallido_responde_401_con_mensaje_generico() throws Exception {
        when(iniciarSesion.iniciar(any())).thenThrow(new CredencialesInvalidasException());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"nombreUsuario\":\"x\",\"clave\":\"y\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value(CredencialesInvalidasException.MENSAJE));
    }

    @Test
    void pedir_un_reto_del_captcha_es_publico_y_no_se_guarda_en_cache() throws Exception {
        when(captcha.nuevo()).thenReturn(
                new pe.agroruta.domain.port.in.CaptchaUseCase.Reto("reto-1", "iVBOR", "iVBOP", 37, 300, 150, 48));

        mvc.perform(post("/api/auth/captcha"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.idReto").value("reto-1"))
                .andExpect(jsonPath("$.fondo").value("iVBOR"))
                .andExpect(jsonPath("$.pieza").value("iVBOP"))
                .andExpect(jsonPath("$.alturaPieza").value(37))
                .andExpect(jsonPath("$.ancho").value(300))
                .andExpect(jsonPath("$.alto").value(150))
                .andExpect(jsonPath("$.ladoPieza").value(48))
                .andExpect(jsonPath("$.posicionHueco").doesNotExist());
    }

    @Test
    void verificar_la_pieza_es_publico_y_entrega_el_pase_sin_cache() throws Exception {
        when(captcha.verificar("reto-1", 140)).thenReturn(
                new pe.agroruta.domain.port.in.CaptchaUseCase.Pase("pase-1", 180));

        mvc.perform(post("/api/auth/captcha/verificar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idReto\":\"reto-1\",\"posicion\":140}"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.pase").value("pase-1"))
                .andExpect(jsonPath("$.segundos").value(180));
    }

    @Test
    void si_la_pieza_no_encaja_la_verificacion_responde_400() throws Exception {
        when(captcha.verificar("reto-1", 10)).thenThrow(
                new DominioException(pe.agroruta.domain.model.ReglasCaptcha.INCORRECTO));

        mvc.perform(post("/api/auth/captcha/verificar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idReto\":\"reto-1\",\"posicion\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(pe.agroruta.domain.model.ReglasCaptcha.INCORRECTO));
    }

    @Test
    void sin_resolver_el_captcha_el_login_responde_400_y_ni_se_revisa_la_clave() throws Exception {
        doThrow(new DominioException(pe.agroruta.domain.model.ReglasCaptcha.SIN_VERIFICAR))
                .when(captcha).comprobar("pase-1");

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"nombreUsuario\":\"x\",\"clave\":\"y\","
                                + "\"pase\":\"pase-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(pe.agroruta.domain.model.ReglasCaptcha.SIN_VERIFICAR));
        org.mockito.Mockito.verifyNoInteractions(iniciarSesion);
    }

    @Test
    void el_administrador_de_plataforma_entra_sin_captcha() throws Exception {
        when(iniciarSesion.iniciar(any())).thenReturn(
                new IniciarSesionUseCase.Resultado("el-token", Rol.ADMINISTRADOR_PLATAFORMA, null));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"admin\",\"clave\":\"y\"}"))
                .andExpect(status().isOk());
        org.mockito.Mockito.verifyNoInteractions(captcha);
    }

    @Test
    void sin_resolver_el_captcha_no_se_manda_el_enlace() throws Exception {
        doThrow(new DominioException(pe.agroruta.domain.model.ReglasCaptcha.SIN_VERIFICAR))
                .when(captcha).comprobar(any());

        mvc.perform(post("/api/auth/recuperar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\"chacra_demo\",\"nombreUsuario\":\"ana\"}"))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(recuperarClave);
    }

    @Test
    void pedir_el_enlace_es_publico_y_responde_lo_mismo_exista_o_no_la_cuenta() throws Exception {
        mvc.perform(post("/api/auth/recuperar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identificadorNegocio\":\" chacra_demo \",\"nombreUsuario\":\"no.existe\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.mensaje").value(AuthController.SOLICITUD_RECIBIDA));
        verify(recuperarClave).solicitar(eq("chacra_demo"), eq("no.existe"), any());
    }

    @Test
    void usar_el_enlace_es_publico_y_un_enlace_vencido_responde_400() throws Exception {
        String cuerpo = "{\"identificadorNegocio\":\"chacra_demo\",\"token\":\"abc\",\"claveNueva\":\"clave-nueva-1\"}";
        mvc.perform(post("/api/auth/restablecer").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isNoContent());

        doThrow(new DominioException("El enlace no es válido o ya venció. Pide uno nuevo."))
                .when(recuperarClave).restablecer(any(), any(), any());
        mvc.perform(post("/api/auth/restablecer").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El enlace no es válido o ya venció. Pide uno nuevo."));
    }

    @Test
    void el_administrador_de_plataforma_no_ve_los_lotes_de_un_negocio() throws Exception {
        mvc.perform(get("/api/lotes").header("Authorization", bearer(null, "admin", Rol.ADMINISTRADOR_PLATAFORMA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void un_operador_registra_un_lote_con_su_propio_usuario() throws Exception {
        when(registrarLote.registrar(any())).thenReturn(new Lote(5L, "Palta Hass", new BigDecimal("1250.500"),
                LocalDate.of(2026, 11, 5), "Chacra Sur", EstadoLote.REGISTRADO, "operador.demo", Instant.now()));

        mvc.perform(post("/api/lotes").header("Authorization", bearer("chacra_demo", "operador.demo", Rol.OPERADOR))
                        .contentType(MediaType.APPLICATION_JSON).content(LOTE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idLote").value(5))
                .andExpect(jsonPath("$.estadoLote").value("REGISTRADO"));

        ArgumentCaptor<RegistrarLoteUseCase.Comando> captura =
                ArgumentCaptor.forClass(RegistrarLoteUseCase.Comando.class);
        verify(registrarLote).registrar(captura.capture());
        assertThat(captura.getValue().usuarioRegistro()).isEqualTo("operador.demo");
        assertThat(captura.getValue().cantidadKg()).isEqualByComparingTo("1250.5");
    }

    @Test
    void un_lote_con_regla_rota_responde_400_y_uno_inexistente_404() throws Exception {
        when(registrarLote.registrar(any())).thenThrow(new DominioException("La cantidad en kg debe ser mayor que cero"));
        when(consultarLotes.obtener(99L)).thenThrow(new LoteNoEncontradoException(99L));
        String dueno = bearer("chacra_demo", "dueno.demo", Rol.DUENO);

        mvc.perform(post("/api/lotes").header("Authorization", dueno)
                        .contentType(MediaType.APPLICATION_JSON).content(LOTE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("La cantidad en kg debe ser mayor que cero"));
        mvc.perform(get("/api/lotes/99").header("Authorization", dueno)).andExpect(status().isNotFound());
    }

    @Test
    void un_cuerpo_que_no_es_json_valido_responde_400() throws Exception {
        mvc.perform(post("/api/lotes").header("Authorization", bearer("chacra_demo", "dueno.demo", Rol.DUENO))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productoLote\":\"Palta\",\"cantidadKg\":\"mucho\",\"fechaCosecha\":\"2026-11-05\",\"chacraOrigen\":\"Sur\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void solo_el_dueno_configura_destinos_pero_el_operador_los_consulta() throws Exception {
        when(administrarDestinos.registrarDestino(any(), any(), anyBoolean()))
                .thenReturn(new DestinoVenta(1L, "Mercado Lima", "Lima", false, true));
        String destino = "{\"nombreDestino\":\"Mercado Lima\",\"ciudadDestino\":\"Lima\",\"esLocal\":false}";
        String operador = bearer("chacra_demo", "operador.demo", Rol.OPERADOR);
        String dueno = bearer("chacra_demo", "dueno.demo", Rol.DUENO);

        mvc.perform(post("/api/destinos").header("Authorization", operador)
                .contentType(MediaType.APPLICATION_JSON).content(destino)).andExpect(status().isForbidden());
        mvc.perform(put("/api/destinos/1/tarifa").header("Authorization", operador)
                .contentType(MediaType.APPLICATION_JSON).content("{\"costoFletePorKg\":1.2}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/destinos").header("Authorization", operador)).andExpect(status().isOk());
        mvc.perform(post("/api/destinos").header("Authorization", dueno)
                .contentType(MediaType.APPLICATION_JSON).content(destino))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.nombreDestino").value("Mercado Lima"));
        mvc.perform(put("/api/destinos/1/tarifa").header("Authorization", dueno)
                .contentType(MediaType.APPLICATION_JSON).content("{\"costoFletePorKg\":1.2}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void la_lista_de_destinos_trae_el_flete_y_los_precios_vigentes() throws Exception {
        when(administrarDestinos.listarDestinos()).thenReturn(java.util.List.of(
                new DestinoVenta(1L, "Mercado Lima", "Lima", false, true),
                new DestinoVenta(2L, "Mercado Tacna", "Tacna", true, true)));
        when(consultarCondicionesDestinos.vigentes()).thenReturn(java.util.Map.of(1L,
                new pe.agroruta.domain.model.CondicionesDestino(Dinero.de("1.20"),
                        java.util.Map.of("Palta Hass", Dinero.de("5.00")))));

        mvc.perform(get("/api/destinos").header("Authorization", bearer("chacra_demo", "operador.demo", Rol.OPERADOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].costoFletePorKg").value(1.20))
                .andExpect(jsonPath("$[0].precios[0].productoLote").value("Palta Hass"))
                .andExpect(jsonPath("$[0].precios[0].precioPorKg").value(5.00))
                .andExpect(jsonPath("$[1].costoFletePorKg").doesNotExist())
                .andExpect(jsonPath("$[1].precios").isEmpty());
    }

    @Test
    void el_operador_cotiza_un_lote_y_ve_la_mejor_opcion_sin_flete_ni_ganancia() throws Exception {
        Lote lote = new Lote(1L, "Palta Hass", new BigDecimal("1000"), LocalDate.of(2026, 11, 5), "Sur",
                EstadoLote.REGISTRADO, "dueno.demo", Instant.now());
        var lima = new DestinoVenta(2L, "Mercado Lima", "Lima", false, true);
        var tacna = new DestinoVenta(1L, "Mercado Tacna", "Tacna", true, true);
        var cusco = new DestinoVenta(3L, "Mercado Cusco", "Cusco", false, true);
        when(cotizarFlete.cotizar(1L)).thenReturn(new Cotizacion(lote, lote.cantidadKg(), List.of(
                new Cotizacion.Opcion(lima, Dinero.de("5.50"), Dinero.de("1.20"), Dinero.de("5500"),
                        Dinero.de("1200"), Dinero.de("4300")),
                new Cotizacion.Opcion(tacna, Dinero.de("3.00"), Dinero.CERO, Dinero.de("3000"), Dinero.CERO,
                        Dinero.de("3000"))),
                List.of(new Cotizacion.Omitido(cusco, Cotizacion.Motivo.SIN_TARIFA))));

        mvc.perform(get("/api/lotes/1/cotizacion")
                        .header("Authorization", bearer("chacra_demo", "operador.demo", Rol.OPERADOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mejorDestino").value("Mercado Lima"))
                .andExpect(jsonPath("$.opciones[0].conviene").value(true))
                .andExpect(jsonPath("$.opciones[0].precioEsperadoPorKg").value(5.50))
                .andExpect(jsonPath("$.opciones[0].gananciaNeta").doesNotExist())
                .andExpect(jsonPath("$.opciones[0].costoFletePorKg").doesNotExist())
                .andExpect(jsonPath("$.opciones[0].costoFleteTotal").doesNotExist())
                .andExpect(jsonPath("$.opciones[1].conviene").value(false))
                .andExpect(jsonPath("$.destinosSinDatos[0].motivo").value("SIN_TARIFA"));

        mvc.perform(get("/api/lotes/1/cotizacion")
                        .header("Authorization", bearer("chacra_demo", "dueno.demo", Rol.DUENO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.opciones[0].gananciaNeta").value(4300.00))
                .andExpect(jsonPath("$.opciones[0].costoFletePorKg").value(1.20));
    }

    @Test
    void el_operador_registra_pedidos_y_despacha_pero_no_configura_el_transporte() throws Exception {
        when(gestionarPedidos.registrar(any())).thenReturn(new Pedido(3L, 1L, 1L, 1L, new BigDecimal("1000.000"),
                Dinero.de("5.20"), EstadoPedido.PENDIENTE, "operador.demo", Instant.now()));
        when(despacharEnvio.despachar(any(), any(), any())).thenReturn(new Envio(8L, 3L, 1L, 2L, 4L,
                EstadoEnvio.PROGRAMADO, Instant.now(), null, null, "operador.demo"));
        String operador = bearer("chacra_demo", "operador.demo", Rol.OPERADOR);

        mvc.perform(post("/api/pedidos").header("Authorization", operador).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idComprador\":1,\"idLote\":1,\"idDestinoVenta\":1,\"precioAcordadoPorKg\":5.20}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ingresoAcordado").value(5200.00));
        mvc.perform(post("/api/envios").header("Authorization", operador).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idPedido\":3,\"idVehiculo\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estadoEnvio").value("PROGRAMADO"));
        mvc.perform(post("/api/vehiculos").header("Authorization", operador).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idTransportista\":1,\"placaVehiculo\":\"ABC-123\",\"capacidadKg\":2000}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/transportistas").header("Authorization", operador)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombreTransportista\":\"X\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/vehiculos").header("Authorization", operador)).andExpect(status().isOk());
    }

    @Test
    void los_conflictos_responden_409_y_lo_inexistente_404() throws Exception {
        when(despacharEnvio.despachar(any(), any(), any()))
                .thenThrow(new ConflictoDominioException("El vehículo ABC-123 ya tiene un envío en curso"));
        when(despacharEnvio.iniciarRuta(any(), any()))
                .thenThrow(new RecursoNoEncontradoException("No existe el envío 9"));
        String dueno = bearer("chacra_demo", "dueno.demo", Rol.DUENO);

        mvc.perform(post("/api/envios").header("Authorization", dueno).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idPedido\":3,\"idVehiculo\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("El vehículo ABC-123 ya tiene un envío en curso"));
        mvc.perform(post("/api/envios/9/salida").header("Authorization", dueno)).andExpect(status().isNotFound());
    }

    @Test
    void el_operador_registra_la_entrega_y_recibe_la_liquidacion_sin_ganancia() throws Exception {
        var liquidacion = new Liquidacion(1L, 1L, 1L, 1L, new BigDecimal("1250.500"), new BigDecimal("1180.000"),
                new BigDecimal("40.500"), new BigDecimal("30.000"), Dinero.de("5.40"), Dinero.de("1.20"),
                Dinero.de("6372.00"), Dinero.de("1500.60"), Dinero.de("4871.40"), Dinero.de("5252.10"),
                Dinero.de("380.70"), "operador.demo", Instant.now());
        when(registrarEntrega.registrar(any())).thenReturn(liquidacion);
        when(consultarLiquidaciones.obtenerPorEnvio(1L)).thenReturn(liquidacion);
        String operador = bearer("chacra_demo", "operador.demo", Rol.OPERADOR);

        mvc.perform(post("/api/envios/1/entrega").header("Authorization", operador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cantidadRecibidaKg\":1180,\"mermaKg\":40.5,\"rechazoKg\":30}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ingresoReal").value(6372.00))
                .andExpect(jsonPath("$.gananciaReal").doesNotExist())
                .andExpect(jsonPath("$.gananciaEsperada").doesNotExist())
                .andExpect(jsonPath("$.costoFleteTotal").doesNotExist())
                .andExpect(jsonPath("$.perdidaPorMermaYRechazo").doesNotExist());
        mvc.perform(get("/api/envios/1/liquidacion").header("Authorization", operador))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ingresoReal").value(6372.00))
                .andExpect(jsonPath("$.gananciaReal").doesNotExist());
        when(consultarLiquidaciones.listar(0, 50)).thenReturn(List.of(liquidacion));
        mvc.perform(get("/api/liquidaciones").header("Authorization", operador)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ingresoReal").value(6372.00))
                .andExpect(jsonPath("$[0].gananciaReal").doesNotExist());
        mvc.perform(get("/api/liquidaciones").header("Authorization", bearer("chacra_demo", "dueno.demo", Rol.DUENO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].gananciaReal").value(4871.40))
                .andExpect(jsonPath("$[0].gananciaEsperada").value(5252.10))
                .andExpect(jsonPath("$[0].costoFleteTotal").value(1500.60))
                .andExpect(jsonPath("$[0].perdidaPorMermaYRechazo").value(380.70));
        mvc.perform(get("/api/liquidaciones")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/liquidaciones").header("Authorization",
                bearer(null, "admin", Rol.ADMINISTRADOR_PLATAFORMA))).andExpect(status().isForbidden());
    }

    @Test
    void una_entrega_que_no_suma_responde_400_y_una_repetida_409() throws Exception {
        when(registrarEntrega.registrar(any()))
                .thenThrow(new DominioException("Lo recibido, la merma y lo rechazado suman 999.999 kg"))
                .thenThrow(new ConflictoDominioException("El envío 1 está ENTREGADO"));
        String dueno = bearer("chacra_demo", "dueno.demo", Rol.DUENO);
        String cuerpo = "{\"cantidadRecibidaKg\":1,\"mermaKg\":0,\"rechazoKg\":0}";

        mvc.perform(post("/api/envios/1/entrega").header("Authorization", dueno)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/envios/1/entrega").header("Authorization", dueno)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isConflict());
        mvc.perform(post("/api/envios/1/entrega").header("Authorization", dueno)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mermaKg\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sin_token_no_se_accede_a_compradores_pedidos_ni_envios() throws Exception {
        mvc.perform(get("/api/compradores")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/pedidos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/envios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/compradores").header("Authorization", bearer(null, "admin", Rol.ADMINISTRADOR_PLATAFORMA)))
                .andExpect(status().isForbidden());
    }

    @Test
    void cualquier_otra_ruta_exige_token() throws Exception {
        mvc.perform(get("/api/lotes")).andExpect(status().isUnauthorized());
    }

    @Test
    void el_negocio_de_la_peticion_se_limpia_al_terminar() throws Exception {
        mvc.perform(get("/api/lotes").header("Authorization", bearer("chacra_demo", "dueno.demo", Rol.DUENO)));

        assertThat(TenantContext.actual()).isEmpty();
    }

    @Test
    void despertar_el_servidor_es_publico_y_no_devuelve_datos() throws Exception {
        mvc.perform(get("/api/publico/despierto")).andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }
}
