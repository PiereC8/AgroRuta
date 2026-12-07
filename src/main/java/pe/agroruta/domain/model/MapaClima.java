package pe.agroruta.domain.model;

import java.util.List;

/** Lo que muestra la pantalla «Clima y vías»: los avisos de SENAMHI y los envíos activos del negocio. */
public record MapaClima(PanoramaClima clima, List<EnvioEnMapa> envios) {

    public MapaClima {
        envios = envios == null ? List.of() : List.copyOf(envios);
    }
}
