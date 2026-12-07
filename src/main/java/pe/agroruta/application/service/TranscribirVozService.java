package pe.agroruta.application.service;

/*
 * IA: DICTADO POR VOZ SIN RECONOCIMIENTO EN EL NAVEGADOR. Brave y Firefox no pasan la voz a texto, así que la página
 * graba unos segundos y los manda aquí. PASO 1: se revisa el tamaño. PASO 2: tope diario por persona (cada grabación
 * es una consulta pagada). PASO 3: la IA (en integraciones) devuelve el texto, que se recorta al largo del registro.
 */

import java.time.Clock;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.port.in.InterpretarLoteUseCase;
import pe.agroruta.domain.port.in.TranscribirVozUseCase;
import pe.agroruta.domain.port.out.AsistenteIaPort;

public class TranscribirVozService implements TranscribirVozUseCase {

    private final AsistenteIaPort ia;
    private final InterpretarLoteService.CupoDiario cupo;

    public TranscribirVozService(AsistenteIaPort ia, Clock reloj, int maximoPorDia) {
        this.ia = ia;
        this.cupo = new InterpretarLoteService.CupoDiario(reloj, maximoPorDia, "Llegaste al límite de dictados por "
                + "voz de hoy. Escríbelo");
    }

    @Override
    public String transcribir(String usuario, byte[] audio, String tipo) {
        if (audio == null || audio.length == 0) {
            throw new DominioException("No se grabó nada. Inténtalo otra vez");
        }
        if (audio.length > MAXIMO_BYTES) {
            throw new DominioException("La grabación es muy larga. Di solo el producto, los kilos, la chacra y la fecha");
        }
        cupo.reservar(usuario);
        String texto = ia.transcribir(audio, tipo);
        String limpio = texto == null ? "" : texto.strip().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) {
            throw new DominioException("No se entendió lo que dijiste. Inténtalo otra vez o escríbelo");
        }
        return limpio.length() > InterpretarLoteUseCase.MAXIMO_TEXTO
                ? limpio.substring(0, InterpretarLoteUseCase.MAXIMO_TEXTO).strip()
                : limpio;
    }
}
