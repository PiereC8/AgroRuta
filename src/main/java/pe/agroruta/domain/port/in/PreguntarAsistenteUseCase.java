package pe.agroruta.domain.port.in;

import pe.agroruta.domain.model.RespuestaAsistente;
import pe.agroruta.domain.model.Rol;

/** Asistente: el Dueño o el Operador preguntan en palabras y reciben la respuesta con los datos del negocio. */
public interface PreguntarAsistenteUseCase {

    /**
     * {@code usuario} identifica a quien pregunta (negocio y usuario) para el tope diario. Con {@code rol} OPERADOR la
     * IA no recibe ningún monto de dinero.
     */
    RespuestaAsistente preguntar(String usuario, Rol rol, String pregunta);
}
