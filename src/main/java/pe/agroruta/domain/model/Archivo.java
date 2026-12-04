package pe.agroruta.domain.model;

/** Un archivo listo para descargar. */
public record Archivo(String nombre, String tipoContenido, byte[] contenido) {

    // Un record compara los arreglos por referencia; aquí se compara el contenido.
    @Override
    public boolean equals(Object otro) {
        return otro instanceof Archivo a && java.util.Objects.equals(nombre, a.nombre)
                && java.util.Objects.equals(tipoContenido, a.tipoContenido)
                && java.util.Arrays.equals(contenido, a.contenido);
    }

    @Override
    public int hashCode() {
        return 31 * java.util.Objects.hash(nombre, tipoContenido) + java.util.Arrays.hashCode(contenido);
    }

    @Override
    public String toString() {
        return "Archivo[" + nombre + ", " + tipoContenido + ", " + (contenido == null ? 0 : contenido.length) + " bytes]";
    }
}
