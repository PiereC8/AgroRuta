package pe.agroruta.domain.port.out;

import java.util.List;

// RFF-05: nombres ya usados en campos que se escriben a mano, para no guardar el mismo dos veces escrito distinto.
@FunctionalInterface
public interface NombresRegistradosPort {

    /** Campos de texto libre que se unifican. */
    enum Campo {
        /** Productos de los lotes y de los precios de destinos. */
        PRODUCTO,
        /** Chacras de origen de los lotes. */
        CHACRA
    }

    /** Nombres sin repetir, en orden alfabético. */
    List<String> registrados(Campo campo);
}
