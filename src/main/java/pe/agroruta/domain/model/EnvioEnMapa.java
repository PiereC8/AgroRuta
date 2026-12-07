package pe.agroruta.domain.model;

/*
 * CLIMA Y VÍAS. QUÉ ES: un envío activo como se ve en el mapa: a dónde va, por dónde (si ya hay camino),
 * dónde está ahora y el peor aviso de SENAMHI que toca.
 */

import java.util.List;

/**
 * Envío programado o en ruta en el mapa.
 *
 * @param camino     el camino que falta (vacío si aún no hay ruta)
 * @param posicion   la última posición del vehículo (null si no compartió su ubicación)
 * @param nivelClima el mayor nivel de aviso que toca el camino o el destino (0 si ninguno)
 */
public record EnvioEnMapa(Long idEnvio, EstadoEnvio estadoEnvio, String nombreDestino, Coordenada destino,
                          Coordenada posicion, List<Coordenada> camino, int nivelClima) {

    public EnvioEnMapa {
        camino = camino == null ? List.of() : List.copyOf(camino);
    }
}
