package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Datos que duran unos minutos y se usan una sola vez (desafíos de huella, retos del captcha). Viven en memoria: la
 * aplicación corre en un solo servidor y, si se reinicia, basta con pedir otro.
 */
class AlmacenTemporal<T> {

    /** Tope para que nadie llene la memoria pidiendo y sin usar. */
    static final int MAXIMO = 10_000;

    private final Map<String, T> datos = new ConcurrentHashMap<>();
    private final Function<T, String> clave;
    private final Function<T, Instant> vence;

    AlmacenTemporal(Function<T, String> clave, Function<T, Instant> vence) {
        this.clave = clave;
        this.vence = vence;
    }

    void guardar(T dato, Instant ahora) {
        hacerLugar(ahora);
        datos.put(clave.apply(dato), dato);
    }

    /** Lo guarda solo si no estaba. Devuelve false si ya estaba (por ejemplo, algo que ya se usó). */
    boolean guardarNuevo(T dato, Instant ahora) {
        hacerLugar(ahora);
        return datos.putIfAbsent(clave.apply(dato), dato) == null;
    }

    private void hacerLugar(Instant ahora) {
        if (datos.size() >= MAXIMO) {
            datos.values().removeIf(d -> !ahora.isBefore(vence.apply(d)));
        }
        if (datos.size() >= MAXIMO) {
            throw new IllegalStateException("Demasiados pendientes en memoria");
        }
    }

    Optional<T> tomar(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(datos.remove(id));
    }
}
