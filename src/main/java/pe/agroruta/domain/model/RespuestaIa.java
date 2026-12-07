package pe.agroruta.domain.model;

/** El texto que devolvió el modelo de IA y si fue una respuesta de prueba. */
public record RespuestaIa(String texto, boolean simulado) {
}
