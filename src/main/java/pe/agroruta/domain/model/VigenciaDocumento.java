package pe.agroruta.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

// Integración (2): lo último que se supo del SOAT de un vehículo o de la licencia de un conductor.
// Se guarda con la fecha de la revisión: si el proveedor falla, se usa esto y se dice de cuándo es.
// La fecha de vencimiento se compara con HOY, no con el día de la revisión: un SOAT que vence entre dos
// revisiones igual bloquea el despacho.
public record VigenciaDocumento(Tipo tipo, Long idRegistro, String detalle, LocalDate vence, String estado,
                                boolean simulado, Instant revisadoEn) {

    public enum Tipo { SOAT, LICENCIA }

    public enum Situacion { VIGENTE, POR_VENCER, VENCIDO, NO_ENCONTRADO }

    public static final String NO_ENCONTRADO = "NO ENCONTRADO";
    public static final int DIAS_DE_AVISO = 15;
    /** La revisión automática consulta cada documento como mucho una vez en este tiempo (pedido del usuario). */
    public static final Duration REPASO = Duration.ofDays(30);

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public VigenciaDocumento {
        if (tipo == null || idRegistro == null || revisadoEn == null) {
            throw new DominioException("La revisión necesita tipo, registro y fecha");
        }
        estado = estado == null || estado.isBlank() ? null : estado.strip().toUpperCase();
    }

    /** Lo que se guarda cuando el proveedor responde que no tiene ese SOAT o esa licencia. */
    public static VigenciaDocumento noEncontrado(Tipo tipo, Long idRegistro, boolean simulado, Instant ahora) {
        return new VigenciaDocumento(tipo, idRegistro, null, null, NO_ENCONTRADO, simulado, ahora);
    }

    public Situacion situacion(LocalDate hoy) {
        if (NO_ENCONTRADO.equals(estado)) {
            return Situacion.NO_ENCONTRADO;
        }
        if ((vence != null && vence.isBefore(hoy)) || estadoInvalida()) {
            return Situacion.VENCIDO;
        }
        if (vence != null && !vence.isAfter(hoy.plusDays(DIAS_DE_AVISO))) {
            return Situacion.POR_VENCER;
        }
        return Situacion.VIGENTE;
    }

    /**
     * ¿Toca gastar una consulta en la revisión automática? Cada SOAT cuesta varios créditos de json.pe, así que cada
     * documento se consulta como mucho una vez al mes. Si está vigente y su fecha está lejos, ni eso: la fecha guardada
     * basta y, cuando se acerque, pasa sola a «por vencer». El botón «Revisar» de la pantalla siempre consulta.
     */
    public boolean tocaRevisar(LocalDate hoy, Instant ahora) {
        if (situacion(hoy) == Situacion.VIGENTE && vence != null) {
            return false;
        }
        return !revisadoEn.isAfter(ahora.minus(REPASO));
    }

    private static final java.util.regex.Pattern ESTADO_INVALIDO =
            java.util.regex.Pattern.compile("VENCID|ANULAD|SUSPENDID|CANCELAD|CADUC|INHABILIT|RETENID");

    /** VENCIDO, ANULADO, SUSPENDIDO, CANCELADO...: cualquier estado que diga que ya no sirve. */
    private boolean estadoInvalida() {
        return estado != null && ESTADO_INVALIDO.matcher(estado).find();
    }

    public String nombre() {
        return tipo == Tipo.SOAT ? "El SOAT" : "La licencia";
    }

    public String mensaje(LocalDate hoy) {
        String fecha = vence == null ? "" : vence.format(DIA);
        return switch (situacion(hoy)) {
            case NO_ENCONTRADO -> nombre() + " no aparece en la consulta.";
            case VENCIDO -> vence != null && vence.isBefore(hoy)
                    ? nombre() + " venció el " + fecha + "."
                    : nombre() + " figura como " + estado + ".";
            case POR_VENCER -> nombre() + " vence el " + fecha + ".";
            case VIGENTE -> nombre() + " está vigente" + (vence == null ? "." : " hasta el " + fecha + ".");
        };
    }
}
