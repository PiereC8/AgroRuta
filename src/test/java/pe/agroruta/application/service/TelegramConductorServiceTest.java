package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.ConexionTelegram;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.MensajeTelegram;
import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.Plan;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ResultadoTelegram;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.port.out.GeneradorTokenPort;
import pe.agroruta.domain.port.out.TelegramPort;
import pe.agroruta.domain.port.out.TelegramRepositoryPort;

/** Prueba el bot de Telegram del conductor sin Telegram ni base de datos: conectar, mandar el viaje, «Recibido» y /salir. */
class TelegramConductorServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");
    private static final String NEGOCIO = "sol_de_tacna";
    private static final long CHAT = 5551234L;

    private TelegramGrabador telegram;
    private TelegramEnMemoria repositorio;
    private Falsos.TransporteEnMemoria transporte;
    private Falsos.EjecutorDirecto ejecutor;
    private TelegramConductorService servicio;
    private Long idJuan;

    @BeforeEach
    void preparar() {
        telegram = new TelegramGrabador();
        repositorio = new TelegramEnMemoria();
        transporte = new Falsos.TransporteEnMemoria();
        ejecutor = new Falsos.EjecutorDirecto();
        Falsos.NegociosEnMemoria negocios = new Falsos.NegociosEnMemoria(new ArrayList<>());
        negocios.guardar(new Negocio(null, NEGOCIO, "Sol de Tacna", Plan.CHACRA, true));
        servicio = new TelegramConductorService(telegram, repositorio, transporte, negocios, ejecutor,
                new CodigosLargos(), Clock.fixed(AHORA, ZoneId.of("America/Lima")));
        idJuan = transporte.guardarTransportista(Transportista.nuevo("Juan Quispe", "987654321")).idTransportista();
    }

    /** Hace lo que el conductor: pide el enlace y lo abre en Telegram. */
    private void conectarJuan() {
        String url = servicio.enlaceDeConexion(NEGOCIO, idJuan).url();
        servicio.atender(new MensajeTelegram(CHAT, "/start " + url.substring(url.indexOf("start=") + 6), null, null));
    }

    @Test
    void el_enlace_de_conexion_lleva_un_codigo_de_un_solo_uso_que_vence_en_24_horas() {
        var enlace = servicio.enlaceDeConexion(NEGOCIO, idJuan);

        assertThat(enlace.url()).startsWith("https://t.me/agroruta_bot?start=codigo-de-prueba-");
        assertThat(enlace.fechaExpiracion()).isEqualTo(AHORA.plus(TelegramConductorService.VIGENCIA_CODIGO));
        // Se guarda solo el hash del código, nunca el código.
        assertThat(repositorio.codigos).containsOnlyKeys("hash:" + enlace.url().substring(enlace.url().indexOf('=') + 1));
    }

    @Test
    void no_da_enlace_si_el_bot_esta_apagado_o_el_conductor_no_existe() {
        assertThatThrownBy(() -> servicio.enlaceDeConexion(NEGOCIO, 99L)).isInstanceOf(RecursoNoEncontradoException.class);
        telegram.activo = false;
        assertThatThrownBy(() -> servicio.enlaceDeConexion(NEGOCIO, idJuan)).isInstanceOf(DominioException.class)
                .hasMessageContaining("WhatsApp");
    }

    @Test
    void start_con_el_codigo_conecta_el_chat_y_saluda_por_su_nombre() {
        conectarJuan();

        assertThat(servicio.conectados(NEGOCIO)).containsExactly(idJuan);
        assertThat(telegram.textos).singleElement().asString().contains("Listo, Juan Quispe").contains("Sol de Tacna")
                .contains("/salir");
        assertThat(ejecutor.negocios).containsExactly(NEGOCIO);
    }

    @Test
    void el_mismo_codigo_no_sirve_dos_veces_ni_despues_de_vencer() {
        String url = servicio.enlaceDeConexion(NEGOCIO, idJuan).url();
        String codigo = url.substring(url.indexOf('=') + 1);
        servicio.atender(new MensajeTelegram(CHAT, "/start " + codigo, null, null));
        servicio.atender(new MensajeTelegram(777L, "/start " + codigo, null, null));

        assertThat(telegram.textos.get(1)).isEqualTo(TelegramConductorService.CODIGO_INVALIDO);
        assertThat(repositorio.chats).containsValue(CHAT).doesNotContainValue(777L);

        String otro = servicio.enlaceDeConexion(NEGOCIO, idJuan).url();
        repositorio.codigos.replaceAll((k, v) -> new Codigo(v.conexion(), AHORA.minusSeconds(1), false));
        servicio.atender(new MensajeTelegram(888L, "/start " + otro.substring(otro.indexOf('=') + 1), null, null));
        assertThat(telegram.textos.get(2)).isEqualTo(TelegramConductorService.CODIGO_INVALIDO);
    }

    @Test
    void start_sin_codigo_o_cualquier_texto_responde_la_ayuda() {
        servicio.atender(new MensajeTelegram(CHAT, "/start", null, null));
        servicio.atender(new MensajeTelegram(CHAT, "hola", null, null));
        servicio.atender(new MensajeTelegram(CHAT, "/start ' OR 1=1 --", null, null));

        assertThat(telegram.textos).containsOnly(TelegramConductorService.AYUDA).hasSize(3);
        assertThat(servicio.conectados(NEGOCIO)).isEmpty();
    }

    @Test
    void avisa_el_viaje_con_los_dos_botones_y_lo_registra() {
        conectarJuan();

        boolean enviado = servicio.avisarViaje(NEGOCIO, idJuan, 40L, 12L, "https://x.pe/conductor.html#t=abc",
                Instant.parse("2026-12-08T15:00:00Z"));

        assertThat(enviado).isTrue();
        assertThat(telegram.viajes).singleElement().satisfies(v -> {
            assertThat(v.chatId()).isEqualTo(CHAT);
            assertThat(v.url()).isEqualTo("https://x.pe/conductor.html#t=abc");
            assertThat(v.datos()).isEqualTo("r:sol_de_tacna:40");
            assertThat(v.texto()).contains("envío N.º 40").contains("pedido N.º 12").contains("08/12/2026 10:00");
        });
        assertThat(servicio.avisos(NEGOCIO)).singleElement().satisfies(a -> {
            assertThat(a.idEnvio()).isEqualTo(40L);
            assertThat(a.fechaRecibido()).isNull();
        });
    }

    @Test
    void sin_chat_conectado_o_con_el_bot_apagado_no_manda_nada() {
        assertThat(servicio.avisarViaje(NEGOCIO, idJuan, 40L, 12L, "https://x.pe", null)).isFalse();
        conectarJuan();
        telegram.activo = false;
        assertThat(servicio.avisarViaje(NEGOCIO, idJuan, 40L, 12L, "https://x.pe", null)).isFalse();
        assertThat(telegram.viajes).isEmpty();
    }

    @Test
    void si_el_conductor_bloqueo_el_bot_se_desconecta_solo() {
        conectarJuan();
        telegram.resultado = ResultadoTelegram.CHAT_NO_DISPONIBLE;

        assertThat(servicio.avisarViaje(NEGOCIO, idJuan, 40L, 12L, "https://x.pe", null)).isFalse();
        assertThat(servicio.conectados(NEGOCIO)).isEmpty();
        assertThat(servicio.avisos(NEGOCIO)).isEmpty();
    }

    @Test
    void recibido_marca_la_hora_una_sola_vez_y_solo_desde_el_chat_del_conductor() {
        conectarJuan();
        servicio.avisarViaje(NEGOCIO, idJuan, 40L, 12L, "https://x.pe", null);

        servicio.atender(new MensajeTelegram(999L, null, "b1", "r:sol_de_tacna:40"));
        servicio.atender(new MensajeTelegram(CHAT, null, "b2", "r:sol_de_tacna:40"));
        servicio.atender(new MensajeTelegram(CHAT, null, "b3", "r:sol_de_tacna:40"));
        servicio.atender(new MensajeTelegram(CHAT, null, "b4", "r:otro:x"));

        assertThat(telegram.respuestas).containsExactly("b1:Este viaje ya no está a tu nombre.",
                "b2:¡Gracias! El negocio ya sabe que lo recibiste.", "b3:Ya estaba marcado como recibido.",
                "b4:Este botón ya no sirve.");
        assertThat(servicio.avisos(NEGOCIO)).singleElement().extracting(AvisoTelegram::fechaRecibido).isEqualTo(AHORA);
    }

    @Test
    void salir_quita_el_chat_y_el_duenio_tambien_puede_desconectarlo() {
        conectarJuan();
        servicio.atender(new MensajeTelegram(CHAT, "/salir", null, null));
        assertThat(servicio.conectados(NEGOCIO)).isEmpty();
        assertThat(telegram.textos.get(1)).contains("ya no recibirás viajes");

        conectarJuan();
        servicio.desconectar(NEGOCIO, idJuan);
        assertThat(servicio.conectados(NEGOCIO)).isEmpty();
        assertThat(telegram.textos.get(telegram.textos.size() - 1)).contains("Sol de Tacna dejó de mandarte viajes");
    }

    @Test
    void el_aviso_queda_sin_confirmar_pasados_30_minutos() {
        AvisoTelegram aviso = new AvisoTelegram(1L, 2L, CHAT, AHORA, null);
        assertThat(aviso.sinConfirmar(AHORA.plusSeconds(29 * 60))).isFalse();
        assertThat(aviso.sinConfirmar(AHORA.plusSeconds(31 * 60))).isTrue();
        assertThat(new AvisoTelegram(1L, 2L, CHAT, AHORA, AHORA.plusSeconds(60)).sinConfirmar(AHORA.plusSeconds(3600)))
                .isFalse();
    }

    // ---- Falsos ----

    /** Códigos con la forma real (20+ caracteres), predecibles. */
    static class CodigosLargos implements GeneradorTokenPort {
        private int contador;

        @Override
        public String nuevoToken() {
            return "codigo-de-prueba-" + String.format("%06d", ++contador);
        }

        @Override
        public String hash(String token) {
            return "hash:" + token;
        }

        @Override
        public String nuevoCodigo() {
            return "000000";
        }
    }

    record Viaje(long chatId, String texto, String url, String datos) {
    }

    /** Graba lo que el bot habría mandado. */
    static class TelegramGrabador implements TelegramPort {
        boolean activo = true;
        ResultadoTelegram resultado = ResultadoTelegram.ENVIADO;
        final List<String> textos = new ArrayList<>();
        final List<Viaje> viajes = new ArrayList<>();
        final List<String> respuestas = new ArrayList<>();

        @Override
        public boolean activo() {
            return activo;
        }

        @Override
        public String enlaceDeInicio(String codigo) {
            return "https://t.me/agroruta_bot?start=" + codigo;
        }

        @Override
        public ResultadoTelegram enviarViaje(long chatId, String texto, String urlViaje, String datosRecibido) {
            if (resultado == ResultadoTelegram.ENVIADO) {
                viajes.add(new Viaje(chatId, texto, urlViaje, datosRecibido));
            }
            return resultado;
        }

        @Override
        public void enviarTexto(long chatId, String texto) {
            textos.add(texto);
        }

        @Override
        public void responderBoton(String idBoton, String texto) {
            respuestas.add(idBoton + ":" + texto);
        }
    }

    record Codigo(ConexionTelegram conexion, Instant vence, boolean usado) {
    }

    /** Las tres tablas de Telegram en memoria. */
    static class TelegramEnMemoria implements TelegramRepositoryPort {
        final Map<String, Codigo> codigos = new HashMap<>();
        final Map<ConexionTelegram, Long> chats = new HashMap<>();
        final Map<String, AvisoTelegram> avisos = new HashMap<>();

        @Override
        public void guardarCodigo(String hashCodigo, ConexionTelegram conexion, Instant fechaExpiracion) {
            codigos.put(hashCodigo, new Codigo(conexion, fechaExpiracion, false));
        }

        @Override
        public Optional<ConexionTelegram> usarCodigo(String hashCodigo, Instant ahora) {
            Codigo c = codigos.get(hashCodigo);
            if (c == null || c.usado() || !c.vence().isAfter(ahora)) {
                return Optional.empty();
            }
            codigos.put(hashCodigo, new Codigo(c.conexion(), c.vence(), true));
            return Optional.of(c.conexion());
        }

        @Override
        public void conectar(ConexionTelegram conexion, long chatId, Instant ahora) {
            chats.put(conexion, chatId);
        }

        @Override
        public Optional<Long> chatDe(ConexionTelegram conexion) {
            return Optional.ofNullable(chats.get(conexion));
        }

        @Override
        public List<Long> conectados(String identificadorNegocio) {
            return chats.keySet().stream().filter(c -> c.identificadorNegocio().equals(identificadorNegocio))
                    .map(ConexionTelegram::idTransportista).sorted().toList();
        }

        @Override
        public void desconectar(ConexionTelegram conexion) {
            chats.remove(conexion);
        }

        @Override
        public int desconectarChat(long chatId) {
            int antes = chats.size();
            chats.values().removeIf(c -> c == chatId);
            return antes - chats.size();
        }

        @Override
        public void registrarAviso(String identificadorNegocio, AvisoTelegram aviso) {
            avisos.put(identificadorNegocio + ":" + aviso.idEnvio(), aviso);
        }

        @Override
        public Optional<AvisoTelegram> aviso(String identificadorNegocio, Long idEnvio) {
            return Optional.ofNullable(avisos.get(identificadorNegocio + ":" + idEnvio));
        }

        @Override
        public void marcarRecibido(String identificadorNegocio, Long idEnvio, Instant ahora) {
            avisos.computeIfPresent(identificadorNegocio + ":" + idEnvio, (k, a) ->
                    new AvisoTelegram(a.idEnvio(), a.idTransportista(), a.chatId(), a.fechaEnviado(), ahora));
        }

        @Override
        public List<AvisoTelegram> avisosDesde(String identificadorNegocio, Instant desde) {
            return avisos.entrySet().stream().filter(e -> e.getKey().startsWith(identificadorNegocio + ":"))
                    .map(Map.Entry::getValue).filter(a -> !a.fechaEnviado().isBefore(desde)).toList();
        }
    }
}
