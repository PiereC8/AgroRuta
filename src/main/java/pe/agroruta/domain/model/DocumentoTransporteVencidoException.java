package pe.agroruta.domain.model;

// Integración (2): no se despacha con el SOAT del vehículo o la licencia del conductor vencidos.
public class DocumentoTransporteVencidoException extends ConflictoDominioException {

    public DocumentoTransporteVencidoException(String mensaje) {
        super(mensaje);
    }
}
