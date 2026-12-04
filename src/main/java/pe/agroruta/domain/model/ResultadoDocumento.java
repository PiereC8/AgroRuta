package pe.agroruta.domain.model;

import java.util.List;

/** Qué dice RENIEC o SUNAT de un documento, a través del servicio de integraciones. */
public record ResultadoDocumento(Estado estado, String nombre, String estadoSunat, String condicionSunat,
                                 String ciudad, boolean simulado, Representante representante, List<Local> locales) {

    public enum Estado {
        ENCONTRADO,
        NO_ENCONTRADO,
        /** El servicio no respondió: no se sabe. */
        NO_DISPONIBLE,
        /** No hay un servicio conectado. */
        DESACTIVADO
    }

    /** Quien firma por la empresa según SUNAT. */
    public record Representante(String nombre, String cargo) {
    }

    /** Un local que la empresa declaró a SUNAT. */
    public record Local(String tipo, String direccion, String distrito, String provincia, String departamento) {
    }

    public ResultadoDocumento {
        locales = locales == null ? List.of() : List.copyOf(locales);
    }

    public ResultadoDocumento(Estado estado, String nombre, String estadoSunat, String condicionSunat, String ciudad,
                              boolean simulado) {
        this(estado, nombre, estadoSunat, condicionSunat, ciudad, simulado, null, List.of());
    }

    public static ResultadoDocumento de(Estado estado) {
        return new ResultadoDocumento(estado, null, null, null, null, false);
    }

    /** Solo un dato real del padrón sirve para dar por verificado a un comprador. */
    public boolean verifica() {
        return estado == Estado.ENCONTRADO && !simulado;
    }

    /**
     * Si SUNAT tiene el RUC como no ACTIVO o no HABIDO, explica por qué conviene no venderle a crédito ni facturarle.
     * Sin estado (DNI, o el padrón no lo dio) no hay nada que observar.
     */
    public String observacionSunat() {
        if (estado != Estado.ENCONTRADO || estadoSunat == null) {
            return null;
        }
        boolean activo = "ACTIVO".equalsIgnoreCase(estadoSunat.strip());
        boolean habido = condicionSunat == null || "HABIDO".equalsIgnoreCase(condicionSunat.strip());
        if (activo && habido) {
            return null;
        }
        return "SUNAT tiene ese RUC como " + estadoSunat + (condicionSunat == null ? "" : " y " + condicionSunat)
                + ": no conviene facturarle ni darle crédito hasta que lo regularice";
    }

    /** null si no se escribió nombre o el padrón no lo dio. */
    public Boolean nombreCoincide(String nombreEscrito) {
        if (estado != Estado.ENCONTRADO || nombre == null || nombreEscrito == null || nombreEscrito.isBlank()) {
            return null;
        }
        return ComparadorNombres.coincide(nombreEscrito, nombre);
    }

    /** null si no hay locales para comparar. */
    public Boolean tieneLocalEn(String ciudad) {
        if (locales.isEmpty() || ciudad == null || ciudad.isBlank()) {
            return null;
        }
        return locales.stream().anyMatch(l -> ComparadorNombres.mismoLugar(ciudad, l.distrito())
                || ComparadorNombres.mismoLugar(ciudad, l.provincia())
                || ComparadorNombres.mismoLugar(ciudad, l.departamento()));
    }
}
