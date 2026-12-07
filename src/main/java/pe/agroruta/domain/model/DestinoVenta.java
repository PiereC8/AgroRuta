package pe.agroruta.domain.model;

// RFF-04: destino de venta (mercado o ciudad). esLocal = no paga flete.
public record DestinoVenta(Long idDestinoVenta, String nombreDestino, String ciudadDestino, boolean esLocal,
                           boolean destinoActivo) {

    public DestinoVenta {
        if (nombreDestino == null || nombreDestino.strip().length() < 2 || nombreDestino.strip().length() > 80) {
            throw new DominioException("El nombre del destino es obligatorio y tiene de 2 a 80 caracteres");
        }
        // Un solo espacio entre palabras: "Mercado  Lima" es el mismo destino que "Mercado Lima" (nombre único).
        nombreDestino = nombreDestino.strip().replaceAll("\\s+", " ");
        if (ciudadDestino == null || ciudadDestino.strip().length() < 2 || ciudadDestino.strip().length() > 80) {
            throw new DominioException("La ciudad del destino es obligatoria y tiene de 2 a 80 caracteres");
        }
        ciudadDestino = ciudadDestino.strip().replaceAll("\\s+", " ");
    }

    public static DestinoVenta nuevo(String nombreDestino, String ciudadDestino, boolean esLocal) {
        return new DestinoVenta(null, nombreDestino, ciudadDestino, esLocal, true);
    }

    public DestinoVenta conId(Long nuevoIdDestinoVenta) {
        return new DestinoVenta(nuevoIdDestinoVenta, nombreDestino, ciudadDestino, esLocal, destinoActivo);
    }
}
