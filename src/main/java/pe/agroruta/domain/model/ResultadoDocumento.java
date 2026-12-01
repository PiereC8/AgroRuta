package pe.agroruta.domain.model;

/** Qué dice RENIEC o SUNAT de un documento, a través del servicio de integraciones. */
public record ResultadoDocumento(Estado estado, String nombre, String estadoSunat, String condicionSunat,
                                 String ciudad, boolean simulado) {

    public enum Estado {
        ENCONTRADO,
        NO_ENCONTRADO,
        /** El servicio no respondió: no se sabe. */
        NO_DISPONIBLE,
        /** No hay un servicio conectado. */
        DESACTIVADO
    }

    public static ResultadoDocumento de(Estado estado) {
        return new ResultadoDocumento(estado, null, null, null, null, false);
    }

    /** Solo un dato real del padrón sirve para dar por verificado a un comprador. */
    public boolean verifica() {
        return estado == Estado.ENCONTRADO && !simulado;
    }
}
