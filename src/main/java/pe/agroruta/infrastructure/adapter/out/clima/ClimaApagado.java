package pe.agroruta.infrastructure.adapter.out.clima;

import java.util.List;

import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.PanoramaClima;
import pe.agroruta.domain.port.out.ClimaPort;

/** Sin servicio de clima configurado: no llama a nadie. */
public class ClimaApagado implements ClimaPort {

    @Override
    public ClimaRuta evaluar(List<Coordenada> camino) {
        return ClimaRuta.desactivado();
    }

    @Override
    public boolean activo() {
        return false;
    }

    @Override
    public PanoramaClima panorama() {
        return PanoramaClima.desactivado();
    }
}
