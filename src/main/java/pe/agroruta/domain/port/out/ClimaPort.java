package pe.agroruta.domain.port.out;

import java.util.List;

import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.Coordenada;

/** Pregunta qué avisos de clima cruza un camino. Solo salen coordenadas, ningún dato del negocio. */
public interface ClimaPort {

    /** Lanza ServicioExternoNoDisponibleException si el servicio no responde. */
    ClimaRuta evaluar(List<Coordenada> camino);

    /** Falso si no hay servicio de clima configurado. */
    boolean activo();
}
