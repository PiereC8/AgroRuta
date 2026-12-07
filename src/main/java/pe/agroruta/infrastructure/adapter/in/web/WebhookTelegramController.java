package pe.agroruta.infrastructure.adapter.in.web;

/*
 * TELEGRAM. ADAPTADOR DE ENTRADA (web): POST /api/webhooks/telegram. Telegram manda aquí lo que la gente escribe o
 * pulsa en el bot. Solo se acepta con la clave secreta que se le dio a Telegram al registrar esta dirección
 * (cabecera X-Telegram-Bot-Api-Secret-Token); sin ella, 401 y no se lee nada. Solo chats privados.
 * Se responde 200 aunque algo falle por dentro, para que Telegram no repita el mismo mensaje sin fin.
 */

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import com.fasterxml.jackson.databind.JsonNode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.agroruta.domain.model.MensajeTelegram;
import pe.agroruta.domain.port.in.AtenderTelegramUseCase;

@RestController
@RequestMapping("/api/webhooks")
public class WebhookTelegramController {

    private static final Logger REGISTRO = LoggerFactory.getLogger(WebhookTelegramController.class);

    private final AtenderTelegramUseCase atender;
    private final byte[] secreto;

    public WebhookTelegramController(AtenderTelegramUseCase atender,
                                     @Value("${agroruta.telegram.secreto-webhook:}") String secreto) {
        this.atender = atender;
        this.secreto = secreto.strip().getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/telegram")
    public ResponseEntity<Void> recibir(@RequestBody JsonNode actualizacion,
                                        @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false)
                                        String clave) {
        if (secreto.length == 0 || clave == null
                || !MessageDigest.isEqual(secreto, clave.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            MensajeTelegram mensaje = leer(actualizacion);
            if (mensaje != null) {
                atender.atender(mensaje);
            }
        } catch (RuntimeException e) {
            REGISTRO.warn("No se pudo atender un mensaje de Telegram: {}", e.getMessage());
        }
        return ResponseEntity.ok().build();
    }

    /** Un mensaje de texto o un botón pulsado, solo de chats privados; cualquier otra cosa se ignora. */
    static MensajeTelegram leer(JsonNode actualizacion) {
        JsonNode mensaje = actualizacion.path("message");
        if (mensaje.isObject()) {
            JsonNode chat = mensaje.path("chat");
            if (!"private".equals(chat.path("type").asText()) || !chat.path("id").canConvertToLong()) {
                return null;
            }
            return new MensajeTelegram(chat.path("id").asLong(), mensaje.path("text").asText(""), null, null);
        }
        JsonNode boton = actualizacion.path("callback_query");
        if (boton.isObject() && boton.hasNonNull("id")) {
            JsonNode chat = boton.path("message").path("chat");
            if (chat.isObject() && !"private".equals(chat.path("type").asText())) {
                return null;
            }
            long chatId = chat.path("id").canConvertToLong() && chat.hasNonNull("id") ? chat.path("id").asLong()
                    : boton.path("from").path("id").asLong();
            return new MensajeTelegram(chatId, null, boton.path("id").asText(), boton.path("data").asText(""));
        }
        return null;
    }
}
