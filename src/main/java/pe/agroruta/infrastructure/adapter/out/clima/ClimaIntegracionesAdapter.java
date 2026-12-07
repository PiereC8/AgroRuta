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
import pe.agroruta.domain.model.PanoramaClima;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.ZonaClima;
import pe.agroruta.domain.port.out.ClimaPort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/** Pregunta el clima al servicio agroruta-integraciones, que lee los avisos de SENAMHI. */
public class ClimaIntegracionesAdapter implements ClimaPort {

    private final ObjectMapper json = new ObjectMapper();
    private final ClienteHttp http;
    private final String urlBase;
    private final String clave;
    private volatile PanoramaGuardado ultimoPanorama;

    static final int MAXIMO_PUNTOS = 300;
    private static final long VIGENCIA_PANORAMA_NANOS = 10L * 60 * 1_000_000_000;

    private record PanoramaGuardado(PanoramaClima panorama, long cuando) {
    }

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

    /**
     * Las zonas vienen con miles de puntos (1 MB con 5 avisos): se guardan 10 minutos (SENAMHI no cambia más
     * seguido) y se aligeran antes de mandarlas al navegador.
     */
    @Override
    public PanoramaClima panorama() {
        PanoramaGuardado guardado = ultimoPanorama;
        if (guardado != null && System.nanoTime() - guardado.cuando() < VIGENCIA_PANORAMA_NANOS) {
            return guardado.panorama();
        }
        String[] cabeceras = clave.isBlank() ? new String[0] : new String[] {"X-Clave-Servicio", clave};
        ClienteHttp.Respuesta respuesta = http.enviar("GET", urlBase + "/api/clima/avisos?zonas=true", null,
                cabeceras);
        if (respuesta.estado() != 200) {
            throw new ServicioExternoNoDisponibleException("El servicio de clima respondió " + respuesta.estado());
        }
        try {
            PanoramaClima panorama = leerPanorama(json.readTree(respuesta.cuerpo()));
            ultimoPanorama = new PanoramaGuardado(panorama, System.nanoTime());
            return panorama;
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeException e) {
            throw new ServicioExternoNoDisponibleException("La respuesta del servicio de clima no se pudo leer", e);
        }
    }

    static PanoramaClima leerPanorama(JsonNode raiz) {
        List<ZonaClima> zonas = new ArrayList<>();
        for (JsonNode a : raiz.path("avisos")) {
            List<List<Coordenada>> anillos = new ArrayList<>();
            // zonas: polígonos -> anillos -> [latitud, longitud]. Del polígono basta el borde exterior (el primero).
            for (JsonNode poligono : a.path("zonas")) {
                List<Coordenada> borde = aligerar(poligono.path(0));
                if (borde.size() >= 3) {
                    anillos.add(borde);
                }
            }
            String emitido = texto(a, "emitido");
            zonas.add(new ZonaClima(a.path("nivel").asInt(), a.path("color").asText(), a.path("titulo").asText(),
                    texto(a, "descripcion"), texto(a, "recomendacion"),
                    emitido == null ? null : LocalDate.parse(emitido), a.path("desactualizado").asBoolean(),
                    texto(a, "fuente"), anillos));
        }
        return PanoramaClima.de(raiz.path("datosCompletos").asBoolean(), zonas);
    }

    /** Deja como mucho MAXIMO_PUNTOS por borde (uno de cada n) y redondea a 4 decimales (unos 11 m). */
    private static List<Coordenada> aligerar(JsonNode anillo) {
        int total = anillo.size();
        int paso = Math.max(1, (int) Math.ceil(total / (double) MAXIMO_PUNTOS));
        List<Coordenada> puntos = new ArrayList<>();
        for (int i = 0; i < total; i += paso) {
            JsonNode p = anillo.get(i);
            puntos.add(new Coordenada(redondear(p.path(0).asDouble()), redondear(p.path(1).asDouble())));
        }
        return puntos;
    }

    private static double redondear(double valor) {
        return Math.round(valor * 10_000) / 10_000.0;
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
