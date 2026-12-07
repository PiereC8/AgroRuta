package pe.agroruta.domain.model;

import java.time.Duration;

/**
 * Captcha «Gira el camión»: el camión está al centro y la bandera del destino en el borde. La persona gira el camión
 * de 30 en 30 grados hasta que mire a la bandera. Funciones puras, sin estado.
 */
public final class ReglasCaptcha {

    /** Doce direcciones, como las horas del reloj: al azar se acierta 1 de cada 12. */
    public static final int POSICIONES = 12;
    public static final int GRADOS_POR_PASO = 360 / POSICIONES;
    public static final Duration VIGENCIA = Duration.ofMinutes(3);

    public static final String INCORRECTO = "El camión no apunta a la bandera. Gíralo hasta que mire hacia ella "
            + "y vuelve a intentarlo.";

    private ReglasCaptcha() {
    }

    /** Lleva cualquier número de pasos (también negativos) a una de las 12 posiciones. */
    public static int normalizar(int posicion) {
        return Math.floorMod(posicion, POSICIONES);
    }

    public static boolean apunta(int posicionCamion, int posicionBandera) {
        return normalizar(posicionCamion) == normalizar(posicionBandera);
    }
}
