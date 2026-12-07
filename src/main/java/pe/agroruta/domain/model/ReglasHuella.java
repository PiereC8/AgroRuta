package pe.agroruta.domain.model;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/** Reglas para entrar con huella (WebAuthn). Funciones puras, sin estado. */
public final class ReglasHuella {

    /** Tiempo para poner el dedo después de pedir el desafío. */
    public static final Duration VIGENCIA = Duration.ofMinutes(5);
    /** Equipos por persona: alcanza para laptop, celular y uno de repuesto. */
    public static final int MAXIMO_POR_USUARIO = 5;
    public static final int LARGO_NOMBRE_EQUIPO = 60;
    public static final String NOMBRE_POR_DEFECTO = "Este equipo";

    public static final String DEMASIADOS_EQUIPOS = "Esta persona ya tiene " + MAXIMO_POR_USUARIO
            + " equipos con huella. Quita uno antes de registrar otro.";
    public static final String DESAFIO_VENCIDO = "Pasó mucho tiempo antes de poner el dedo. Vuelve a intentarlo.";
    public static final String SIN_HUELLAS = "Esta cuenta no tiene una huella registrada en este equipo. Entra con "
            + "tu contraseña; el Dueño puede registrarla en Equipo.";

    private ReglasHuella() {
    }

    /** Nombre corto para reconocer el equipo en la lista; si viene vacío, uno genérico. */
    public static String nombreEquipo(String nombre) {
        String limpio = nombre == null ? "" : nombre.strip().replaceAll("\\s++", " ");
        if (limpio.isEmpty()) {
            return NOMBRE_POR_DEFECTO;
        }
        return limpio.length() > LARGO_NOMBRE_EQUIPO ? limpio.substring(0, LARGO_NOMBRE_EQUIPO) : limpio;
    }

    /** Identificador opaco de la persona para el equipo (WebAuthn «user handle»): sin nombre ni correo. */
    public static String identificadorPersona(Long idUsuario) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("agroruta-" + idUsuario).getBytes(StandardCharsets.UTF_8));
    }

    /** Solo las cuentas de un negocio entran con huella; el administrador de la plataforma no. */
    public static boolean aplicaA(String identificadorNegocio) {
        return identificadorNegocio != null && !identificadorNegocio.isBlank();
    }
}
