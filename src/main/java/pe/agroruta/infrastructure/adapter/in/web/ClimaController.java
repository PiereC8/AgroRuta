package pe.agroruta.infrastructure.adapter.in.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import pe.agroruta.domain.model.AvisoClima;
import pe.agroruta.domain.model.ClimaEnvio;
import pe.agroruta.domain.model.ClimaRuta;
import pe.agroruta.domain.model.MapaClima;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.SesionEnlace;
import pe.agroruta.domain.model.TipoEnlace;
import pe.agroruta.domain.port.in.AutenticarEnlaceUseCase;
import pe.agroruta.domain.port.in.ConsultarClimaEnvioUseCase;
import pe.agroruta.domain.port.in.VerMapaClimaUseCase;
import pe.agroruta.infrastructure.config.TenantContext;

/** El clima del envío para el negocio (con sesión) y para el conductor (con su enlace). */
@RestController
public class ClimaController {

    private final ConsultarClimaEnvioUseCase clima;
    private final AutenticarEnlaceUseCase enlaces;
    private final VerMapaClimaUseCase mapa;

    public ClimaController(ConsultarClimaEnvioUseCase clima, AutenticarEnlaceUseCase enlaces,
                           VerMapaClimaUseCase mapa) {
        this.clima = clima;
        this.enlaces = enlaces;
        this.mapa = mapa;
    }

    /** Pantalla «Clima y vías» (Dueño y Operador): avisos de SENAMHI con sus zonas y los envíos activos. */
    @GetMapping("/api/envios/mapa-clima")
    public MapaClima mapa() {
        return mapa.mapa();
    }

    @GetMapping("/api/envios/{idEnvio}/clima")
    public ClimaRespuesta delEnvio(@PathVariable Long idEnvio) {
        return ClimaRespuesta.de(clima.consultar(idEnvio));
    }

    @GetMapping("/api/publico/clima")
    public ClimaRespuesta delConductor(@RequestHeader(PublicoController.ENCABEZADO_TOKEN) String token) {
        SesionEnlace sesion = enlaces.resolver(token)
                .filter(s -> s.tipoEnlace() == TipoEnlace.CONDUCTOR)
                .orElseThrow(() -> new RecursoNoEncontradoException("El enlace no es válido o ya venció"));
        return TenantContext.ejecutarEn(sesion.identificadorNegocio(),
                () -> ClimaRespuesta.de(clima.consultar(sesion.idEnvio())));
    }

    public record ClimaRespuesta(ClimaRuta.Estado estado, ClimaEnvio.Alcance alcance, int nivelMaximo, String mensaje,
                                 List<AvisoClima> avisos) {
        static ClimaRespuesta de(ClimaEnvio c) {
            return new ClimaRespuesta(c.clima().estado(), c.alcance(), c.clima().nivelMaximo(), c.mensaje(),
                    c.clima().avisos());
        }
    }
}
