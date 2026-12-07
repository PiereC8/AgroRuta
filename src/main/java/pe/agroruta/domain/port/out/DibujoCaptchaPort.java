package pe.agroruta.domain.port.out;

/** Dibuja el captcha: una vista aérea de parcelas con el hueco de la pieza y la pieza recortada. */
public interface DibujoCaptchaPort {

    /**
     * @param x esquina izquierda del hueco, en píxeles
     * @param y esquina de arriba del hueco, en píxeles
     */
    Dibujo dibujar(int x, int y);

    /** Imágenes PNG en base64 (sin el prefijo «data:»). */
    record Dibujo(String fondo, String pieza) {
    }
}
