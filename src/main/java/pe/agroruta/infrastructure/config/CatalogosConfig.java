package pe.agroruta.infrastructure.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.*;
import pe.agroruta.domain.port.in.*;
import pe.agroruta.domain.port.out.*;

/**
 * Punto de composicion del modulo. Catalogos y lotes: lotes, cotizador, destinos, compradores, transporte y datos fiscales.
 * Cada servicio se crea aqui con new y recibe sus puertos; los puertos (adaptadores) salen de
 * PuertosCompartidosConfig, que los crea una sola vez.
 */
@Configuration
public class CatalogosConfig {

    @Bean
    RegistrarLoteUseCase registrarLoteUseCase(LoteRepositoryPort lotes, Clock reloj) {
        return new RegistrarLoteService(lotes, reloj);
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
    ConsultarLotesUseCase consultarLotesUseCase(LoteRepositoryPort lotes, PedidoRepositoryPort pedidos) {
        return new ConsultarLotesService(lotes, pedidos);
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
                                                          UbicacionDestinoPort ubicaciones) {
        return new AdministrarDestinosService(destinos, precios, ubicaciones);
    }

    @Bean
    AdministrarCompradoresUseCase administrarCompradoresUseCase(CompradorRepositoryPort compradores) {
        return new AdministrarCompradoresService(compradores);
    }

    @Bean
    AdministrarTransporteUseCase administrarTransporteUseCase(TransporteRepositoryPort transporte) {
        return new AdministrarTransporteService(transporte);
    }
}
