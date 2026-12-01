package pe.agroruta.infrastructure.adapter.out.cache;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.ResultadoDocumento.Estado;
import pe.agroruta.domain.port.out.DocumentoPort;
import pe.agroruta.infrastructure.config.TenantContext;

/**
 * Decorator: recuerda unos minutos lo consultado (buscar y luego guardar gasta una sola consulta) y limita cuántas
 * hace cada negocio al día, porque cada una se paga y son datos personales.
 */
public class DocumentoPortConMemoria implements DocumentoPort {

    private record Cuenta(LocalDate dia, int total) {
    }

    private final DocumentoPort siguiente;
    private final MemoriaConExpiracion memoria;
    private final int maximoDiario;
    private final Clock reloj;
    private final Map<String, Cuenta> cuentas = new ConcurrentHashMap<>();

    public DocumentoPortConMemoria(DocumentoPort siguiente, MemoriaConExpiracion memoria, int maximoDiario,
                                   Clock reloj) {
        this.siguiente = siguiente;
        this.memoria = memoria;
        this.maximoDiario = maximoDiario;
        this.reloj = reloj;
    }

    @Override
    public ResultadoDocumento consultar(String documento) {
        String negocio = TenantContext.actual().orElse("");
        var recordado = memoria.<ResultadoDocumento>buscar(negocio, documento);
        if (recordado.isPresent()) {
            return recordado.get();
        }
        LocalDate hoy = LocalDate.now(reloj);
        Cuenta cuenta = cuentas.merge(negocio, new Cuenta(hoy, 1), (previa, nueva) -> previa.dia().equals(hoy)
                ? new Cuenta(hoy, previa.total() + 1) : nueva);
        if (cuenta.total() > maximoDiario) {
            return ResultadoDocumento.de(Estado.NO_DISPONIBLE);
        }
        ResultadoDocumento resultado = siguiente.consultar(documento);
        if (resultado.estado() == Estado.ENCONTRADO || resultado.estado() == Estado.NO_ENCONTRADO) {
            memoria.guardar(negocio, documento, resultado);
        }
        return resultado;
    }
}
