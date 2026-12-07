package pe.agroruta.domain.model;

/*
 * CLIMA. QUÉ ES: todos los avisos vigentes de SENAMHI con sus zonas (lo que se pinta en el mapa).
 */

import java.util.List;

/** Los avisos vigentes con sus zonas. El estado dice si se pudo saber (nunca se toma «sin datos» como «todo libre»). */
public record PanoramaClima(ClimaRuta.Estado estado, boolean datosCompletos, List<ZonaClima> zonas) {

    public PanoramaClima {
        zonas = zonas == null ? List.of() : List.copyOf(zonas);
    }

    public static PanoramaClima desactivado() {
        return new PanoramaClima(ClimaRuta.Estado.DESACTIVADO, false, List.of());
    }

    public static PanoramaClima sinDatos() {
        return new PanoramaClima(ClimaRuta.Estado.SIN_DATOS, false, List.of());
    }

    public static PanoramaClima de(boolean datosCompletos, List<ZonaClima> zonas) {
        return new PanoramaClima(zonas.isEmpty() ? ClimaRuta.Estado.SIN_AVISOS : ClimaRuta.Estado.CON_AVISOS,
                datosCompletos, zonas);
    }

    /** El nivel más alto de las zonas que tocan esos puntos (0 si ninguna). */
    public int nivelEn(List<Coordenada> puntos) {
        int maximo = 0;
        for (ZonaClima zona : zonas) {
            if (zona.nivel() > maximo && puntos.stream().anyMatch(zona::contiene)) {
                maximo = zona.nivel();
            }
        }
        return maximo;
    }
}
