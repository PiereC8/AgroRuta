package pe.agroruta.domain.port.in;

/*
 * IA. PUERTO DE ENTRADA: lo llama AsistenteController (POST /api/asistente/voz). Lo cumple TranscribirVozService.
 */

/**
 * Registro por voz en navegadores que no pasan la voz a texto (Brave, Firefox): la página graba y aquí se pasa a
 * texto con la IA. Devuelve solo el texto; la persona lo revisa y después pulsa «Entender». No se guarda el audio.
 */
public interface TranscribirVozUseCase {

    /** Un minuto de voz comprimida pesa bastante menos. */
    int MAXIMO_BYTES = 600_000;

    /** {@code usuario} (negocio y usuario) es para el tope diario. */
    String transcribir(String usuario, byte[] audio, String tipo);
}
