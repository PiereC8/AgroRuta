package pe.agroruta.domain.model;

import java.time.Instant;

/**
 * Constancia de que la pieza encajó: sirve para un solo «Entrar» o «Enviar enlace» y vence a los pocos minutos.
 */
public record PaseCaptcha(String idPase, Instant vence) {

    public boolean vigente(Instant ahora) {
        return ahora.isBefore(vence);
    }
}
