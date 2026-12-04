package pe.agroruta.infrastructure.adapter.out.clima;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import pe.agroruta.domain.model.AvisoClima;
import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.out.ClimaPort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/** Pregunta el clima al servicio agroruta-integraciones, que lee los avisos de SENAMHI. */
public class ClimaIntegracionesAdapter implements ClimaPort {

    private final ObjectMapper json = new ObjectMapper();
    private final ClienteHttp http;
    private final String urlBase;
    private final String clave;

    public ClimaIntegracionesAdapter(ClienteHttp http, String urlBase, String clave) {
        this.http = http;
        this.clave = clave;
        this.urlBase = urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase;
    }

    @Override
    public boolean activo() {
        return true;
    }

    @Override
    public ClimaRuta evaluar(List<Coordenada> camino) {
        ObjectNode pedido = json.createObjectNode();
        ArrayNode puntos = pedido.putArray("puntos");
        camino.forEach(c -> puntos.addObject().put("latitud", c.latitud()).put("longitud", c.longitud()));
        String[] cabeceras = clave.isBlank() ? new String[0] : new String[] {"X-Clave-Servicio", clave};
        ClienteHttp.Respuesta respuesta = http.enviar("POST", urlBase + "/api/clima/evaluar-ruta", pedido.toString(),
                cabeceras);
        if (respuesta.estado() != 200) {
            throw new ServicioExternoNoDisponibleException("El servicio de clima respondió " + respuesta.estado());
        }
        try {
            return leer(json.readTree(respuesta.cuerpo()));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeException e) {
            throw new ServicioExternoNoDisponibleException("La respuesta del servicio de clima no se pudo leer", e);
        }
    }

    private static ClimaRuta leer(JsonNode raiz) {
        ClimaRuta.Estado estado = ClimaRuta.Estado.valueOf(raiz.path("resultado").asText());
        List<AvisoClima> avisos = new ArrayList<>();
        for (JsonNode cruce : raiz.path("cruces")) {
            JsonNode a = cruce.path("aviso");
            String emitido = texto(a, "emitido");
            avisos.add(new AvisoClima(a.path("nivel").asInt(), a.path("color").asText(), a.path("titulo").asText(),
                    texto(a, "descripcion"), texto(a, "recomendacion"), cruce.path("kmDesdeSalida").asDouble(),
                    emitido == null ? null : LocalDate.parse(emitido), a.path("desactualizado").asBoolean(),
                    texto(a, "fuente")));
        }
        if ((estado == ClimaRuta.Estado.CON_AVISOS) == avisos.isEmpty()) {
            throw new IllegalArgumentException("El resultado no coincide con los avisos");
        }
        return new ClimaRuta(estado, avisos, raiz.path("datosCompletos").asBoolean());
    }

    private static String texto(JsonNode nodo, String campo) {
        return nodo.hasNonNull(campo) ? nodo.get(campo).asText() : null;
    }
}
