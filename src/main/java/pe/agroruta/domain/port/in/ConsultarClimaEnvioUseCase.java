package pe.agroruta.domain.port.in;

import pe.agroruta.domain.model.ClimaEnvio;

public interface ConsultarClimaEnvioUseCase {

    /** El clima de un envío programado o en ruta. Si el servicio no responde, el estado es SIN_DATOS. */
    ClimaEnvio consultar(Long idEnvio);
}
