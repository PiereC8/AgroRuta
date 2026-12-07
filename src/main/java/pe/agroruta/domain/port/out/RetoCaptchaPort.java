package pe.agroruta.domain.port.out;

import java.time.Instant;
import java.util.Optional;

import pe.agroruta.domain.model.RetoCaptcha;

/** Guarda los retos del captcha por unos minutos. Cada uno se entrega una sola vez. */
public interface RetoCaptchaPort {

    void guardar(RetoCaptcha reto, Instant ahora);

    /** Lo devuelve y lo borra: un reto no sirve para dos intentos. */
    Optional<RetoCaptcha> tomar(String idReto);
}
