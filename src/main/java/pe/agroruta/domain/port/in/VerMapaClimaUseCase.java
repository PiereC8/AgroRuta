package pe.agroruta.domain.port.in;

/*
 * CLIMA. PUERTO DE ENTRADA: lo llama ClimaController (pantalla «Clima y vías»). Lo cumple ClimaEnvioService.
 */

import pe.agroruta.domain.model.MapaClima;

public interface VerMapaClimaUseCase {

    /** Los avisos vigentes con sus zonas y los envíos activos del negocio. Si el clima falla, igual da los envíos. */
    MapaClima mapa();
}
