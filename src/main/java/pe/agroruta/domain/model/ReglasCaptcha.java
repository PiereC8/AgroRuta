package pe.agroruta.domain.model;

import java.time.Duration;

/**
 * Captcha «Desliza la pieza»: una vista aérea de parcelas con un hueco y una pieza recortada de ese hueco. La persona
 * desliza la pieza de izquierda a derecha hasta que encaje. Funciones puras, sin estado.
 */
public final class ReglasCaptcha {

    /** Tamaño de la imagen, en píxeles. */
    public static final int ANCHO = 300;
    public static final int ALTO = 150;
    /** Lado del cuadrado de la pieza, sin contar las salientes redondas. */
    public static final int LADO_PIEZA = 40;
    /** Lo que sobresalen las salientes de la pieza (arriba y a la derecha). */
    public static final int SALIENTE = 8;
    /** Ancho y alto del recuadro que ocupa la pieza completa. */
    public static final int CAJA_PIEZA = LADO_PIEZA + SALIENTE;
    /** Píxeles de error que se aceptan al encajar: al azar se acierta menos de 1 de cada 20. */
    public static final int TOLERANCIA = 4;
    /** El hueco nunca queda pegado a la izquierda, donde empieza la pieza. */
    public static final int HUECO_MINIMO = 90;
    public static final int HUECO_MAXIMO = ANCHO - CAJA_PIEZA - 8;
    public static final Duration VIGENCIA = Duration.ofMinutes(3);
    /** Lo que dura el pase de una pieza bien encajada, para pulsar «Entrar» o «Enviar enlace». */
    public static final Duration VIGENCIA_PASE = Duration.ofMinutes(3);

    public static final String INCORRECTO = "La pieza no encaja en el hueco. Deslízala hasta que calce y vuelve a "
            + "intentarlo.";
    public static final String VENCIDO = "La verificación venció. Resuelve la nueva pieza.";
    public static final String SIN_VERIFICAR = "Completa la verificación de seguridad para continuar.";

    private ReglasCaptcha() {
    }

    public static boolean encaja(int posicionPieza, int posicionHueco) {
        return Math.abs(posicionPieza - posicionHueco) <= TOLERANCIA;
    }
}
