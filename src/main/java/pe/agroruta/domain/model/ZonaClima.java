package pe.agroruta.domain.model;

/*
 * CLIMA. QUÉ ES: un aviso de SENAMHI con las zonas que cubre, para pintarlo en el mapa de la pantalla «Clima y vías».
 */

import java.time.LocalDate;
import java.util.List;

/**
 * Aviso de SENAMHI con su zona.
 *
 * @param anillos cada polígono de la zona (solo su borde exterior), como lista de puntos
 */
public record ZonaClima(int nivel, String color, String titulo, String descripcion, String recomendacion,
                        LocalDate emitido, boolean desactualizado, String fuente, List<List<Coordenada>> anillos) {

    public ZonaClima {
        anillos = anillos == null ? List.of() : anillos.stream().map(List::copyOf).toList();
    }

    /** Si el punto cae dentro de alguno de los polígonos (prueba del rayo: cuenta cuántos bordes cruza). */
    public boolean contiene(Coordenada punto) {
        for (List<Coordenada> anillo : anillos) {
            if (dentro(anillo, punto)) {
                return true;
            }
        }
        return false;
    }

    private static boolean dentro(List<Coordenada> anillo, Coordenada p) {
        boolean dentro = false;
        for (int i = 0, j = anillo.size() - 1; i < anillo.size(); j = i++) {
            Coordenada a = anillo.get(i);
            Coordenada b = anillo.get(j);
            boolean cruza = (a.latitud() > p.latitud()) != (b.latitud() > p.latitud())
                    && p.longitud() < (b.longitud() - a.longitud()) * (p.latitud() - a.latitud())
                    / (b.latitud() - a.latitud()) + a.longitud();
            if (cruza) {
                dentro = !dentro;
            }
        }
        return dentro;
    }
}
