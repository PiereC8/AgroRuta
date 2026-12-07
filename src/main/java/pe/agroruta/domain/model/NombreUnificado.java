package pe.agroruta.domain.model;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;

// RFF-05: un mismo producto o chacra se guarda siempre con el mismo nombre ("palta" y "Palta" son el mismo).
// Cómo: limpio() quita espacios de más y pone la primera letra en mayúscula; unificar() usa el nombre que
// ya existe si solo cambia en mayúsculas, tildes o espacios.
public final class NombreUnificado {

    private NombreUnificado() {
    }

    /** Sin espacios al inicio ni al final, un solo espacio entre palabras y la primera letra en mayúscula. */
    public static String limpio(String nombre) {
        if (nombre == null) {
            return null;
        }
        String juntado = nombre.strip().replaceAll("\\s+", " ");
        if (juntado.isEmpty()) {
            return juntado;
        }
        return juntado.substring(0, 1).toUpperCase(Locale.ROOT) + juntado.substring(1);
    }

    /** Forma de comparar dos nombres: sin mayúsculas, sin tildes y con un solo espacio entre palabras. */
    public static String clave(String nombre) {
        if (nombre == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(nombre.strip().replaceAll("\\s+", " "), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinTildes.toLowerCase(Locale.ROOT);
    }

    /** El nombre registrado que coincide con el escrito, o el escrito ya limpio si es un producto nuevo. */
    public static String unificar(String escrito, Collection<String> registrados) {
        String clave = clave(escrito);
        if (!clave.isEmpty()) {
            for (String registrado : registrados) {
                if (clave(registrado).equals(clave)) {
                    return registrado;
                }
            }
        }
        return limpio(escrito);
    }
}
