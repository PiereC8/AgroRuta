package pe.agroruta.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.CredencialHuella;

/** Los equipos con huella del negocio en curso (el que fija el contexto de la petición). */
public interface CredencialHuellaRepositoryPort {

    CredencialHuella guardar(CredencialHuella credencial);

    List<CredencialHuella> listar();

    List<CredencialHuella> deUsuario(Long idUsuario);

    Optional<CredencialHuella> buscarPorIdCredencial(String idCredencial);

    void registrarUso(Long idHuella, long contadorFirmas, Instant ahora);

    /** Devuelve false si no existía. */
    boolean quitar(Long idHuella);
}
