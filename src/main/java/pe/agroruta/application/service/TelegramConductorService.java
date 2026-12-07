package pe.agroruta.application.service;

/*
 * TELEGRAM DEL CONDUCTOR. Un solo bot para toda la plataforma.
 * 1) Conectar (una vez): el Dueño pide «Conectar Telegram» y le pasa al conductor el enlace t.me/bot?start=código.
 *    Al pulsar «Iniciar», Telegram nos manda «/start código»: el código (un solo uso, 24 h) dice qué conductor de qué
 *    negocio es, y se guarda su chat. Telegram exige esto: un bot no puede escribirle a quien no lo inició.
 * 2) Cada despacho: si el conductor tiene chat, el bot le manda el viaje con «Abrir mi viaje» y «Recibido».
 * 3) «Recibido» queda registrado con la hora; /salir lo desconecta. Si bloqueó el bot, se desconecta solo.
 * Si algo falla, el despacho sigue y el enlace sale por WhatsApp, como antes.
 */

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.ConexionTelegram;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.EnlaceTelegram;
import pe.agroruta.domain.model.MensajeTelegram;
import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ResultadoTelegram;
import pe.agroruta.domain.model.Transportista;
import pe.agroruta.domain.port.in.AtenderTelegramUseCase;
import pe.agroruta.domain.port.in.ConductorTelegramUseCase;
import pe.agroruta.domain.port.out.EjecutorPorNegocioPort;
import pe.agroruta.domain.port.out.GeneradorTokenPort;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;
import pe.agroruta.domain.port.out.TelegramPort;
import pe.agroruta.domain.port.out.TelegramRepositoryPort;
import pe.agroruta.domain.port.out.TransporteRepositoryPort;

public class TelegramConductorService implements ConductorTelegramUseCase, AtenderTelegramUseCase {

