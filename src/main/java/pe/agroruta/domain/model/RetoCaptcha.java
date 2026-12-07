package pe.agroruta.domain.model;

import java.time.Instant;

/**
 * Un reto del captcha. La posición del hueco nunca sale del servidor como número: solo va dibujada en la imagen.
 *
 * @param posicionHueco píxeles desde el borde izquierdo de la imagen hasta el hueco
 */
public record RetoCaptcha(String idReto, int posicionHueco, Instant vence) {

    public boolean resueltoCon(Integer posicionPieza, Instant ahora) {
        return posicionPieza != null && ahora.isBefore(vence) && ReglasCaptcha.encaja(posicionPieza, posicionHueco);
    }
}
