package pe.agroruta.application.service;

/*
 * VÍAS BLOQUEADAS. Los conductores y los negocios reportan dónde está cortada la carretera (no hay datos abiertos de
 * SUTRAN ni de Provías que se puedan leer). Cada reporte vence a las 24 horas; todos los negocios los ven en el mapa
 * «Clima y vías» sin saber quién reportó; solo quien lo reportó puede retirarlo antes.
 */

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.EstadoEnvio;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.ViaBloqueada;
import pe.agroruta.domain.port.in.ReportarViaUseCase;
import pe.agroruta.domain.port.out.EnvioRepositoryPort;
import pe.agroruta.domain.port.out.ViaBloqueadaRepositoryPort;

public class ViasBloqueadasService implements ReportarViaUseCase {

    /** Tope por negocio y por hora: evita que alguien llene el mapa de reportes falsos. */
    static final int MAXIMO_POR_HORA = 20;

    private final ViaBloqueadaRepositoryPort vias;
    private final EnvioRepositoryPort envios;
    private final Clock reloj;

    public ViasBloqueadasService(ViaBloqueadaRepositoryPort vias, EnvioRepositoryPort envios, Clock reloj) {
        this.vias = vias;
        this.envios = envios;
        this.reloj = reloj;
    }

    @Override
    public ViaBloqueada reportarDesdeNegocio(String identificadorNegocio, String usuario, Coordenada punto,
                                             TipoVia tipo, String descripcion) {
        return guardar(ViaBloqueada.nueva(identificadorNegocio, punto, tipo, descripcion,
                ViaBloqueada.Origen.NEGOCIO, null, usuario, reloj.instant()));
    }

    @Override
    public ViaBloqueada reportarDesdeConductor(String identificadorNegocio, Long idEnvio, Coordenada punto,
                                               TipoVia tipo, String descripcion) {
        EstadoEnvio estado = envios.buscarPorId(idEnvio)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el envío " + idEnvio)).estadoEnvio();
        if (estado != EstadoEnvio.PROGRAMADO && estado != EstadoEnvio.EN_RUTA) {
            throw new ConflictoDominioException("Este viaje ya terminó");
        }
        return guardar(ViaBloqueada.nueva(identificadorNegocio, punto, tipo, descripcion,
                ViaBloqueada.Origen.CONDUCTOR, idEnvio, "Conductor del envío " + idEnvio, reloj.instant()));
    }

    private ViaBloqueada guardar(ViaBloqueada via) {
        Instant haceUnaHora = reloj.instant().minus(Duration.ofHours(1));
        if (vias.contarDesde(via.identificadorNegocio(), haceUnaHora) >= MAXIMO_POR_HORA) {
            throw new DominioException("Ya se reportaron muchas vías en la última hora. Espera un momento");
        }
        return vias.guardar(via);
    }

    @Override
    public List<ViaVista> vigentes(String identificadorNegocio) {
        return vias.vigentes(reloj.instant()).stream()
                .map(v -> new ViaVista(v, v.identificadorNegocio().equals(identificadorNegocio)))
                .toList();
    }

    @Override
    public void retirar(String identificadorNegocio, Long idVia) {
        ViaBloqueada via = vias.buscar(idVia)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el reporte " + idVia));
        if (!via.identificadorNegocio().equals(identificadorNegocio)) {
            throw new ConflictoDominioException("Solo quien reportó la vía puede quitarla; vence sola en 24 horas");
        }
        vias.retirar(idVia, reloj.instant());
    }
}