    static final Duration VIGENCIA_CODIGO = Duration.ofHours(24);
    private static final Duration HISTORIAL = Duration.ofDays(30);
    /** «Recibido» lleva el negocio y el envío: r:negocio:idEnvio (Telegram permite hasta 64 bytes). */
    private static final Pattern RECIBIDO = Pattern.compile("^r:([a-z0-9_]{1,31}):(\\d{1,18})$");
    private static final Pattern CODIGO = Pattern.compile("^[A-Za-z0-9_-]{20,64}$");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",
            Locale.forLanguageTag("es-PE")).withZone(ZoneId.of("America/Lima"));

    static final String AYUDA = "Hola. Este es el bot de viajes de AgroRuta: solo manda viajes a los conductores que "
            + "su negocio conectó. Si eres conductor, pide a tu negocio el enlace «Conectar Telegram» y ábrelo en este "
            + "celular. Para dejar de recibir viajes, escribe /salir.";
    static final String CODIGO_INVALIDO = "Este enlace ya se usó o venció. Pide uno nuevo al negocio que te contrató.";

    private final TelegramPort telegram;
    private final TelegramRepositoryPort repositorio;
    private final TransporteRepositoryPort transporte;
    private final NegocioRepositoryPort negocios;
    private final EjecutorPorNegocioPort ejecutor;
    private final GeneradorTokenPort generador;
    private final Clock reloj;

    public TelegramConductorService(TelegramPort telegram, TelegramRepositoryPort repositorio,
                                    TransporteRepositoryPort transporte, NegocioRepositoryPort negocios,
                                    EjecutorPorNegocioPort ejecutor, GeneradorTokenPort generador, Clock reloj) {
        this.telegram = telegram;
        this.repositorio = repositorio;
        this.transporte = transporte;
        this.negocios = negocios;
        this.ejecutor = ejecutor;
        this.generador = generador;
        this.reloj = reloj;
    }

    // ---- Lo que hace el Dueño desde Transporte ----

    @Override
    public EnlaceTelegram enlaceDeConexion(String identificadorNegocio, Long idTransportista) {
        if (!telegram.activo()) {
            throw new DominioException("Telegram no está activado en este servidor. Usa WhatsApp mientras tanto");
        }
        // Se llama dentro de la sesión del Dueño: el conductor se busca en la base de su negocio.
        transporte.buscarTransportista(idTransportista).filter(Transportista::transportistaActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el conductor " + idTransportista));
        String codigo = generador.nuevoToken();
        Instant vence = reloj.instant().plus(VIGENCIA_CODIGO);
        repositorio.guardarCodigo(generador.hash(codigo), new ConexionTelegram(identificadorNegocio, idTransportista),
                vence);
        return new EnlaceTelegram(telegram.enlaceDeInicio(codigo), vence);
    }

    @Override
    public List<Long> conectados(String identificadorNegocio) {
        return repositorio.conectados(identificadorNegocio);
    }

    @Override
    public void desconectar(String identificadorNegocio, Long idTransportista) {
        ConexionTelegram conexion = new ConexionTelegram(identificadorNegocio, idTransportista);
        Optional<Long> chat = repositorio.chatDe(conexion);
        repositorio.desconectar(conexion);
        chat.ifPresent(c -> telegram.enviarTexto(c, "El negocio " + nombreNegocio(identificadorNegocio)
                + " dejó de mandarte viajes por Telegram."));
    }

    @Override
    public List<AvisoTelegram> avisos(String identificadorNegocio) {
        return repositorio.avisosDesde(identificadorNegocio, reloj.instant().minus(HISTORIAL));
    }

    // ---- Cada despacho ----

    @Override
    public boolean avisarViaje(String identificadorNegocio, Long idTransportista, Long idEnvio, Long idPedido,
                               String urlViaje, Instant venceEnlace) {
        if (!telegram.activo() || idTransportista == null || urlViaje == null) {
            return false;
        }
        ConexionTelegram conexion = new ConexionTelegram(identificadorNegocio, idTransportista);
        Optional<Long> chat = repositorio.chatDe(conexion);
        if (chat.isEmpty()) {
            return false;
        }
        String texto = "Nuevo viaje de " + nombreNegocio(identificadorNegocio) + ": envío N.º " + idEnvio
                + (idPedido == null ? "" : " (pedido N.º " + idPedido + ")") + ".\n\n"
                + "1. Pulsa «Abrir mi viaje».\n2. Pulsa «Acepto y comenzar» y deja la pantalla encendida durante la "
                + "ruta.\n3. Pulsa «Recibido» para avisar que ya lo viste."
                + (venceEnlace == null ? "" : "\n\nEl enlace vence el " + FECHA.format(venceEnlace) + ".");
        ResultadoTelegram resultado = telegram.enviarViaje(chat.get(), texto, urlViaje,
                "r:" + identificadorNegocio + ":" + idEnvio);
        switch (resultado) {
            case ENVIADO -> {
                repositorio.registrarAviso(identificadorNegocio,
                        new AvisoTelegram(idEnvio, idTransportista, chat.get(), reloj.instant(), null));
                return true;
            }
            case CHAT_NO_DISPONIBLE -> {
                repositorio.desconectar(conexion);
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    // ---- Lo que escribe o pulsa la gente en el chat del bot ----

    @Override
    public void atender(MensajeTelegram mensaje) {
        if (mensaje.esBoton()) {
            recibido(mensaje);
            return;
        }
        String texto = mensaje.texto() == null ? "" : mensaje.texto().strip();
        if (texto.equals("/start") || texto.startsWith("/start ")) {
            conectar(mensaje.chatId(), texto.substring("/start".length()).strip());
        } else if (texto.equalsIgnoreCase("/salir") || texto.equalsIgnoreCase("/stop")) {
            int quitadas = repositorio.desconectarChat(mensaje.chatId());
            telegram.enviarTexto(mensaje.chatId(), quitadas > 0
                    ? "Listo, ya no recibirás viajes por aquí. Si quieres volver, pide un enlace nuevo a tu negocio."
                    : "Este chat no tenía viajes conectados.");
        } else {
            telegram.enviarTexto(mensaje.chatId(), AYUDA);
        }
    }

    private void conectar(long chatId, String codigo) {
        if (!CODIGO.matcher(codigo).matches()) {
            telegram.enviarTexto(chatId, AYUDA);
            return;
        }
        Optional<ConexionTelegram> conexion = repositorio.usarCodigo(generador.hash(codigo), reloj.instant());
        if (conexion.isEmpty()) {
            telegram.enviarTexto(chatId, CODIGO_INVALIDO);
            return;
        }
        ConexionTelegram c = conexion.get();
        repositorio.conectar(c, chatId, reloj.instant());
        String nombre = ejecutor.ejecutarEn(c.identificadorNegocio(),
                () -> transporte.buscarTransportista(c.idTransportista()).map(Transportista::nombreTransportista))
                .orElse("conductor");
        telegram.enviarTexto(chatId, "Listo, " + nombre + ". Desde ahora tus viajes de "
                + nombreNegocio(c.identificadorNegocio()) + " te llegarán por aquí. Para dejar de recibirlos, "
                + "escribe /salir.");
    }

    private void recibido(MensajeTelegram mensaje) {
        Matcher m = RECIBIDO.matcher(mensaje.datosBoton() == null ? "" : mensaje.datosBoton());
        if (!m.matches()) {
            telegram.responderBoton(mensaje.idBoton(), "Este botón ya no sirve.");
            return;
        }
        String negocio = m.group(1);
        Long idEnvio = Long.valueOf(m.group(2));
        // Solo cuenta si quien pulsa es el mismo chat al que se mandó ese viaje.
        Optional<AvisoTelegram> aviso = repositorio.aviso(negocio, idEnvio).filter(a -> a.chatId() == mensaje.chatId());
        if (aviso.isEmpty()) {
            telegram.responderBoton(mensaje.idBoton(), "Este viaje ya no está a tu nombre.");
            return;
        }
        if (aviso.get().fechaRecibido() != null) {
            telegram.responderBoton(mensaje.idBoton(), "Ya estaba marcado como recibido.");
            return;
        }
        repositorio.marcarRecibido(negocio, idEnvio, reloj.instant());
        telegram.responderBoton(mensaje.idBoton(), "¡Gracias! El negocio ya sabe que lo recibiste.");
    }

    private String nombreNegocio(String identificadorNegocio) {
        return negocios.buscarActivoPorIdentificador(identificadorNegocio).map(Negocio::nombreNegocio)
                .orElse(identificadorNegocio);
    }
}
