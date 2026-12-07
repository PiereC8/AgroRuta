package pe.agroruta.domain.port.in;

import pe.agroruta.domain.model.BorradorLote;

/*
 * IA. PUERTO DE ENTRADA: lo llama AsistenteController (POST /api/asistente/lote). Lo cumple InterpretarLoteService.
 */

/** Registro por voz o texto libre: entiende la frase y devuelve un borrador del lote; no guarda nada. */
public interface InterpretarLoteUseCase {

    int MAXIMO_TEXTO = 300;

    /** {@code usuario} (negocio y usuario) es para el tope diario de consultas a la IA. */
    BorradorLote interpretar(String usuario, String texto);
}
