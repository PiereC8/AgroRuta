package pe.agroruta.infrastructure.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.*;
import pe.agroruta.domain.port.in.*;
import pe.agroruta.domain.port.out.*;
import pe.agroruta.infrastructure.adapter.out.cache.DocumentoPortConMemoria;
import pe.agroruta.infrastructure.adapter.out.cache.MemoriaConExpiracion;
import pe.agroruta.infrastructure.adapter.out.documento.DocumentoApagado;
import pe.agroruta.infrastructure.adapter.out.documento.DocumentoIntegracionesAdapter;
import pe.agroruta.infrastructure.adapter.out.transporte.TransporteApagado;
import pe.agroruta.infrastructure.adapter.out.transporte.TransporteIntegracionesAdapter;
import pe.agroruta.application.service.RevisarTransporteService;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.domain.port.out.PadronTransportePort;
import pe.agroruta.domain.port.out.VigenciaTransportePort;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;

/**
 * Punto de composicion del modulo. Catalogos y lotes: lotes, cotizador, destinos, compradores, transporte y datos fiscales.
 * Cada servicio se crea aqui con new y recibe sus puertos; los puertos (adaptadores) salen de
 * PuertosCompartidosConfig, que los crea una sola vez.
 */
@Configuration
public class CatalogosConfig {

    @Bean
    RegistrarLoteUseCase registrarLoteUseCase(LoteRepositoryPort lotes, NombresRegistradosPort nombres,
                                              Clock reloj) {
        return new RegistrarLoteService(lotes, nombres, reloj);
    }

    @Bean
    RegistrarDatosFiscalesUseCase registrarDatosFiscalesUseCase(DatosFiscalesPort datosFiscales) {
        return new RegistrarDatosFiscalesService(datosFiscales);
    }

    @Bean
    ConsultarCondicionesDestinosUseCase consultarCondicionesDestinosUseCase(CondicionesDestinoPort condiciones) {
        return new ConsultarCondicionesDestinosService(condiciones);
    }

    @Bean
    ConsultarLotesUseCase consultarLotesUseCase(LoteRepositoryPort lotes, PedidoRepositoryPort pedidos,
                                                NombresRegistradosPort nombres) {
        return new ConsultarLotesService(lotes, pedidos, nombres);
    }

    @Bean
    CotizarFleteUseCase cotizarFleteUseCase(LoteRepositoryPort lotes, DestinoRepositoryPort destinos,
                                            PreciosDestinoPort precios, TarifaPort tarifas,
                                            PedidoRepositoryPort pedidos) {
        return new CotizarFleteService(lotes, destinos, precios, tarifas, pedidos);
    }

    @Bean
    AdministrarDestinosUseCase administrarDestinosUseCase(DestinoRepositoryPort destinos,
                                                          PreciosDestinoPort precios,
                                                          UbicacionDestinoPort ubicaciones,
                                                          NombresRegistradosPort nombres) {
        return new AdministrarDestinosService(destinos, precios, ubicaciones, nombres);
    }

    @Bean
    AdministrarCompradoresUseCase administrarCompradoresUseCase(CompradorRepositoryPort compradores,
                                                                DocumentoPort documentos,
                                                                ConstanciaConsentimientoPort constancias,
                                                                Clock reloj) {
        return new AdministrarCompradoresService(compradores, documentos, constancias, reloj);
    }

    /** DNI y RUC: sin dirección configurada queda apagado y los compradores se guardan sin verificar. */
    @Bean
    DocumentoPort documentoPort(@Value("${agroruta.documentos.url-base:}") String urlBase,
                                @Value("${agroruta.documentos.clave:}") String clave,
                                @Value("${agroruta.documentos.maximo-diario:30}") int maximoDiario, Clock reloj) {
        if (urlBase.isBlank()) {
            return new DocumentoApagado();
        }
        // DNI/RUC: el decorador envuelve al adaptador real.
        return new DocumentoPortConMemoria(
                new DocumentoIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(2), Duration.ofSeconds(10)),
                        urlBase.strip(), clave.strip()),
                new MemoriaConExpiracion(Duration.ofMinutes(10), reloj), maximoDiario, reloj);
    }

    @Bean
    AdministrarTransporteUseCase administrarTransporteUseCase(TransporteRepositoryPort transporte,
                                                              DocumentoPort documentos, Clock reloj) {
        return new AdministrarTransporteService(transporte, documentos, reloj);
    }

    /** SOAT y licencia: mismo servicio agroruta-integraciones que DNI y RUC. Sin dirección queda apagado. */
    @Bean
    PadronTransportePort padronTransportePort(@Value("${agroruta.documentos.url-base:}") String urlBase,
                                              @Value("${agroruta.documentos.clave:}") String clave) {
        if (urlBase.isBlank()) {
            return new TransporteApagado();
        }
        // El SOAT en json.pe tarda unos 20 s; integraciones espera 30 s y aquí un poco más.
        return new TransporteIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(5), Duration.ofSeconds(35)),
                urlBase.strip(), clave.strip());
    }

    @Bean
    RevisarTransporteUseCase revisarTransporteUseCase(TransporteRepositoryPort transporte,
                                                      PadronTransportePort padron,
                                                      VigenciaTransportePort vigencias, Clock reloj) {
        return new RevisarTransporteService(transporte, padron, vigencias, reloj);
    }
}
