package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import pe.agroruta.domain.model.DesafioHuella;
import pe.agroruta.domain.port.out.DesafioHuellaPort;

/**
 * Desafíos de huella en memoria: duran 5 minutos y la aplicación corre en un solo servidor. Si el servidor se
 * reinicia en medio, la persona solo tiene que volver a intentarlo.
 */
public class DesafiosHuellaEnMemoria implements DesafioHuellaPort {

    /** Tope para que nadie llene la memoria pidiendo desafíos sin usarlos. */
    static final int MAXIMO = 10_000;

    private final Map<String, DesafioHuella> desafios = new ConcurrentHashMap<>();

    @Override
    public void guardar(DesafioHuella desafio, Instant ahora) {
        if (desafios.size() >= MAXIMO) {
            desafios.values().removeIf(d -> !ahora.isBefore(d.vence()));
        }
        if (desafios.size() >= MAXIMO) {
            throw new IllegalStateException("Demasiados desafíos de huella pendientes");
        }
        desafios.put(desafio.idDesafio(), desafio);
    }

    @Override
    public Optional<DesafioHuella> tomar(String idDesafio) {
        return idDesafio == null ? Optional.empty() : Optional.ofNullable(desafios.remove(idDesafio));
    }
}
