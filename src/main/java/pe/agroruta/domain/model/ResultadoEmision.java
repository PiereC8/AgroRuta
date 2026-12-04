package pe.agroruta.domain.model;

/**
 * Lo que respondió SUNAT (o el proveedor) al emitir. Cuando la app firma y envía directo a SUNAT también trae el valor
 * resumen (hash de la firma, va impreso en el PDF), el XML firmado y la constancia (CDR): el emisor debe guardarlos.
 */
public record ResultadoEmision(EstadoComprobante estado, String enlacePdf, String enlaceXml, String mensajeSunat,
                               String valorResumen, String xmlFirmado, String cdrXml) {

    public ResultadoEmision(EstadoComprobante estado, String enlacePdf, String enlaceXml, String mensajeSunat) {
        this(estado, enlacePdf, enlaceXml, mensajeSunat, null, null, null);
    }
}
