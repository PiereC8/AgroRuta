package pe.agroruta.infrastructure.config;

import java.time.Clock;
import java.util.Map;

import pe.agroruta.domain.model.Formato;
import pe.agroruta.infrastructure.adapter.out.reporte.ExportadorCsv;
import pe.agroruta.infrastructure.adapter.out.reporte.ExportadorPdf;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.*;
import pe.agroruta.domain.port.in.*;
import pe.agroruta.domain.port.out.*;

/**
 * Punto de composicion del modulo. Panel y reportes: panel de inicio, reportes y exportacion a CSV y PDF.
 * Cada servicio se crea aqui con new y recibe sus puertos; los puertos (adaptadores) salen de
 * PuertosCompartidosConfig, que los crea una sola vez.
 */
@Configuration
public class ReportesConfig {

    @Bean
    ConsultarPanelUseCase consultarPanelUseCase(PanelRepositoryPort panel, Clock reloj) {
        return new ConsultarPanelService(panel, reloj);
    }

    @Bean
    ConsultarReportesUseCase consultarReportesUseCase(ReporteRepositoryPort reportes,
                                                      DestinoRepositoryPort destinos) {
        return new ConsultarReportesService(reportes, destinos);
    }

    @Bean
    ExportarReporteUseCase exportarReporteUseCase(ConsultarReportesUseCase consultas, NegocioRepositoryPort negocios,
                                                  Clock reloj) {
        return new ExportarReporteService(consultas, negocios,
                Map.of(Formato.CSV, new ExportadorCsv(), Formato.PDF, new ExportadorPdf()), reloj);
    }
}
