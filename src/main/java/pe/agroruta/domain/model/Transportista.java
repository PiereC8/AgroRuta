package pe.agroruta.domain.model;

import java.time.Instant;
import java.util.regex.Pattern;

// RFF-04: transportista (el conductor); su teléfono se usa para mandarle el enlace por WhatsApp.
// Su DNI es opcional: sirve para revisar su licencia de conducir y, si él lo autoriza, se comprueba en RENIEC.
// dniVerificadoEn: cuándo RENIEC confirmó el DNI (null: sin verificar). autorizacionDatosEn: cuándo autorizó (Ley 29733).
public record Transportista(Long idTransportista, String nombreTransportista, String telefonoTransportista,
                            boolean transportistaActivo, String dniTransportista, Instant dniVerificadoEn,
                            Instant autorizacionDatosEn) {

    private static final Pattern FORMATO_TELEFONO = Pattern.compile("^[0-9+() -]{6,20}$");
    private static final Pattern FORMATO_DNI = Pattern.compile("^\\d{8}$");

    public Transportista {
        if (nombreTransportista == null || nombreTransportista.strip().length() < 2
                || nombreTransportista.strip().length() > 120) {
            throw new DominioException("El nombre del transportista es obligatorio y tiene de 2 a 120 caracteres");
        }
        nombreTransportista = nombreTransportista.strip();
        telefonoTransportista = telefonoTransportista == null || telefonoTransportista.isBlank() ? null
                : telefonoTransportista.strip();
        if (telefonoTransportista != null && !FORMATO_TELEFONO.matcher(telefonoTransportista).matches()) {
            throw new DominioException("El teléfono solo admite números, espacios, +, paréntesis y guion (6 a 20)");
        }
        dniTransportista = dniTransportista == null || dniTransportista.isBlank() ? null : dniTransportista.strip();
        if (dniTransportista != null && !FORMATO_DNI.matcher(dniTransportista).matches()) {
            throw new DominioException("El DNI del conductor tiene 8 dígitos");
        }
    }

    public Transportista(Long idTransportista, String nombreTransportista, String telefonoTransportista,
                         boolean transportistaActivo) {
        this(idTransportista, nombreTransportista, telefonoTransportista, transportistaActivo, null);
    }

    public Transportista(Long idTransportista, String nombreTransportista, String telefonoTransportista,
                         boolean transportistaActivo, String dniTransportista) {
        this(idTransportista, nombreTransportista, telefonoTransportista, transportistaActivo, dniTransportista,
                null, null);
    }

    public static Transportista nuevo(String nombreTransportista, String telefonoTransportista) {
        return nuevo(nombreTransportista, telefonoTransportista, null);
    }

    public static Transportista nuevo(String nombreTransportista, String telefonoTransportista,
                                      String dniTransportista) {
        return new Transportista(null, nombreTransportista, telefonoTransportista, true, dniTransportista);
    }

    public Transportista conId(Long nuevoIdTransportista) {
        return new Transportista(nuevoIdTransportista, nombreTransportista, telefonoTransportista,
                transportistaActivo, dniTransportista, dniVerificadoEn, autorizacionDatosEn);
    }

    /** Con el nombre oficial de RENIEC y la fecha en que se comprobó. */
    public Transportista verificado(String nombreOficial, Instant cuando) {
        String nombre = nombreOficial.length() > 120 ? nombreOficial.substring(0, 120) : nombreOficial;
        return new Transportista(idTransportista, nombre, telefonoTransportista, transportistaActivo,
                dniTransportista, cuando, autorizacionDatosEn);
    }

    /** null: no autorizó o retiró su autorización. */
    public Transportista conAutorizacion(Instant cuando) {
        return new Transportista(idTransportista, nombreTransportista, telefonoTransportista, transportistaActivo,
                dniTransportista, dniVerificadoEn, cuando);
    }
}
