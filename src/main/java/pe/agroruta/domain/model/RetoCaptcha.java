package pe.agroruta.domain.model;

import java.time.Instant;

/**
 * Un reto del captcha. La posición de la bandera nunca sale del servidor como número: solo va dibujada en la imagen.
 *
 * @param posicionBandera de 0 a 11, en el sentido del reloj desde arriba
 */
public record RetoCaptcha(String idReto, int posicionBandera, Instant vence) {

    public boolean resueltoCon(Integer posicionCamion, Instant ahora) {
        return posicionCamion != null && ahora.isBefore(vence)
                && ReglasCaptcha.apunta(posicionCamion, posicionBandera);
    }
}
