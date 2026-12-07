package pe.agroruta.domain.port.out;

/** Dibuja el campo del captcha con la bandera en una de las 12 posiciones y algunos árboles que despistan. */
public interface DibujoCaptchaPort {

    /** Imagen PNG en base64 (sin el prefijo «data:»). */
    String dibujar(int posicionBandera);
}
