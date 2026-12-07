package pe.agroruta.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/*
 * IA («Hoy conviene vender»). Los lotes que conviene mover hoy y a qué destino. El orden y los números los calcula el
 * sistema (cotizador: precio esperado menos flete); la IA solo los explica en palabras.
 */
public record RecomendacionVenta(List<Sugerencia> sugerencias, String explicacion, boolean simulado,
                                 Instant generado) {

    /** {@code dias}: días desde la cosecha; {@code urgente}: lleva una semana o más y puede perder calidad. */
    public record Sugerencia(Long idLote, String producto, BigDecimal kgDisponibles, long dias, boolean urgente,
                             String destino, Dinero precioPorKg, Dinero fletePorKg, Dinero gananciaNeta,
                             String segundoDestino, Dinero gananciaSegundo) {
    }
}
