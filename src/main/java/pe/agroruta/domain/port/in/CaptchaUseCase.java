package pe.agroruta.domain.port.in;

/**
 * Captcha «Desliza la pieza» del login y de «Recuperar contraseña»: frena a los programas que prueban claves.
 * Primero se pide un reto; al soltar la pieza se verifica y, si encaja, se recibe un pase para el formulario.
 */
public interface CaptchaUseCase {

    Reto nuevo();

    /** Gasta el reto. Si la pieza encaja, entrega el pase; si no o si venció, lanza DominioException. */
    Pase verificar(String idReto, Integer posicionPieza);

    /** Gasta el pase; si falta, es falso, ya se usó o venció, lanza DominioException. */
    void comprobar(String pase);

    /**
     * @param fondo     PNG en base64 con las parcelas y el hueco
     * @param pieza     PNG en base64 de la pieza recortada (cuadrada, de lado {@code ladoPieza})
     * @param alturaPieza a qué altura va la pieza: solo se mueve de izquierda a derecha
     */
    record Reto(String idReto, String fondo, String pieza, int alturaPieza, int ancho, int alto, int ladoPieza) {
    }

    /** @param segundos cuánto le queda al pase, para que la página pida otro reto antes de que venza */
    record Pase(String pase, long segundos) {
    }
}
