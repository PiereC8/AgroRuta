package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.ClimaEnvio;
import pe.agroruta.domain.model.ClimaEnvio.Alcance;
import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.DestinoVenta;
import pe.agroruta.domain.model.Envio;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.HechoDelNegocio.ClimaGraveEnEnvio;
import pe.agroruta.domain.model.Pedido;
import pe.agroruta.domain.model.Posicion;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ServicioExternoNoDisponibleException;
import pe.agroruta.domain.model.TipoAviso;
import pe.agroruta.domain.model.Trayecto;
import pe.agroruta.domain.port.in.ConsultarClimaEnvioUseCase;
import pe.agroruta.domain.port.in.PublicarAvisosUseCase;
import pe.agroruta.domain.port.in.RevisarClimaUseCase;
import pe.agroruta.domain.port.out.ClimaPort;
import pe.agroruta.domain.port.out.DestinoRepositoryPort;
import pe.agroruta.domain.port.out.EnvioRepositoryPort;
import pe.agroruta.domain.port.out.NotificacionRepositoryPort;
import pe.agroruta.domain.port.out.PedidoRepositoryPort;
import pe.agroruta.domain.port.out.RutaRepositoryPort;
import pe.agroruta.domain.port.out.SeguimientoRepositoryPort;
import pe.agroruta.domain.port.out.UbicacionDestinoPort;

/** Cruza los envíos activos con los avisos de SENAMHI. Se crea en infrastructure/config/ClimaConfig. */
public class ClimaEnvioService implements ConsultarClimaEnvioUseCase, RevisarClimaUseCase {

    /** Un envío que nadie cerró en una semana ya no viaja: no se gastan correos en él. */
    static final Duration ANTIGUEDAD_MAXIMA = Duration.ofDays(7);

    private final EnvioRepositoryPort envios;
    private final PedidoRepositoryPort pedidos;
    private final DestinoRepositoryPort destinos;
    private final UbicacionDestinoPort ubicaciones;
    private final RutaRepositoryPort rutas;
    private final SeguimientoRepositoryPort seguimiento;
    private final ClimaPort clima;
    private final PublicarAvisosUseCase avisos;
    private final NotificacionRepositoryPort bandeja;
    private final int maximoCorreosDiarios;
    private final Clock reloj;

    public ClimaEnvioService(EnvioRepositoryPort envios, PedidoRepositoryPort pedidos, DestinoRepositoryPort destinos,
                             UbicacionDestinoPort ubicaciones, RutaRepositoryPort rutas,
                             SeguimientoRepositoryPort seguimiento, ClimaPort clima, PublicarAvisosUseCase avisos,
                             NotificacionRepositoryPort bandeja, int maximoCorreosDiarios, Clock reloj) {
        this.envios = envios;
        this.pedidos = pedidos;
        this.destinos = destinos;
        this.ubicaciones = ubicaciones;
        this.rutas = rutas;
        this.seguimiento = seguimiento;
        this.clima = clima;
        this.avisos = avisos;
        this.bandeja = bandeja;
        this.maximoCorreosDiarios = maximoCorreosDiarios;
        this.reloj = reloj;
    }

    @Override
    public ClimaEnvio consultar(Long idEnvio) {
        Envio envio = envios.buscarPorId(idEnvio)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el envío " + idEnvio));
        if (envio.estadoEnvio() != EstadoEnvio.PROGRAMADO && envio.estadoEnvio() != EstadoEnvio.EN_RUTA) {
            throw new ConflictoDominioException("El clima solo se revisa en envíos programados o en ruta");
        }
        try {
            return evaluar(envio);
        } catch (ServicioExternoNoDisponibleException e) {
            return new ClimaEnvio(idEnvio, Alcance.RUTA, ClimaRuta.sinDatos());
        }
    }

    @Override
    public void revisar() {
        if (!clima.activo()) {
            return;
        }
        for (Envio envio : envios.listarActivosDesde(reloj.instant().minus(ANTIGUEDAD_MAXIMA))) {
            ClimaEnvio resultado;
            try {
                resultado = evaluar(envio);
            } catch (ServicioExternoNoDisponibleException e) {
                return; // Si no responde para uno, no responderá para los demás: se reintenta en la próxima vuelta.
            }
            if (!resultado.clima().graves().isEmpty() && quedanCorreosHoy()) {
                avisos.publicar(new ClimaGraveEnEnvio(resultado, nombreDestino(envio)));
            }
        }
    }

    /** Los correos tienen un cupo diario y el código para entrar del Dueño sale del mismo: el clima no lo agota. */
    private boolean quedanCorreosHoy() {
        Instant inicioDelDia = LocalDate.now(reloj).atStartOfDay(reloj.getZone()).toInstant();
        return bandeja.contarDesde(TipoAviso.CLIMA_EN_RUTA, inicioDelDia) < maximoCorreosDiarios;
    }

    private ClimaEnvio evaluar(Envio envio) {
        if (!clima.activo()) {
            return new ClimaEnvio(envio.idEnvio(), Alcance.RUTA, ClimaRuta.desactivado());
        }
        Optional<Trayecto> ruta = envio.estadoEnvio() == EstadoEnvio.EN_RUTA ? rutas.buscar(envio.idEnvio())
                : Optional.empty();
        if (ruta.isPresent()) {
            List<Posicion> ultimas = seguimiento.ultimasPosiciones(envio.idEnvio(), 1);
            List<Coordenada> camino = ultimas.isEmpty() ? ruta.get().puntos()
                    : ruta.get().puntosQueFaltanDesde(ultimas.get(0).coordenada());
            return new ClimaEnvio(envio.idEnvio(), ruta.get().porCarretera() ? Alcance.RUTA : Alcance.LINEA_RECTA,
                    clima.evaluar(camino));
        }
        Optional<Coordenada> destino = pedidos.buscarPorId(envio.idPedido()).map(Pedido::idDestinoVenta)
                .flatMap(ubicaciones::buscarCoordenada);
        if (destino.isEmpty()) {
            return new ClimaEnvio(envio.idEnvio(), Alcance.SIN_UBICACION, ClimaRuta.sinDatos());
        }
        // Un tramo de largo cero: pregunta si ese punto está dentro de una zona.
        return new ClimaEnvio(envio.idEnvio(), Alcance.DESTINO,
                clima.evaluar(List.of(destino.get(), destino.get())));
    }

    private String nombreDestino(Envio envio) {
        return pedidos.buscarPorId(envio.idPedido()).map(Pedido::idDestinoVenta).flatMap(destinos::buscarPorId)
                .map(DestinoVenta::nombreDestino).orElse("su destino");
    }
}
