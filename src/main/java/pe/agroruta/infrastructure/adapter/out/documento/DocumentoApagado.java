package pe.agroruta.infrastructure.adapter.out.documento;

import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.port.out.DocumentoPort;

/** Sin servicio configurado: los compradores se guardan sin verificar, como siempre. */
public class DocumentoApagado implements DocumentoPort {

    @Override
    public ResultadoDocumento consultar(String documento) {
        return ResultadoDocumento.de(ResultadoDocumento.Estado.DESACTIVADO);
    }
}
