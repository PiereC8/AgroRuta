package pe.agroruta.domain.port.in;

/**
 * Captcha «Gira el camión» del login y de «Recuperar contraseña»: frena a los programas que prueban claves.
 */
public interface CaptchaUseCase {

    Reto nuevo();

    /** Gasta el reto; si el camión no apunta a la bandera o el reto venció, lanza DominioException. */
    void comprobar(String idReto, Integer posicionCamion);

    /**
     * @param imagen          PNG en base64 con el campo y la bandera
     * @param posicionInicial hacia dónde mira el camión al empezar (nunca hacia la bandera)
     */
    record Reto(String idReto, String imagen, int posicionInicial, int posiciones) {
    }
}
