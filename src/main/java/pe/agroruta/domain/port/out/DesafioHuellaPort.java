package pe.agroruta.domain.port.out;

import java.time.Instant;
import java.util.Optional;

import pe.agroruta.domain.model.DesafioHuella;

/** Guarda los desafíos de huella por unos minutos. Cada uno se entrega una sola vez. */
public interface DesafioHuellaPort {

    void guardar(DesafioHuella desafio, Instant ahora);

    /** Lo devuelve y lo borra: un desafío no se puede usar dos veces. */
    Optional<DesafioHuella> tomar(String idDesafio);
}
