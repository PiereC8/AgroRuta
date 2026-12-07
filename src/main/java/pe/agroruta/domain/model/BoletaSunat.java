package pe.agroruta.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Boleta que el negocio emitió a mano en SUNAT (SEE-SOL o la app Emprender) y registró en AgroRuta para un pago
 * aprobado. Sirve a quien no puede emitir desde el sistema (por ejemplo, en el Nuevo RUS no hay certificado digital
 * gratis). El PDF se guarda aparte: aquí solo van los datos.
 */
public record BoletaSunat(Long idBoletaSunat, Long idPago, String serie, int numero, LocalDate fechaEmision,
                          String usuarioRegistro, Instant fechaRegistro) {

    /** Una boleta en PDF de SUNAT pesa unas decenas de KB; 2 MB deja margen sin cargar la base. */
    public static final int TAMANO_MAXIMO_PDF = 2 * 1024 * 1024;

    private static final Pattern FORMATO_SERIE = Pattern.compile("^[A-Z0-9]{4}$");
    private static final int NUMERO_MAXIMO = 99_999_999;

    public static BoletaSunat registrar(Long idPago, String serie, Integer numero, LocalDate fechaEmision,
                                        byte[] pdf, String usuarioRegistro, Instant ahora, LocalDate hoy) {
        String serieLimpia = serie == null ? "" : serie.strip().toUpperCase(Locale.ROOT);
        if (!FORMATO_SERIE.matcher(serieLimpia).matches()) {
            throw new DominioException("La serie tiene 4 letras o números, como EB01");
        }
        if (numero == null || numero < 1 || numero > NUMERO_MAXIMO) {
            throw new DominioException("El número de la boleta va de 1 a " + NUMERO_MAXIMO);
        }
        if (fechaEmision == null) {
            throw new DominioException("Falta la fecha de emisión de la boleta");
        }
        if (fechaEmision.isAfter(hoy)) {
            throw new DominioException("La fecha de emisión no puede ser futura");
        }
        validarPdf(pdf);
        return new BoletaSunat(null, idPago, serieLimpia, numero, fechaEmision, usuarioRegistro, ahora);
    }

    /** Un PDF de verdad empieza con «%PDF»; así no se guarda otra cosa con otro nombre. */
    private static void validarPdf(byte[] pdf) {
        if (pdf == null || pdf.length == 0) {
            throw new DominioException("Adjunta el PDF de la boleta que te dio SUNAT");
        }
        if (pdf.length > TAMANO_MAXIMO_PDF) {
            throw new DominioException("El PDF pesa más de 2 MB");
        }
        if (pdf.length < 4 || pdf[0] != '%' || pdf[1] != 'P' || pdf[2] != 'D' || pdf[3] != 'F') {
            throw new DominioException("El archivo no es un PDF");
        }
    }

    public String numeroCompleto() {
        return serie + "-" + numero;
    }

    public BoletaSunat conId(Long nuevoId) {
        return new BoletaSunat(nuevoId, idPago, serie, numero, fechaEmision, usuarioRegistro, fechaRegistro);
    }
}
