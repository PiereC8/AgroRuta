package pe.agroruta.infrastructure.config;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import pe.agroruta.application.service.ConsultarSeguimientoService;
import pe.agroruta.application.service.SeguimientoConductorService;
import pe.agroruta.domain.port.in.ConsultarSeguimientoUseCase;
import pe.agroruta.domain.port.in.SeguimientoConductorUseCase;
import pe.agroruta.domain.port.out.DestinoRepositoryPort;
import pe.agroruta.domain.port.out.EnvioRepositoryPort;
import pe.agroruta.domain.port.out.PedidoRepositoryPort;
import pe.agroruta.domain.port.out.PublicadorSeguimientoPort;
import pe.agroruta.domain.port.out.RutaPort;
import pe.agroruta.domain.port.out.RutaRepositoryPort;
import pe.agroruta.domain.port.out.SeguimientoRepositoryPort;
import pe.agroruta.domain.port.out.UbicacionDestinoPort;
import pe.agroruta.infrastructure.adapter.in.websocket.PublicadorSeguimientoStomp;
import pe.agroruta.infrastructure.adapter.out.ruta.FabricaRutas;

/**
 * Punto de composición del seguimiento en vivo: aquí, y solo aquí, se ve qué clase concreta cumple cada interfaz.
 *
 * <pre>
 * SeguimientoWsController -> SeguimientoConductorUseCase <- SeguimientoConductorService -> RutaPort <- FabricaRutas -> RutaOsrmAdapter / RutaLinealAdapter
 * SeguimientoController   -> ConsultarSeguimientoUseCase <- ConsultarSeguimientoService
 * </pre>
 *
 * Los servicios no llevan @Service (la capa de aplicación no conoce a Spring): existen porque este archivo los crea.
 * ReglasSeguimiento no se inyecta: son funciones puras del dominio que los servicios llaman directamente.
 */
@Configuration
public class SeguimientoConfig {

    private static final Logger REGISTRO = LoggerFactory.getLogger(SeguimientoConfig.class);

    /** La fábrica elige OSRM o la línea recta; si OSRM falla, el seguimiento usa la línea recta de respaldo. */
    @Bean
    RutaPort rutaPort(@Value("${agroruta.rutas.proveedor:osrm}") String proveedor,
                      @Value("${agroruta.rutas.url-base:https://router.project-osrm.org}") String urlBase) {
        REGISTRO.info("Rutas: {}", FabricaRutas.LINEAL.equalsIgnoreCase(proveedor.trim()) ? "LINEA RECTA" : "OSRM (" + urlBase + ")");
        return FabricaRutas.crear(proveedor, urlBase);
    }

    /** Publicador en tiempo real: el adaptador STOMP envía cada posición a los navegadores suscritos. */
    @Bean
    PublicadorSeguimientoPort publicadorSeguimientoPort(SimpMessagingTemplate plantilla) {
        return new PublicadorSeguimientoStomp(plantilla);
    }

    @Bean
    SeguimientoConductorUseCase seguimientoConductorUseCase(EnvioRepositoryPort envios, PedidoRepositoryPort pedidos,
                                                            UbicacionDestinoPort ubicaciones,
                                                            SeguimientoRepositoryPort seguimiento,
                                                            PublicadorSeguimientoPort publicador,
                                                            RutaPort calculadorRutas, RutaRepositoryPort rutas,
                                                            Clock reloj) {
        return new SeguimientoConductorService(envios, pedidos, ubicaciones, seguimiento, publicador,
                calculadorRutas, rutas, reloj);
    }

    @Bean
    ConsultarSeguimientoUseCase consultarSeguimientoUseCase(EnvioRepositoryPort envios, PedidoRepositoryPort pedidos,
                                                            DestinoRepositoryPort destinos,
                                                            UbicacionDestinoPort ubicaciones,
                                                            SeguimientoRepositoryPort seguimiento,
                                                            RutaRepositoryPort rutas, Clock reloj) {
        return new ConsultarSeguimientoService(envios, pedidos, destinos, ubicaciones, seguimiento, rutas, reloj);
    }
}
