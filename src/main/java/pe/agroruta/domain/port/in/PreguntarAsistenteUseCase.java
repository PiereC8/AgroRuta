package pe.agroruta.domain.port.in;

import pe.agroruta.domain.model.RespuestaAsistente;

/** RF del asistente: el Dueño pregunta en palabras y recibe la respuesta con los datos de sus reportes. */
public interface PreguntarAsistenteUseCase {

    /** {@code usuario} identifica a quien pregunta (negocio y usuario) para el tope diario. */
    RespuestaAsistente preguntar(String usuario, String pregunta);
}
