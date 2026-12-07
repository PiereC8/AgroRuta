package pe.agroruta.domain.port.out;

import java.util.List;

import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.PanoramaClima;

/** Pregunta qué avisos de clima cruza un camino. Solo salen coordenadas, ningún dato del negocio. */
public interface ClimaPort {

    /** Lanza ServicioExternoNoDisponibleException si el servicio no responde. */
    ClimaRuta evaluar(List<Coordenada> camino);

    /** Falso si no hay servicio de clima configurado. */
    boolean activo();

    /** Todos los avisos vigentes con sus zonas, para el mapa. Lanza ServicioExternoNoDisponibleException si falla. */
    PanoramaClima panorama();
}
