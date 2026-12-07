package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.time.Instant;
import java.util.Optional;

import pe.agroruta.domain.model.RetoCaptcha;
import pe.agroruta.domain.port.out.RetoCaptchaPort;

/** Retos del captcha en memoria: duran 3 minutos y se usan una sola vez. */
public class RetosCaptchaEnMemoria implements RetoCaptchaPort {

    private final AlmacenTemporal<RetoCaptcha> retos = new AlmacenTemporal<>(RetoCaptcha::idReto, RetoCaptcha::vence);

    @Override
    public void guardar(RetoCaptcha reto, Instant ahora) {
        retos.guardar(reto, ahora);
    }

    @Override
    public Optional<RetoCaptcha> tomar(String idReto) {
        return retos.tomar(idReto);
    }
}
