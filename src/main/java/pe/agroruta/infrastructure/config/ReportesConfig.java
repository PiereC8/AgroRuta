package pe.agroruta.infrastructure.config;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;

import pe.agroruta.domain.model.Formato;
import pe.agroruta.infrastructure.adapter.out.asistente.AsistenteApagado;
import pe.agroruta.infrastructure.adapter.out.asistente.AsistenteIntegracionesAdapter;
import pe.agroruta.infrastructure.adapter.out.http.ClienteHttp;
import pe.agroruta.infrastructure.adapter.out.reporte.ExportadorCsv;
import pe.agroruta.infrastructure.adapter.out.reporte.ExportadorPdf;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.*;
import pe.agroruta.application.service.TranscribirVozService;
import pe.agroruta.domain.port.in.*;
import pe.agroruta.domain.port.in.TranscribirVozUseCase;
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

    /** El asistente usa el mismo servicio de integraciones que DNI y RUC (DOCUMENTOS_URL_BASE y su clave). */
    @Bean
    AsistenteIaPort asistenteIaPort(@Value("${agroruta.documentos.url-base:}") String urlBase,
                                    @Value("${agroruta.documentos.clave:}") String clave) {
        if (urlBase.isBlank()) {
            return new AsistenteApagado();
        }
        // La IA puede tardar: hasta 35 s (integraciones corta a OpenAI a los 30 s).
        return new AsistenteIntegracionesAdapter(new ClienteHttp(Duration.ofSeconds(3), Duration.ofSeconds(35)),
                urlBase, clave);
    }

    @Bean
    PreguntarAsistenteUseCase preguntarAsistenteUseCase(ConsultarReportesUseCase consultas, AsistenteIaPort ia,
                                                        Clock reloj,
                                                        @Value("${agroruta.asistente.maximo-diario:20}") int maximo) {
        return new PreguntarAsistenteService(consultas, ia, reloj, maximo);
    }

    /** Registro de lotes por voz o texto libre: un lector propio y, si falta algo, la IA (con tope diario). */
    @Bean
    InterpretarLoteUseCase interpretarLoteUseCase(ConsultarLotesUseCase lotes, AsistenteIaPort ia, Clock reloj,
                                                  @Value("${agroruta.asistente.lotes-diario:30}") int maximo) {
        return new InterpretarLoteService(lotes, ia, reloj, maximo);
    }

    /** Dictado por voz para navegadores sin reconocimiento de voz (Brave, Firefox): la IA pasa el audio a texto. */
    @Bean
    TranscribirVozUseCase transcribirVozUseCase(AsistenteIaPort ia, Clock reloj,
                                                @Value("${agroruta.asistente.voz-diario:30}") int maximo) {
        return new TranscribirVozService(ia, reloj, maximo);
    }

    @Bean
    RecomendarVentaUseCase recomendarVentaUseCase(ConsultarLotesUseCase lotes, CotizarFleteUseCase cotizador,
                                                  AsistenteIaPort ia, Clock reloj) {
        return new RecomendarVentaService(lotes, cotizador, ia, reloj);
    }

    @Bean
    ResumirAlertasUseCase resumirAlertasUseCase(ConsultarPanelUseCase panel, VerMapaClimaUseCase mapaClima,
                                                ReportarViaUseCase vias, RevisarTransporteUseCase transporte,
                                                ConsultarLotesUseCase lotes, AsistenteIaPort ia, Clock reloj) {
        return new ResumirAlertasService(panel, mapaClima, vias, transporte, lotes, ia, reloj);
    }

    @Bean
    ExportarReporteUseCase exportarReporteUseCase(ConsultarReportesUseCase consultas, NegocioRepositoryPort negocios,
                                                  Clock reloj) {
        return new ExportarReporteService(consultas, negocios,
                Map.of(Formato.CSV, new ExportadorCsv(), Formato.PDF, new ExportadorPdf()), reloj);
    }
}
