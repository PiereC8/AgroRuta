package pe.agroruta.domain.port.out;

import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.BoletaSunat;

public interface BoletaSunatRepositoryPort {

    BoletaSunat guardar(BoletaSunat boleta, byte[] pdf);

    Optional<BoletaSunat> buscarPorPago(Long idPago);

    boolean existeNumero(String serie, int numero);

    Optional<byte[]> pdfDePago(Long idPago);

    /** Todas, sin el PDF: para marcar en la lista de pagos cuáles ya tienen boleta. */
    List<BoletaSunat> listar();
}
