package pe.agroruta.domain.model;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/*
 * DNI/RUC. QUÉ ES: compara el nombre que escribió el usuario con el oficial, sin fijarse en tildes, mayúsculas, el
 * orden de las palabras ni en «S.A.C.», «E.I.R.L.» y parecidos. Ejemplo: «José Pérez» coincide con
 * «PEREZ QUISPE JOSE»; «Juan Pérez» no.
 */
public final class ComparadorNombres {

    /** Palabras que no ayudan a distinguir a nadie. */
    private static final Set<String> VACIAS = Set.of("SAC", "SA", "SAA", "EIRL", "SRL", "SCRL", "SOCIEDAD", "ANONIMA",
            "CERRADA", "EMPRESA", "INDIVIDUAL", "DE", "DEL", "LA", "LAS", "LOS", "EL", "Y", "E");

    private ComparadorNombres() {
    }

    /** Coincide si cada palabra que se escribió está en el nombre oficial. */
    public static boolean coincide(String escrito, String oficial) {
        Set<String> palabrasEscritas = palabras(escrito);
        Set<String> palabrasOficiales = palabras(oficial);
        return !palabrasEscritas.isEmpty() && palabrasOficiales.containsAll(palabrasEscritas);
    }

    /** «Tacna» y «TACNA» son el mismo lugar; también «Lurín» y «LURIN». */
    public static boolean mismoLugar(String a, String b) {
        return a != null && b != null && !limpio(a).isBlank() && limpio(a).equals(limpio(b));
    }

    private static Set<String> palabras(String texto) {
        return Arrays.stream(limpio(texto).split(" "))
                .filter(p -> !p.isBlank() && !VACIAS.contains(p))
                .collect(Collectors.toSet());
    }

    private static String limpio(String texto) {
        if (texto == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        // Los puntos se quitan juntando las letras («S.A.C.» queda «SAC»); el resto de signos separa palabras.
        return sinTildes.toUpperCase(Locale.ROOT).replace(".", "").replaceAll("[^A-Z0-9Ñ]+", " ").strip()
                .replaceAll(" +", " ");
    }
}
