package pe.agroruta.domain.model;

/**
 * Lo que contesta el asistente. {@code datosUsados} son los números que recibió la IA (con los nombres reales), para
 * que se pueda comprobar cada cifra. {@code simulado}: respuesta de prueba, sin IA real. {@code fueraDeAlcance}: la
 * pregunta no era del negocio (o pedía dinero siendo Operador) y la respuesta es el mensaje formal fijo.
 */
public record RespuestaAsistente(String respuesta, String datosUsados, boolean simulado, int preguntasRestantes,
                                 boolean fueraDeAlcance) {
}
