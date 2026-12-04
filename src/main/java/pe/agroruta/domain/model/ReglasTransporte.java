package pe.agroruta.domain.model;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// Integración (2): antes de despachar se miran el SOAT del vehículo y la licencia de su conductor.
// Solo bloquea lo que se SABE vencido. Sin datos (nunca se revisó o no aparece) no bloquea: la fuente
// no es oficial y podría no tener el registro.
public final class ReglasTransporte {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withZone(ZoneId.of("America/Lima"));

    private ReglasTransporte() {
    }

    public static void verificarDespacho(Vehiculo vehiculo, Optional<VigenciaDocumento> soat,
                                         Optional<VigenciaDocumento> licencia, LocalDate hoy) {
        List<String> problemas = new ArrayList<>();
        soat.filter(v -> v.situacion(hoy) == VigenciaDocumento.Situacion.VENCIDO)
                .ifPresent(v -> problemas.add(problema(v.mensaje(hoy), v)));
        licencia.filter(v -> v.situacion(hoy) == VigenciaDocumento.Situacion.VENCIDO)
                .ifPresent(v -> problemas.add(problema(
                        v.mensaje(hoy).replaceFirst("^La licencia", "La licencia del conductor"), v)));
        if (!problemas.isEmpty()) {
            throw new DocumentoTransporteVencidoException("No se puede despachar en el vehículo "
                    + vehiculo.placaVehiculo() + ": " + String.join(" ", problemas)
                    + " Cuando esté renovado, vuelve a revisarlo en Transporte.");
        }
    }

    /** «El SOAT venció el 30/11/2026 (revisado el 02/12/2026).» */
    private static String problema(String mensaje, VigenciaDocumento v) {
        String sinPunto = mensaje.endsWith(".") ? mensaje.substring(0, mensaje.length() - 1) : mensaje;
        return sinPunto + " (revisado el " + DIA.format(v.revisadoEn()) + ").";
    }
}
