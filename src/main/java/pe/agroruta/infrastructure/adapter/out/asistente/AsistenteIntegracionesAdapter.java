package pe.agroruta.infrastructure.adapter.out.asistente;

/*
 * ASISTENTE. ADAPTADOR DE SALIDA: pasa la pregunta a agroruta-integraciones (POST /api/ia/responder), que es quien
 * guarda la clave de OpenAI. Aquí nunca hay una clave de OpenAI. El dictado por voz va a POST /api/ia/transcribir
 * (audio en base64).
 */

import java.util.Base64;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.agroruta.domain.model.RespuestaIa;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.out.AsistenteIaPort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

public class AsistenteIntegracionesAdapter implements AsistenteIaPort {

    private final ObjectMapper json = new ObjectMapper();
    private final ClienteHttp http;
    private final String url;
    private final String urlVoz;
    private final String clave;

    public AsistenteIntegracionesAdapter(ClienteHttp http, String urlBase, String clave) {
        this.http = http;
        String base = urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase;
        this.url = base + "/api/ia/responder";
        this.urlVoz = base + "/api/ia/transcribir";
        this.clave = clave;
    }

    @Override
    public RespuestaIa responder(String instrucciones, String datos, String pregunta) {
        String cuerpo = json.createObjectNode().put("instrucciones", instrucciones).put("datos", datos)
                .put("pregunta", pregunta).toString();
        ClienteHttp.Respuesta respuesta = http.enviar("POST", url, cuerpo, cabeceras());
        if (respuesta.estado() != 200) {
            throw new ServicioExternoNoDisponibleException("El asistente respondió con el estado " + respuesta.estado());
        }
        try {
            JsonNode r = json.readTree(respuesta.cuerpo());
            String texto = r.path("respuesta").asText("");
            if (texto.isBlank()) {
                throw new ServicioExternoNoDisponibleException("El asistente respondió en blanco");
            }
            // Si no dice que es real, se toma como de prueba (lo más prudente).
            return new RespuestaIa(texto.strip(), r.path("simulado").asBoolean(true));
        } catch (JsonProcessingException e) {
            throw new ServicioExternoNoDisponibleException("El asistente respondió algo que no se entiende", e);
        }
    }

    @Override
    public String transcribir(byte[] audio, String tipo) {
        String cuerpo = json.createObjectNode().put("audio", Base64.getEncoder().encodeToString(audio))
                .put("tipo", tipo == null ? "" : tipo).toString();
        ClienteHttp.Respuesta respuesta = http.enviar("POST", urlVoz, cuerpo, cabeceras());
        if (respuesta.estado() != 200) {
            throw new ServicioExternoNoDisponibleException("El dictado respondió con el estado " + respuesta.estado());
        }
        try {
            return json.readTree(respuesta.cuerpo()).path("texto").asText("");
        } catch (JsonProcessingException e) {
            throw new ServicioExternoNoDisponibleException("El dictado respondió algo que no se entiende", e);
        }
    }

    private String[] cabeceras() {
        return clave.isBlank() ? new String[0] : new String[] {"X-Clave-Servicio", clave};
    }
}
