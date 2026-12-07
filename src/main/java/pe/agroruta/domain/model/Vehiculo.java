package pe.agroruta.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

// RFF-04: vehículo de un transportista con placa y capacidad en kg.
// verificarCapacidad lo usa el despacho (RFF-08) para no cargar más de lo que aguanta.
public record Vehiculo(Long idVehiculo, Long idTransportista, String placaVehiculo, BigDecimal capacidadKg,
                       boolean vehiculoActivo) {

    public static final BigDecimal CAPACIDAD_MAXIMA_KG = new BigDecimal("100000");

    private static final Pattern FORMATO_PLACA = Pattern.compile("^[A-Z0-9]{3}-[A-Z0-9]{3,4}$");

    public Vehiculo {
        if (idTransportista == null) {
            throw new DominioException("El vehículo necesita un transportista");
        }
        if (placaVehiculo == null) {
            throw new DominioException("La placa es obligatoria");
        }
        placaVehiculo = normalizarPlaca(placaVehiculo);
        if (!FORMATO_PLACA.matcher(placaVehiculo).matches()) {
            throw new DominioException("La placa debe tener el formato ABC-123");
        }
        if (capacidadKg == null || capacidadKg.signum() <= 0 || capacidadKg.compareTo(CAPACIDAD_MAXIMA_KG) > 0) {
            throw new DominioException("La capacidad va de más de 0 a " + CAPACIDAD_MAXIMA_KG.toPlainString() + " kg");
        }
        if (capacidadKg.stripTrailingZeros().scale() > 3) {
            throw new DominioException("La capacidad admite hasta 3 decimales");
        }
        capacidadKg = capacidadKg.setScale(3, RoundingMode.UNNECESSARY);
    }

    public static Vehiculo nuevo(Long idTransportista, String placaVehiculo, BigDecimal capacidadKg) {
        return new Vehiculo(null, idTransportista, placaVehiculo, capacidadKg, true);
    }

    public void verificarCapacidad(BigDecimal cargaKg) {
        if (cargaKg.compareTo(capacidadKg) > 0) {
            throw new DominioException("El pedido pesa " + cargaKg.toPlainString() + " kg y el vehículo "
                    + placaVehiculo + " carga hasta " + capacidadKg.toPlainString() + " kg");
        }
    }

    public Vehiculo conId(Long nuevoIdVehiculo) {
        return new Vehiculo(nuevoIdVehiculo, idTransportista, placaVehiculo, capacidadKg, vehiculoActivo);
    }

    /**
     * La placa como se guarda: en mayúsculas y con guion después del tercer carácter ("abc123", "ABC 123" y
     * "ABC-123" son la misma). Así la placa única no deja registrar dos veces el mismo vehículo.
     */
    public static String normalizarPlaca(String placa) {
        String junta = placa.strip().toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "");
        return junta.length() > 3 ? junta.substring(0, 3) + "-" + junta.substring(3) : junta;
    }
}
