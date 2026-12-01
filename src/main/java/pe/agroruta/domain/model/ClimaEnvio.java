package pe.agroruta.domain.model;

/** El clima de un envío y sobre qué parte del viaje se pudo revisar. */
public record ClimaEnvio(Long idEnvio, Alcance alcance, ClimaRuta clima) {

    public enum Alcance {
        /** El camino por carretera que le falta al vehículo. */
        RUTA("El camino que falta", "cruza"),
        /** Sin servicio de rutas: se revisa la línea recta hasta el destino. */
        LINEA_RECTA("El camino que falta (aproximado, en línea recta)", "cruza"),
        /** Aún no hay ruta (el conductor no compartió su ubicación): solo se revisa el destino. */
        DESTINO("El destino", "está en"),
        /** El destino no tiene ubicación en el mapa: no hay nada que revisar. */
        SIN_UBICACION("", "");

        private final String sujeto;
        private final String verbo;

        Alcance(String sujeto, String verbo) {
            this.sujeto = sujeto;
            this.verbo = verbo;
        }
    }

    public String mensaje() {
        if (alcance == Alcance.SIN_UBICACION) {
            return "El destino no tiene ubicación en el mapa: no se puede revisar el clima.";
        }
        int total = clima.avisos().size();
        return switch (clima.estado()) {
            case CON_AVISOS -> alcance.sujeto + " " + alcance.verbo + " " + total
                    + (total == 1 ? " zona" : " zonas") + " con aviso de SENAMHI."
                    + (clima.datosCompletos() ? "" : " Falta información de alguna fuente: puede haber más.");
            case SIN_AVISOS -> alcance.sujeto + " no " + alcance.verbo + " zonas con aviso de SENAMHI.";
            case SIN_DATOS -> "Ahora no hay datos del clima: no se puede asegurar que el camino esté libre.";
            case DESACTIVADO -> "El servicio de clima no está conectado.";
        };
    }
}
