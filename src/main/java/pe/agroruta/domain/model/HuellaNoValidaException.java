package pe.agroruta.domain.model;

/**
 * La huella no sirvió para entrar: firma que no cuadra, desafío vencido o equipo no registrado. Responde 401 con un
 * solo mensaje, que no dice si la cuenta existe.
 */
public class HuellaNoValidaException extends CredencialesInvalidasException {

    public static final String MENSAJE = "No pudimos comprobar tu huella. Vuelve a intentarlo o entra con tu "
            + "contraseña.";

    public HuellaNoValidaException() {
        super(MENSAJE);
    }
}
