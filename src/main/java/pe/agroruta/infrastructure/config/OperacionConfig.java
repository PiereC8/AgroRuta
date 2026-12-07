package pe.agroruta.infrastructure.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.*;
import pe.agroruta.domain.port.in.*;
import pe.agroruta.domain.port.out.*;

/**
 * Punto de composicion del modulo. Operacion: pedidos, despacho, entrega, liquidacion y enlaces del comprador y del conductor.
 * Cada servicio se crea aqui con new y recibe sus puertos; los puertos (adaptadores) salen de
 * PuertosCompartidosConfig, que los crea una sola vez.
 */
@Configuration
public class OperacionConfig {

    @Bean
    GestionarPedidosUseCase gestionarPedidosUseCase(PedidoRepositoryPort pedidos, CompradorRepositoryPort compradores,
                                                    LoteRepositoryPort lotes, DestinoRepositoryPort destinos,
                                                    EnvioRepositoryPort envios, TransaccionPort transaccion,
                                                    Clock reloj) {
        return new GestionarPedidosService(pedidos, compradores, lotes, destinos, envios, transaccion, reloj);
    }

    @Bean
    DespacharEnvioUseCase despacharEnvioUseCase(PedidoRepositoryPort pedidos, LoteRepositoryPort lotes,
                                                TransporteRepositoryPort transporte, EnvioRepositoryPort envios,
                                                TransaccionPort transaccion, VigenciaTransportePort vigencias,
                                                Clock reloj) {
        return new DespacharEnvioService(pedidos, lotes, transporte, envios, transaccion, vigencias, reloj);
    }

    @Bean
    CancelarOperacionUseCase cancelarOperacionUseCase(
            EnvioRepositoryPort envios, PedidoRepositoryPort pedidos, LoteRepositoryPort lotes,
            EnlaceEnvioRepositoryPort enlaces, TransaccionPort transaccion, Clock reloj) {
        return new CancelarOperacionService(envios, pedidos, lotes, enlaces,
                transaccion, reloj);
    }

    @Bean
    CorregirEntregaUseCase corregirEntregaUseCase(
            EnvioRepositoryPort envios, PedidoRepositoryPort pedidos, LoteRepositoryPort lotes,
            LiquidacionRepositoryPort liquidaciones, PagoRepositoryPort pagos, TransaccionPort transaccion,
            Clock reloj) {
        return new CorregirEntregaService(envios, pedidos, lotes, liquidaciones,
                pagos, transaccion, reloj);
    }

    @Bean
    RegistrarEntregaUseCase registrarEntregaUseCase(EnvioRepositoryPort envios, PedidoRepositoryPort pedidos,
                                                    LoteRepositoryPort lotes, DestinoRepositoryPort destinos,
                                                    TarifaPort tarifas, LiquidacionRepositoryPort liquidaciones,
                                                    TransaccionPort transaccion, Clock reloj) {
        return new RegistrarEntregaService(envios, pedidos, lotes, destinos, tarifas, liquidaciones, transaccion,
                reloj);
    }

    @Bean
    ConsultarLiquidacionesUseCase consultarLiquidacionesUseCase(LiquidacionRepositoryPort liquidaciones) {
        return new ConsultarLiquidacionesService(liquidaciones);
    }

    @Bean
    GenerarEnlacesEnvioUseCase generarEnlacesEnvioUseCase(EnvioRepositoryPort envios,
                                                          EnlaceEnvioRepositoryPort enlaces,
                                                          GeneradorTokenPort generador,
                                                          CifradoPort cifrado,
                                                          Clock reloj) {
        return new GenerarEnlacesEnvioService(envios, enlaces, generador, cifrado, reloj);
    }

    @Bean
    AvisarDespachoUseCase avisarDespachoUseCase(GenerarEnlacesEnvioUseCase enlaces,
            EnvioRepositoryPort envios, PedidoRepositoryPort pedidos, CompradorRepositoryPort compradores,
            TransporteRepositoryPort transporte, NotificacionRepositoryPort bandeja,
            ConductorTelegramUseCase telegram, Clock reloj) {
        return new AvisarDespachoService(enlaces, envios, pedidos, compradores,
                transporte, bandeja, telegram, reloj);
    }

    @Bean
    EnviarEnlacePagoUseCase enviarEnlacePagoUseCase(GenerarEnlacesEnvioUseCase enlaces, EnvioRepositoryPort envios,
                                                    LiquidacionRepositoryPort liquidaciones,
                                                    NotificacionRepositoryPort bandeja, Clock reloj) {
        return new EnviarEnlacePagoService(enlaces, envios, liquidaciones, bandeja, reloj);
    }

    @Bean
    AutenticarEnlaceUseCase autenticarEnlaceUseCase(EnlaceEnvioRepositoryPort enlaces, GeneradorTokenPort generador,
                                                    Clock reloj) {
        return new AutenticarEnlaceService(enlaces, generador, reloj);
    }
}
