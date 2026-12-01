package pe.agroruta.domain.port.out;

import pe.agroruta.domain.model.ResultadoDocumento;

/** Consulta un DNI o RUC en el padrón. Nunca lanza error por una caída: responde NO_DISPONIBLE. */
public interface DocumentoPort {

    ResultadoDocumento consultar(String documento);
}
