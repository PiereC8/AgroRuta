package pe.agroruta.domain.port.in;

import java.util.List;

import pe.agroruta.domain.model.Comprador;
import pe.agroruta.domain.model.ConstanciaConsentimiento;
import pe.agroruta.domain.model.PermisoVerificacion;
import pe.agroruta.domain.model.ResultadoDocumento;
import pe.agroruta.domain.model.TipoComprador;

public interface AdministrarCompradoresUseCase {

    Comprador registrar(String nombreComprador, TipoComprador tipoComprador, String documentoComprador,
                        String telefonoComprador, String ciudadComprador, String correoComprador,
                        PermisoVerificacion permiso);

    default Comprador registrar(String nombreComprador, TipoComprador tipoComprador, String documentoComprador,
                                String telefonoComprador, String ciudadComprador, String correoComprador) {
        return registrar(nombreComprador, tipoComprador, documentoComprador, telefonoComprador, ciudadComprador,
                correoComprador, PermisoVerificacion.NINGUNO);
    }

    default Comprador registrar(String nombreComprador, TipoComprador tipoComprador, String documentoComprador,
                                String telefonoComprador, String ciudadComprador) {
        return registrar(nombreComprador, tipoComprador, documentoComprador, telefonoComprador, ciudadComprador, null);
    }

    /** Corrige los datos de un comprador (por ejemplo, agregarle el DNI o RUC para poder cobrarle). */
    Comprador actualizar(Long idComprador, String nombreComprador, TipoComprador tipoComprador,
                         String documentoComprador, String telefonoComprador, String ciudadComprador,
                         String correoComprador, PermisoVerificacion permiso);

    default Comprador actualizar(Long idComprador, String nombreComprador, TipoComprador tipoComprador,
                                 String documentoComprador, String telefonoComprador, String ciudadComprador,
                                 String correoComprador) {
        return actualizar(idComprador, nombreComprador, tipoComprador, documentoComprador, telefonoComprador,
                ciudadComprador, correoComprador, PermisoVerificacion.NINGUNO);
    }

    default Comprador actualizar(Long idComprador, String nombreComprador, TipoComprador tipoComprador,
                                 String documentoComprador, String telefonoComprador, String ciudadComprador) {
        return actualizar(idComprador, nombreComprador, tipoComprador, documentoComprador, telefonoComprador,
                ciudadComprador, null);
    }

    /** Lo que dice el padrón, para llenar el formulario antes de guardar. */
    ResultadoDocumento consultarDocumento(String documento, boolean autorizado);

    /** Las constancias de autorización del comprador, de la más nueva a la más vieja. */
    List<ConstanciaConsentimiento> constancias(Long idComprador);

    List<Comprador> listar();
}
