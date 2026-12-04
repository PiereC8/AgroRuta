package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.Envio;
import pe.agroruta.domain.model.EstadoPedido;
import pe.agroruta.domain.model.EventoLote;
import pe.agroruta.domain.model.Lote;
import pe.agroruta.domain.model.LoteNoEncontradoException;
import pe.agroruta.domain.model.ReglasLote;
import pe.agroruta.domain.model.ReglasTransporte;
import pe.agroruta.domain.model.Paginacion;
import pe.agroruta.domain.model.Pedido;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.TipoEventoLote;
import pe.agroruta.domain.model.Vehiculo;
import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.port.in.DespacharEnvioUseCase;
import pe.agroruta.domain.port.out.EnvioRepositoryPort;
import pe.agroruta.domain.port.out.LoteRepositoryPort;
import pe.agroruta.domain.port.out.PedidoRepositoryPort;
import pe.agroruta.domain.port.out.TransaccionPort;
import pe.agroruta.domain.port.out.TransporteRepositoryPort;
import pe.agroruta.domain.port.out.VigenciaTransportePort;

// RFF-08: despachar un pedido y sacarlo en ruta.
// Cómo: revisa vehículo libre, con capacidad y con SOAT y licencia no vencidos (integración 2), crea el envío
// y actualiza pedido y lote en una transacción.
public class DespacharEnvioService implements DespacharEnvioUseCase {

    private final PedidoRepositoryPort pedidos;
    private final LoteRepositoryPort lotes;
    private final TransporteRepositoryPort transporte;
    private final EnvioRepositoryPort envios;
    private final TransaccionPort transaccion;
    private final VigenciaTransportePort vigencias;
    private final Clock reloj;

    public DespacharEnvioService(PedidoRepositoryPort pedidos, LoteRepositoryPort lotes,
                                 TransporteRepositoryPort transporte, EnvioRepositoryPort envios,
                                 TransaccionPort transaccion, Clock reloj) {
        this(pedidos, lotes, transporte, envios, transaccion, SIN_REVISIONES, reloj);
    }

    public DespacharEnvioService(PedidoRepositoryPort pedidos, LoteRepositoryPort lotes,
                                 TransporteRepositoryPort transporte, EnvioRepositoryPort envios,
                                 TransaccionPort transaccion, VigenciaTransportePort vigencias, Clock reloj) {
        this.pedidos = pedidos;
        this.lotes = lotes;
        this.transporte = transporte;
        this.envios = envios;
        this.transaccion = transaccion;
        this.vigencias = vigencias;
        this.reloj = reloj;
    }

    @Override
    public Envio despachar(Long idPedido, Long idVehiculo, String usuario) {
        Pedido pedido = pedidos.buscarPorId(idPedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el pedido " + idPedido));
        Pedido despachado = pedido.despachado();
        Lote lote = lotes.buscarPorId(pedido.idLote())
                .orElseThrow(() -> new LoteNoEncontradoException(pedido.idLote()));
        Vehiculo vehiculo = transporte.buscarVehiculo(idVehiculo)
                .filter(Vehiculo::vehiculoActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el vehículo " + idVehiculo));
        // El vehículo debe aguantar el peso y no tener otro envío en curso.
        vehiculo.verificarCapacidad(pedido.cantidadKg());
        if (envios.existeActivoDeVehiculo(vehiculo.idVehiculo())) {
            throw new ConflictoDominioException("El vehículo " + vehiculo.placaVehiculo() + " ya tiene un envío en curso");
        }
        // Integración (2): no se sale con el SOAT o la licencia del conductor vencidos.
        ReglasTransporte.verificarDespacho(vehiculo,
                vigencias.buscar(VigenciaDocumento.Tipo.SOAT, vehiculo.idVehiculo()),
                vigencias.buscar(VigenciaDocumento.Tipo.LICENCIA, vehiculo.idTransportista()),
                LocalDate.now(reloj));

        Instant ahora = reloj.instant();
        Envio envio = Envio.programar(pedido, vehiculo, usuario, ahora);
        EventoLote evento = new EventoLote(TipoEventoLote.RESERVA,
                "Pedido " + pedido.idPedido() + " (" + pedido.cantidadKg().toPlainString() + " kg) despachado en el "
                        + "vehículo " + vehiculo.placaVehiculo(), usuario, ahora);
        return transaccion.ejecutar(() -> {
            // Todo o nada: envío nuevo, pedido despachado y estado del lote.
            Envio guardado = envios.guardarNuevo(envio);
            pedidos.actualizarEstado(despachado.idPedido(), EstadoPedido.DESPACHADO);
            lotes.actualizarEstado(lote.idLote(), ReglasLote.estadoSegun(lote, pedidos.vigentesDeLote(lote.idLote()),
                    envios.existeEnRutaDeLote(lote.idLote())), evento);
            return guardado;
        });
    }

    @Override
    public Envio iniciarRuta(Long idEnvio, String usuario) {
        Envio envio = obtener(idEnvio);
        Instant ahora = reloj.instant();
        Envio enRuta = envio.iniciarRuta(ahora);
        Lote lote = lotes.buscarPorId(envio.idLote())
                .orElseThrow(() -> new LoteNoEncontradoException(envio.idLote()));
        EventoLote evento = new EventoLote(TipoEventoLote.DESPACHO,
                "El envío " + envio.idEnvio() + " salió en ruta", usuario, ahora);
        transaccion.ejecutar(() -> {
            envios.actualizar(enRuta);
            lotes.actualizarEstado(lote.idLote(), ReglasLote.estadoSegun(lote, pedidos.vigentesDeLote(lote.idLote()),
                    envios.existeEnRutaDeLote(lote.idLote())), evento);
            return enRuta;
        });
        return enRuta;
    }

    @Override
    public List<Envio> listar(int pagina, int tamano) {
        Paginacion.validar(pagina, tamano);
        return envios.listar(pagina, tamano);
    }

    @Override
    public Envio obtener(Long idEnvio) {
        return envios.buscarPorId(idEnvio)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el envío " + idEnvio));
    }

    /** Sin revisiones guardadas no hay nada que bloquear (pruebas y configuraciones antiguas). */
    private static final VigenciaTransportePort SIN_REVISIONES = new VigenciaTransportePort() {
        @Override
        public void guardar(VigenciaDocumento vigencia) {
        }

        @Override
        public Optional<VigenciaDocumento> buscar(VigenciaDocumento.Tipo tipo, Long idRegistro) {
            return Optional.empty();
        }

        @Override
        public Map<Long, VigenciaDocumento> todas(VigenciaDocumento.Tipo tipo) {
            return Map.of();
        }
    };
}
