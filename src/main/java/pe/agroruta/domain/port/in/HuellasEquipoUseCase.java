package pe.agroruta.domain.port.in;

import java.util.List;

import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaRegistro;

/**
 * El Dueño, desde Equipo, registra el equipo (laptop o celular) con el que una persona entrará usando su huella,
 * ve los equipos registrados y quita los que ya no sirven.
 */
public interface HuellasEquipoUseCase {

    /** Primer paso: el desafío y los datos que el navegador pasa a Windows Hello. */
    OpcionesRegistro opcionesRegistro(String identificadorNegocio, Long idUsuario);

    /** Segundo paso: revisa la respuesta del equipo y guarda su llave pública. */
    CredencialHuella registrar(String identificadorNegocio, String idDesafio, String nombreEquipo,
                               RespuestaRegistro respuesta);

    List<CredencialHuella> listar();

    void quitar(Long idHuella);

    /**
     * @param idUsuarioHuella identificador opaco de la persona para el equipo (base64url), sin datos personales
     * @param excluir         equipos que la persona ya registró, para no registrarlos dos veces
     */
    record OpcionesRegistro(String idDesafio, String desafio, String dominio, String idUsuarioHuella,
                            String nombreUsuario, List<String> excluir) {
    }
}
