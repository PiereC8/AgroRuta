package pe.agroruta.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/*
 * IA (registro por voz o texto libre). Lo que se entendió de una frase como «300 kilos de papa de la chacra Los Andes,
 * cosechada ayer». Es solo un borrador: llena el formulario de «Registrar lote» y la persona lo revisa y lo guarda.
 * Un campo que no se entendió va en null.
 */
public record BorradorLote(String productoLote, BigDecimal cantidadKg, LocalDate fechaCosecha, String chacraOrigen,
                           boolean conIa) {

    public boolean completo() {
        return productoLote != null && cantidadKg != null && fechaCosecha != null && chacraOrigen != null;
    }

    /** Toma de {@code otro} solo lo que aquí falta. */
    public BorradorLote completarCon(BorradorLote otro, boolean usoIa) {
        return new BorradorLote(productoLote != null ? productoLote : otro.productoLote,
                cantidadKg != null ? cantidadKg : otro.cantidadKg,
                fechaCosecha != null ? fechaCosecha : otro.fechaCosecha,
                chacraOrigen != null ? chacraOrigen : otro.chacraOrigen, conIa || usoIa);
    }
}
