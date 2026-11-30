package pe.agroruta.infrastructure.adapter.out.persistence;

import java.util.function.Supplier;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.agroruta.domain.port.out.TransaccionPort;

public class TransaccionSpringAdapter implements TransaccionPort {

    private final TransactionTemplate plantilla;

    public TransaccionSpringAdapter(PlatformTransactionManager transacciones) {
        this.plantilla = new TransactionTemplate(transacciones);
    }

    @Override
    public <T> T ejecutar(Supplier<T> accion) {
        return plantilla.execute(estado -> accion.get());
    }
}
