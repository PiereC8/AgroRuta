package pe.agroruta.domain.model;

/**
 * Lo que contesta el asistente. {@code datosUsados} son los números que recibió la IA (con los nombres reales), para
 * que el Dueño pueda comprobar cada cifra. {@code simulado}: respuesta de prueba, sin IA real.
 */
public record RespuestaAsistente(String respuesta, String datosUsados, boolean simulado, int preguntasRestantes) {
}
