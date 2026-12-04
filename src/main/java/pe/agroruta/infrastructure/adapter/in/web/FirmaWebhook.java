package pe.agroruta.infrastructure.adapter.in.web;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/*
 * PAGOS. QUÉ ES: comprueba que una notificación la mandó Mercado Pago, con la firma del encabezado x-signature.
 * CÓMO (documentación oficial de Webhooks, enfoque «Sin SDKs»):
 *   1) x-signature trae "ts=...,v1=...".
 *   2) Se arma el texto "id:<data.id de la URL en minúsculas>;request-id:<x-request-id>;ts:<ts>;". Si falta data.id o
 *      x-request-id, esa parte se quita.
 *   3) Se calcula HMAC-SHA256 de ese texto con la clave secreta de la aplicación (Tus integraciones > Webhooks) en
 *      hexadecimal y se compara con v1.
 * No se revisa la antigüedad de ts: aunque llegue repetida, el pago siempre se vuelve a consultar en Mercado Pago.
 */
public record FirmaWebhook(String claveSecreta) {

    public FirmaWebhook {
        claveSecreta = claveSecreta == null ? "" : claveSecreta.strip();
    }

    /** Sin clave configurada no se puede comprobar nada (modo simulado o pruebas). */
    public boolean activa() {
        return !claveSecreta.isEmpty();
    }

    public boolean valida(String encabezadoFirma, String idPedido, String dataId) {
        if (encabezadoFirma == null) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String parte : encabezadoFirma.split(",")) {
            String[] claveValor = parte.split("=", 2);
            if (claveValor.length == 2) {
                switch (claveValor[0].strip()) {
                    case "ts" -> ts = claveValor[1].strip();
                    case "v1" -> v1 = claveValor[1].strip();
                    default -> { }
                }
            }
        }
        if (ts == null || ts.isEmpty() || v1 == null || v1.isEmpty()) {
            return false;
        }
        StringBuilder texto = new StringBuilder();
        if (dataId != null && !dataId.isBlank()) {
            texto.append("id:").append(dataId.strip().toLowerCase(Locale.ROOT)).append(';');
        }
        if (idPedido != null && !idPedido.isBlank()) {
            texto.append("request-id:").append(idPedido.strip()).append(';');
        }
        texto.append("ts:").append(ts).append(';');
        byte[] esperada = HexFormat.of().formatHex(hmac(texto.toString())).getBytes(StandardCharsets.US_ASCII);
        // Comparación en tiempo constante: no deja adivinar la firma por cuánto tarda en responder.
        return MessageDigest.isEqual(esperada, v1.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }

    private byte[] hmac(String texto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(claveSecreta.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(texto.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("No se pudo calcular la firma del webhook", e);
        }
    }

    @Override
    public String toString() {
        // La clave nunca sale en registros ni mensajes de error.
        return "FirmaWebhook[" + (activa() ? "activa" : "sin clave") + "]";
    }
}
