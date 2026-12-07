package pe.agroruta.domain.port.in;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.Archivo;
import pe.agroruta.domain.model.BoletaSunat;
import pe.agroruta.domain.model.SesionEnlace;

/** Boletas emitidas a mano en SUNAT y registradas en AgroRuta (ver {@link BoletaSunat}). */
public interface BoletaSunatUseCase {

    BoletaSunat registrar(Long idPago, String serie, Integer numero, LocalDate fechaEmision, byte[] pdf,
                          String usuarioRegistro);

    List<BoletaSunat> listar();

    Optional<BoletaSunat> dePago(Long idPago);

    Archivo pdfDePago(Long idPago);

    /** La boleta del pedido de un enlace de comprador, si el negocio ya la registró. */
    Optional<BoletaSunat> delComprador(SesionEnlace sesion);

    Archivo pdfDelComprador(SesionEnlace sesion);
}
