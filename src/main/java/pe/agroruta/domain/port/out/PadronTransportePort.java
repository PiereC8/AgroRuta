package pe.agroruta.domain.port.out;

import java.time.LocalDate;
import java.util.Optional;

// Integración (2): dónde se consulta el SOAT de una placa y la licencia de un DNI (agroruta-integraciones).
public interface PadronTransportePort {

    record Datos(String detalle, LocalDate vence, String estado, boolean simulado) {
    }

    /** Vacío si el proveedor no lo tiene. @throws ServicioExternoNoDisponibleException si no responde */
    Optional<Datos> soat(String placa);

    /** Vacío si el proveedor no lo tiene. @throws ServicioExternoNoDisponibleException si no responde */
    Optional<Datos> licencia(String dni);

    /** Si los datos que entrega son de prueba (inventados). */
    boolean simulado();
}
