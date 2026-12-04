package pe.agroruta.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

public record Comprobante(Long idComprobante, Long idPago, TipoComprobante tipoComprobante, String serie,
                          int numero, EstadoComprobante estadoComprobante, String enlacePdf, String enlaceXml,
                          String mensajeSunat, int intentos, Instant proximoIntento, LocalDate fechaEmision,
                          Instant fechaCreacion, String valorResumen, String xmlFirmado, String cdrXml) {

    /*
     * valorResumen: hash de la firma, se imprime en el PDF. xmlFirmado y cdrXml: lo que se envió y lo que respondió
     * SUNAT; el emisor debe conservarlos. Al leer de la base solo se trae valorResumen (los XML son grandes).
     */
    public Comprobante(Long idComprobante, Long idPago, TipoComprobante tipoComprobante, String serie, int numero,
                       EstadoComprobante estadoComprobante, String enlacePdf, String enlaceXml, String mensajeSunat,
                       int intentos, Instant proximoIntento, LocalDate fechaEmision, Instant fechaCreacion) {
        this(idComprobante, idPago, tipoComprobante, serie, numero, estadoComprobante, enlacePdf, enlaceXml,
                mensajeSunat, intentos, proximoIntento, fechaEmision, fechaCreacion, null, null, null);
    }

    public static final Duration ESPERA_ENTRE_INTENTOS = Duration.ofMinutes(5);
    public static final int MAXIMO_INTENTOS_AUTOMATICOS = 50;

    public static Comprobante nuevo(Long idPago, TipoComprobante tipo, String serie, int numero,
                                    LocalDate fechaEmision, Instant ahora) {
        return new Comprobante(null, idPago, tipo, serie, numero, EstadoComprobante.PENDIENTE, null, null, null, 0,
                ahora, fechaEmision, ahora);
    }

    public String numeroCompleto() {
        return serie + "-" + numero;
    }

    public Comprobante conResultado(ResultadoEmision resultado, Instant ahora) {
        if (resultado.estado() == EstadoComprobante.PENDIENTE) {
            return reintentar(resultado.mensajeSunat(), ahora);
        }
        return new Comprobante(idComprobante, idPago, tipoComprobante, serie, numero, resultado.estado(),
                resultado.enlacePdf(), resultado.enlaceXml(), resultado.mensajeSunat(), intentos + 1, null,
                fechaEmision, fechaCreacion,
                resultado.valorResumen() != null ? resultado.valorResumen() : valorResumen,
                resultado.xmlFirmado(), resultado.cdrXml());
    }

    public Comprobante fallido(String motivo, Instant ahora) {
        return reintentar(motivo, ahora);
    }

    public boolean esPendiente() {
        return estadoComprobante == EstadoComprobante.PENDIENTE;
    }

    private Comprobante reintentar(String mensaje, Instant ahora) {
        int nuevosIntentos = intentos + 1;
        Instant proximo = nuevosIntentos >= MAXIMO_INTENTOS_AUTOMATICOS ? null : ahora.plus(ESPERA_ENTRE_INTENTOS);
        return new Comprobante(idComprobante, idPago, tipoComprobante, serie, numero, EstadoComprobante.PENDIENTE,
                enlacePdf, enlaceXml, mensaje, nuevosIntentos, proximo, fechaEmision, fechaCreacion, valorResumen,
                null, null);
    }

    public Comprobante conId(Long nuevoIdComprobante) {
        return new Comprobante(nuevoIdComprobante, idPago, tipoComprobante, serie, numero, estadoComprobante,
                enlacePdf, enlaceXml, mensajeSunat, intentos, proximoIntento, fechaEmision, fechaCreacion,
                valorResumen, xmlFirmado, cdrXml);
    }
}
