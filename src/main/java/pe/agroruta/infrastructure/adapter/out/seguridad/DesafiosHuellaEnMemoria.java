package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.time.Instant;
import java.util.Optional;

import pe.agroruta.domain.model.DesafioHuella;
import pe.agroruta.domain.port.out.DesafioHuellaPort;

/** Desafíos de huella en memoria: duran 5 minutos y se usan una sola vez. */
public class DesafiosHuellaEnMemoria implements DesafioHuellaPort {

    static final int MAXIMO = AlmacenTemporal.MAXIMO;

    private final AlmacenTemporal<DesafioHuella> desafios =
            new AlmacenTemporal<>(DesafioHuella::idDesafio, DesafioHuella::vence);

    @Override
    public void guardar(DesafioHuella desafio, Instant ahora) {
        desafios.guardar(desafio, ahora);
    }

    @Override
    public Optional<DesafioHuella> tomar(String idDesafio) {
        return desafios.tomar(idDesafio);
    }
}
