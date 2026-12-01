package pe.agroruta.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.Envio;

public interface EnvioRepositoryPort {

    Envio guardarNuevo(Envio envio);

    void actualizar(Envio envio);

    /** Guarda por qué se canceló el envío (null si no se indicó). */
    void guardarMotivoCancelacion(Long idEnvio, String motivo);

    Optional<Envio> buscarPorId(Long idEnvio);

    List<Envio> listar(int pagina, int tamano);

    /** Programados o en ruta cuya salida (o programación, si no salió) es de esa fecha en adelante. */
    List<Envio> listarActivosDesde(Instant desde);

    /** ¿Algún envío de ese lote va en ruta? Con eso se calcula el estado del lote. */
    boolean existeEnRutaDeLote(Long idLote);

    /** Un vehículo está ocupado mientras tenga un envío programado o en ruta. */
    boolean existeActivoDeVehiculo(Long idVehiculo);
}
