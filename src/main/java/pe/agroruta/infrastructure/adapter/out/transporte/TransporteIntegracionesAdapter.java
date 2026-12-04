package pe.agroruta.infrastructure.adapter.out.transporte;

/*
 * Integración (2). ADAPTADOR DE SALIDA: pide el SOAT y la licencia a agroruta-integraciones por REST.
 */

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.out.PadronTransportePort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/** Si el servicio no responde o responde algo raro, lanza ServicioExternoNoDisponibleException. */
public class TransporteIntegracionesAdapter implements PadronTransportePort {

    private final ObjectMapper json = new ObjectMapper();
    private final ClienteHttp http;
    private final String urlBase;
    private final String clave;
    private volatile boolean simulado = true;

    public TransporteIntegracionesAdapter(ClienteHttp http, String urlBase, String clave) {
        this.http = http;
        this.urlBase = (urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase)
                + "/api/transporte/";
        this.clave = clave;
    }

    @Override
    public Optional<Datos> soat(String placa) {
        JsonNode r = pedir("soat", "placa", placa);
        JsonNode s = r.path("soat");
        if (!r.path("encontrado").asBoolean() || !s.isObject()) {
            return Optional.empty();
        }
        String aseguradora = texto(s, "aseguradora");
        String poliza = texto(s, "poliza");
        String detalle = aseguradora == null ? null : aseguradora + (poliza == null ? "" : " · póliza " + poliza);
        return Optional.of(new Datos(detalle, fecha(s, "fin"), texto(s, "estado"), simulado));
    }

    @Override
    public Optional<Datos> licencia(String dni) {
        JsonNode r = pedir("licencia", "dni", dni);
        if (!r.path("encontrado").asBoolean()) {
            return Optional.empty();
        }
        List<JsonNode> licencias = new ArrayList<>();
        r.path("licencias").forEach(licencias::add);
        // Si tiene varias (auto y moto, por ejemplo), cuenta la que vence más tarde.
        return licencias.stream()
                .max(Comparator.comparing(l -> Optional.ofNullable(fecha(l, "vencimiento")).orElse(LocalDate.MIN)))
                .map(l -> new Datos(detalleLicencia(l), fecha(l, "vencimiento"), texto(l, "estado"), simulado));
    }

    @Override
    public boolean simulado() {
        return simulado;
    }

    private static String detalleLicencia(JsonNode l) {
        String numero = texto(l, "numero");
        String categoria = texto(l, "categoria");
        String restricciones = texto(l, "restricciones");
        StringBuilder detalle = new StringBuilder(numero == null ? "Licencia" : "Licencia " + numero);
        if (categoria != null) {
            detalle.append(" · categoría ").append(categoria);
        }
        if (restricciones != null) {
            detalle.append(" · ").append(restricciones.toLowerCase());
        }
        return detalle.toString();
    }

    private JsonNode pedir(String ruta, String campo, String valor) {
        try {
            String[] cabeceras = clave.isBlank() ? new String[0] : new String[] {"X-Clave-Servicio", clave};
            ClienteHttp.Respuesta respuesta = http.enviar("POST", urlBase + ruta,
                    json.createObjectNode().put(campo, valor).toString(), cabeceras);
            if (respuesta.estado() != 200) {
                throw new ServicioExternoNoDisponibleException("La consulta de " + ruta + " respondió "
                        + respuesta.estado());
            }
            JsonNode r = json.readTree(respuesta.cuerpo());
            if (r == null || !r.path("encontrado").isBoolean()) {
                throw new ServicioExternoNoDisponibleException("La consulta de " + ruta + " respondió algo raro");
            }
            // Si no dice que es real, se toma como simulado (lo más prudente).
            simulado = r.path("simulado").asBoolean(true);
            return r;
        } catch (JsonProcessingException e) {
            throw new ServicioExternoNoDisponibleException("La consulta de " + ruta + " respondió algo raro", e);
        }
    }

    private static LocalDate fecha(JsonNode nodo, String campo) {
        String texto = texto(nodo, campo);
        try {
            return texto == null ? null : LocalDate.parse(texto);
        } catch (DateTimeParseException e) {
            throw new ServicioExternoNoDisponibleException("Fecha que no se entiende en " + campo, e);
        }
    }

    private static String texto(JsonNode nodo, String campo) {
        return nodo.hasNonNull(campo) && !nodo.get(campo).asText().isBlank() ? nodo.get(campo).asText().strip() : null;
    }
}
