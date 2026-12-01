package pe.agroruta.infrastructure.adapter.out.documento;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.ResultadoDocumento.Estado;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.port.out.DocumentoPort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/** Pregunta el DNI o RUC al servicio agroruta-integraciones. */
public class DocumentoIntegracionesAdapter implements DocumentoPort {

    private final ObjectMapper json = new ObjectMapper();
    private final ClienteHttp http;
    private final String url;
    private final String clave;

    public DocumentoIntegracionesAdapter(ClienteHttp http, String urlBase, String clave) {
        this.http = http;
        this.url = (urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase)
                + "/api/documentos/consultar";
        this.clave = clave;
    }

    @Override
    public ResultadoDocumento consultar(String documento) {
        try {
            String[] cabeceras = clave.isBlank() ? new String[0] : new String[] {"X-Clave-Servicio", clave};
            ClienteHttp.Respuesta respuesta = http.enviar("POST", url,
                    json.createObjectNode().put("numero", documento).toString(), cabeceras);
            if (respuesta.estado() != 200) {
                return ResultadoDocumento.de(Estado.NO_DISPONIBLE);
            }
            JsonNode r = json.readTree(respuesta.cuerpo());
            if (!r.path("encontrado").isBoolean()) {
                return ResultadoDocumento.de(Estado.NO_DISPONIBLE);
            }
            boolean simulado = r.path("simulado").asBoolean(true);
            if (!r.path("encontrado").asBoolean()) {
                return new ResultadoDocumento(Estado.NO_ENCONTRADO, null, null, null, null, simulado);
            }
            String nombre = texto(r, "nombre");
            return nombre == null ? ResultadoDocumento.de(Estado.NO_DISPONIBLE)
                    : new ResultadoDocumento(Estado.ENCONTRADO, nombre, texto(r, "estado"), texto(r, "condicion"),
                            texto(r, "ciudad"), simulado);
        } catch (ServicioExternoNoDisponibleException | JsonProcessingException e) {
            return ResultadoDocumento.de(Estado.NO_DISPONIBLE);
        }
    }

    private static String texto(JsonNode nodo, String campo) {
        return nodo.hasNonNull(campo) && !nodo.get(campo).asText().isBlank() ? nodo.get(campo).asText().strip() : null;
    }
}
