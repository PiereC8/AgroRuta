package pe.agroruta.domain.model;

/** Qué le pasa a la vía, con el texto que ve la gente. */
public enum TipoVia {
    BLOQUEO("Vía bloqueada"),
    HUAICO("Huaico o derrumbe"),
    ACCIDENTE("Accidente"),
    OBRAS("Obras en la vía"),
    OTRO("Otro problema");

    private final String etiqueta;

    TipoVia(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }
}
