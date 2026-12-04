package pe.agroruta.infrastructure.adapter.in.web;

import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.agroruta.domain.port.in.ConfirmarPagoUseCase;

/**
 * Notificaciones de la pasarela. No se confía en lo que dicen: solo se toma el identificador del pago y se
 * pregunta a la pasarela por su estado real. Se responde 200 enseguida para que no la reintente sin necesidad.
 * Con la clave secreta configurada (MERCADOPAGO_CLAVE_WEBHOOK), además se exige la firma x-signature: sin firma
 * válida se responde 401 y no se consulta nada.
 */
@RestController
@RequestMapping("/api/webhooks")
public class WebhookPagoController {

    private static final Pattern FORMATO_ID = Pattern.compile("^[A-Za-z0-9_-]{3,64}$");

    private final ConfirmarPagoUseCase confirmarPago;
    private final FirmaWebhook firma;
    private final ObjectMapper json = new ObjectMapper();

    public WebhookPagoController(ConfirmarPagoUseCase confirmarPago, FirmaWebhook firma) {
        this.confirmarPago = confirmarPago;
        this.firma = firma;
    }

    @PostMapping("/pago")
    public ResponseEntity<Map<String, Object>> pago(@RequestBody JsonNode evento,
                                                    @RequestHeader(value = "x-signature", required = false)
                                                    String encabezadoFirma,
                                                    @RequestHeader(value = "x-request-id", required = false)
                                                    String idPedido,
                                                    @RequestParam(value = "data.id", required = false)
                                                    String idEnUrl) {
        String idPago = idDelPago(evento);
        if (firma.activa()) {
            // La firma cubre el data.id de la URL: el del cuerpo debe ser el mismo, o se estaría usando uno sin firmar.
            boolean mismoId = idEnUrl != null && (idPago == null || idPago.equals(idEnUrl.strip()));
            if (!mismoId || !firma.valida(encabezadoFirma, idPedido, idEnUrl)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("recibido", false, "procesado", false));
            }
        }
        if (idPago == null) {
            return ResponseEntity.ok(Map.of("recibido", true, "procesado", false));
        }
        return ResponseEntity.ok(Map.of("recibido", true, "procesado", confirmarPago.confirmar(idPago)));
    }

    private String idDelPago(JsonNode evento) {
        String tipo = evento.path("type").asText(null);
        if (tipo != null && !"payment".equals(tipo)) {
            return null;
        }
        JsonNode datos = evento.path("data");
        try {
            if (datos.isTextual()) {
                datos = json.readTree(datos.asText());
            }
        } catch (JsonProcessingException e) {
            return null;
        }
        String id = datos.path("id").asText(null);
        return id != null && FORMATO_ID.matcher(id).matches() ? id : null;
    }
}
