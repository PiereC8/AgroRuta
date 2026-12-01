package pe.agroruta.domain.model;

/**
 * Qué se puede hacer con el documento de un comprador.
 *
 * @param autorizado   la persona aceptó que se consulten sus datos (Ley 29733)
 * @param sinVerificar guardar aunque RENIEC o SUNAT no tengan el documento
 */
public record PermisoVerificacion(boolean autorizado, boolean sinVerificar) {

    public static final PermisoVerificacion NINGUNO = new PermisoVerificacion(false, false);

    /** Un DNI o el RUC de una persona son datos personales; el RUC de una empresa (empieza en 20) no. */
    public static boolean haceFaltaPermiso(String documento) {
        return documento != null && !(documento.length() == 11 && documento.startsWith("20"));
    }

    public boolean permiteConsultar(String documento) {
        return documento != null && (autorizado || !haceFaltaPermiso(documento));
    }
}
