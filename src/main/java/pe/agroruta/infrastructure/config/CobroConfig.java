package pe.agroruta.infrastructure.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.*;
import pe.agroruta.application.service.BoletaSunatService;
import pe.agroruta.domain.port.in.*;
import pe.agroruta.domain.model.*;
import pe.agroruta.domain.port.in.BoletaSunatUseCase;
import pe.agroruta.domain.port.out.*;
import pe.agroruta.domain.port.out.BoletaSunatRepositoryPort;

/**
 * Punto de composicion del modulo. Cobro y comprobantes: pago del pedido, conciliacion, comprobantes y consultas de pagos.
 * Cada servicio se crea aqui con new y recibe sus puertos; los puertos (adaptadores) salen de
 * PuertosCompartidosConfig, que los crea una sola vez.
 */
@Configuration
public class CobroConfig {

    @Bean
    ConsultarCobroPedidosUseCase consultarCobroPedidosUseCase(CobroPedidoPort cobros) {
        return new ConsultarCobroPedidosService(cobros);
    }

    @Bean
    ConciliarPagosUseCase conciliarPagosUseCase(
            PagoPort pasarela, PagoRepositoryPort pagos,
            EmitirComprobanteUseCase emitirComprobante, Clock reloj) {
        return new ConciliarPagosService(pasarela, pagos, emitirComprobante, reloj);
    }

    @Bean
    EmitirComprobanteUseCase emitirComprobanteUseCase(PagoRepositoryPort pagos, ComprobanteRepositoryPort comprobantes,
                                                      LiquidacionRepositoryPort liquidaciones,
                                                      PedidoRepositoryPort pedidos, CompradorRepositoryPort compradores,
                                                      LoteRepositoryPort lotes, CorrelativoPort correlativos,
                                                      ComprobantePort emisor, SeriesComprobante series, Clock reloj) {
        return new EmitirComprobanteService(pagos, comprobantes, liquidaciones, pedidos, compradores, lotes,
                correlativos, emisor, series, reloj);
    }

    @Bean
    PagarPedidoUseCase pagarPedidoUseCase(EnvioRepositoryPort envios, PedidoRepositoryPort pedidos,
                                          LiquidacionRepositoryPort liquidaciones, CompradorRepositoryPort compradores,
                                          PagoRepositoryPort pagos, ComprobanteRepositoryPort comprobantes,
                                          PagoPort pasarela, EmitirComprobanteUseCase emitirComprobante, Clock reloj) {
        return new PagarPedidoService(envios, pedidos, liquidaciones, compradores, pagos, comprobantes, pasarela,
                emitirComprobante, reloj);
    }

    @Bean
    DescargarComprobanteUseCase descargarComprobanteUseCase(PagoRepositoryPort pagos,
                                                            ComprobanteRepositoryPort comprobantes,
                                                            EnvioRepositoryPort envios,
                                                            LiquidacionRepositoryPort liquidaciones,
                                                            PedidoRepositoryPort pedidos,
                                                            CompradorRepositoryPort compradores, LoteRepositoryPort lotes,
                                                            RepresentacionComprobantePort representacion) {
        return new DescargarComprobanteService(pagos, comprobantes, envios, liquidaciones, pedidos, compradores, lotes,
                representacion);
    }

    @Bean
    SimularPagoEfectivoUseCase simularPagoEfectivoUseCase(EnvioRepositoryPort envios,
                                                          LiquidacionRepositoryPort liquidaciones,
                                                          PagoRepositoryPort pagos, PagoPort pasarela,
                                                          ConfirmarPagoUseCase confirmarPago) {
        return new SimularPagoEfectivoService(envios, liquidaciones, pagos, pasarela, confirmarPago);
    }

    @Bean
    ConsultarEstadoPagoUseCase consultarEstadoPagoUseCase(EnvioRepositoryPort envios,
                                                         LiquidacionRepositoryPort liquidaciones,
                                                         PagoRepositoryPort pagos,
                                                         ComprobanteRepositoryPort comprobantes) {
        return new ConsultarEstadoPagoService(envios, liquidaciones, pagos, comprobantes);
    }

    @Bean
    ConfirmarPagoUseCase confirmarPagoUseCase(PagoPort pasarela, PagoRepositoryPort pagos,
                                              EmitirComprobanteUseCase emitirComprobante,
                                              EjecutorPorNegocioPort ejecutor, Clock reloj) {
        return new ConfirmarPagoService(pasarela, pagos, emitirComprobante, ejecutor, reloj);
    }

    @Bean
    ConsultarPagosUseCase consultarPagosUseCase(PagoRepositoryPort pagos, ComprobanteRepositoryPort comprobantes,
                                                LiquidacionRepositoryPort liquidaciones) {
        return new ConsultarPagosService(pagos, comprobantes, liquidaciones);
    }

    @Bean
    BoletaSunatUseCase boletaSunatUseCase(
            BoletaSunatRepositoryPort boletas, PagoRepositoryPort pagos,
            EnvioRepositoryPort envios, LiquidacionRepositoryPort liquidaciones, Clock reloj) {
        return new BoletaSunatService(boletas, pagos, envios, liquidaciones, reloj);
    }
}
