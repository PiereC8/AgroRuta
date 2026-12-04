package pe.agroruta.domain.model;

/**
 * Qué se puede hacer con el documento de un comprador.
 *
 * @param autorizado    la persona aceptó que se consulten sus datos (Ley 29733)
 * @param sinVerificar  guardar aunque RENIEC o SUNAT no tengan el documento o SUNAT lo observe
 * @param medio         cómo dio o retiró la autorización (para la constancia)
 * @param registradoPor el usuario que la registra (para la constancia)
 */
public record PermisoVerificacion(boolean autorizado, boolean sinVerificar, MedioConsentimiento medio,
                                  String registradoPor) {

    public static final PermisoVerificacion NINGUNO = new PermisoVerificacion(false, false);

    public PermisoVerificacion(boolean autorizado, boolean sinVerificar) {
        this(autorizado, sinVerificar, null, null);
    }

    /** Un DNI o el RUC de una persona son datos personales; el RUC de una empresa (empieza en 20) no. */
    public static boolean haceFaltaPermiso(String documento) {
        return documento != null && !(documento.length() == 11 && documento.startsWith("20"));
    }

    public boolean permiteConsultar(String documento) {
        return documento != null && (autorizado || !haceFaltaPermiso(documento));
    }
}
