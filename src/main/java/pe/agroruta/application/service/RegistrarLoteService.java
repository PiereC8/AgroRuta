package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import pe.agroruta.domain.model.EventoLote;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.NombreUnificado;
import pe.agroruta.domain.model.TipoEventoLote;
import pe.agroruta.domain.port.in.RegistrarLoteUseCase;
import pe.agroruta.domain.port.out.LoteRepositoryPort;
import pe.agroruta.domain.port.out.NombresRegistradosPort;
import pe.agroruta.domain.port.out.NombresRegistradosPort.Campo;

// RFF-05: registra un lote de cosecha.
// Cómo: si el producto o la chacra ya existen escritos de otra forma (palta / Palta) se usa ese nombre; Lote.nuevo
// valida y se guarda junto con el primer evento de su historial.
public class RegistrarLoteService implements RegistrarLoteUseCase {

    private final LoteRepositoryPort lotes;
    private final NombresRegistradosPort nombres;
    private final Clock reloj;

    public RegistrarLoteService(LoteRepositoryPort lotes, NombresRegistradosPort nombres, Clock reloj) {
        this.lotes = lotes;
        this.nombres = nombres;
        this.reloj = reloj;
    }

    @Override
    public Lote registrar(Comando comando) {
        Instant ahora = reloj.instant();
        Lote lote = Lote.nuevo(NombreUnificado.unificar(comando.productoLote(), nombres.registrados(Campo.PRODUCTO)),
                comando.cantidadKg(), comando.fechaCosecha(),
                NombreUnificado.unificar(comando.chacraOrigen(), nombres.registrados(Campo.CHACRA)),
                comando.usuarioRegistro(), ahora, LocalDate.now(reloj));
        EventoLote evento = new EventoLote(TipoEventoLote.REGISTRO,
                "Lote registrado: " + lote.cantidadKg().toPlainString() + " kg de " + lote.productoLote()
                        + " de " + lote.chacraOrigen(),
                lote.usuarioRegistro(), ahora);
        return lotes.guardarNuevo(lote, evento);
    }
}
