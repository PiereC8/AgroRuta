package pe.agroruta.infrastructure.adapter.out.telegram;

/*
 * TELEGRAM. ADAPTADOR DE SALIDA: la API de bots de Telegram (https://api.telegram.org/bot<token>/método).
 * El token va en la dirección, así que nunca se escribe la dirección en los registros (ClienteHttp solo nombra el
 * servidor). El nombre del bot se pregunta una vez (getMe) para armar los enlaces t.me/bot?start=código.
 */

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import pe.agroruta.domain.model.ResultadoTelegram;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.out.TelegramPort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

public class TelegramBotAdapter implements TelegramPort {

    private static final Logger REGISTRO = LoggerFactory.getLogger(TelegramBotAdapter.class);

    private final ObjectMapper json = new ObjectMapper();
    private final ClienteHttp http;
    private final String urlApi;
    private volatile String usuarioBot;

    public TelegramBotAdapter(ClienteHttp http, String urlBase, String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Falta TELEGRAM_BOT_TOKEN");
        }
        this.http = http;
        this.urlApi = (urlBase.endsWith("/") ? urlBase : urlBase + "/") + "bot" + token.strip() + "/";
    }

    @Override
    public boolean activo() {
        return true;
    }

    @Override
    public String enlaceDeInicio(String codigo) {
        return "https://t.me/" + usuarioBot() + "?start=" + codigo;
    }

    @Override
    public ResultadoTelegram enviarViaje(long chatId, String texto, String urlViaje, String datosRecibido) {
        ObjectNode cuerpo = mensaje(chatId, texto);
        ArrayNode filas = cuerpo.putObject("reply_markup").putArray("inline_keyboard");
        filas.addArray().addObject().put("text", "Abrir mi viaje").put("url", urlViaje);
        filas.addArray().addObject().put("text", "Recibido").put("callback_data", datosRecibido);
        try {
            ClienteHttp.Respuesta r = http.enviar("POST", urlApi + "sendMessage", cuerpo.toString());
            if (r.estado() == 200) {
                return ResultadoTelegram.ENVIADO;
            }
            // 403: el conductor bloqueó el bot; 400 «chat not found»: el chat ya no existe.
            if (r.estado() == 403 || (r.estado() == 400 && r.cuerpo() != null && r.cuerpo().contains("chat not found"))) {
                return ResultadoTelegram.CHAT_NO_DISPONIBLE;
            }
            REGISTRO.warn("Telegram respondió {} al mandar un viaje", r.estado());
            return ResultadoTelegram.NO_DISPONIBLE;
        } catch (ServicioExternoNoDisponibleException e) {
            REGISTRO.warn("Telegram no responde: {}", e.getMessage());
            return ResultadoTelegram.NO_DISPONIBLE;
        }
    }

    @Override
    public void enviarTexto(long chatId, String texto) {
        llamar("sendMessage", mensaje(chatId, texto));
    }

    @Override
    public void responderBoton(String idBoton, String texto) {
        llamar("answerCallbackQuery", json.createObjectNode().put("callback_query_id", idBoton).put("text", texto));
    }

    /** Le dice a Telegram adónde mandar los mensajes del bot y con qué clave (cabecera X-Telegram-Bot-Api-Secret-Token). */
    public boolean registrarWebhook(String url, String secreto) {
        ObjectNode cuerpo = json.createObjectNode().put("url", url).put("secret_token", secreto);
        cuerpo.putArray("allowed_updates").add("message").add("callback_query");
        return llamar("setWebhook", cuerpo);
    }

    private ObjectNode mensaje(long chatId, String texto) {
        ObjectNode cuerpo = json.createObjectNode().put("chat_id", chatId).put("text", texto);
        cuerpo.putObject("link_preview_options").put("is_disabled", true);
        return cuerpo;
    }

    private boolean llamar(String metodo, ObjectNode cuerpo) {
        try {
            ClienteHttp.Respuesta r = http.enviar("POST", urlApi + metodo, cuerpo.toString());
            if (r.estado() != 200) {
                REGISTRO.warn("Telegram respondió {} a {}", r.estado(), metodo);
            }
            return r.estado() == 200;
        } catch (ServicioExternoNoDisponibleException e) {
            REGISTRO.warn("Telegram no responde ({}): {}", metodo, e.getMessage());
            return false;
        }
    }

    private String usuarioBot() {
        if (usuarioBot == null) {
            ClienteHttp.Respuesta r = http.enviar("POST", urlApi + "getMe", "{}");
            try {
                String usuario = r.estado() == 200 ? json.readTree(r.cuerpo()).path("result").path("username").asText("")
                        : "";
                if (usuario.isBlank()) {
                    throw new ServicioExternoNoDisponibleException("Telegram no dijo el nombre del bot");
                }
                usuarioBot = usuario;
            } catch (JsonProcessingException e) {
                throw new ServicioExternoNoDisponibleException("Telegram respondió algo que no se entiende", e);
            }
        }
        return usuarioBot;
    }
}
