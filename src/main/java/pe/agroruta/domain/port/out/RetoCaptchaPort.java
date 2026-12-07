package pe.agroruta.domain.port.out;

import java.time.Instant;
import java.util.Optional;

import pe.agroruta.domain.model.PaseCaptcha;
import pe.agroruta.domain.model.RetoCaptcha;

/**
 * Sella los retos y pases del captcha en un texto que viaja al navegador y vuelve. Como el servidor no los guarda,
 * siguen sirviendo aunque se reinicie; solo recuerda los ya usados, para que cada uno sirva una sola vez.
 */
public interface RetoCaptchaPort {

    String sellar(RetoCaptcha reto);

    String sellar(PaseCaptcha pase);

    /** Lo abre y lo da por usado. Vacío si el texto es falso, es de otro tipo o ya se usó. */
    Optional<RetoCaptcha> abrirReto(String sellado, Instant ahora);

    /** Lo abre y lo da por usado. Vacío si el texto es falso, es de otro tipo o ya se usó. */
    Optional<PaseCaptcha> abrirPase(String sellado, Instant ahora);
}
