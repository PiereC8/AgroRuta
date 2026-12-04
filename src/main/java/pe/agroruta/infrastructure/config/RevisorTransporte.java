package pe.agroruta.infrastructure.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;

// Integración (2), opción C: una vez al día revisa, en cada negocio, el SOAT y las licencias cuya última
// revisión tiene más de una semana. Con un tope por negocio para no gastar las consultas del plan.
@Component
@EnableScheduling
public class RevisorTransporte {

    private static final Logger REGISTRO = LoggerFactory.getLogger(RevisorTransporte.class);
    private static final int POR_NEGOCIO = 10;

    private final NegocioRepositoryPort negocios;
    private final RevisarTransporteUseCase revisar;

    public RevisorTransporte(NegocioRepositoryPort negocios, RevisarTransporteUseCase revisar) {
        this.negocios = negocios;
        this.revisar = revisar;
    }

    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT24H")
    public void revisar() {
        for (Negocio negocio : negocios.listarActivos()) {
            try {
                int revisados = TenantContext.ejecutarEn(negocio.identificadorNegocio(),
                        () -> revisar.revisarAntiguas(POR_NEGOCIO));
                if (revisados > 0) {
                    REGISTRO.info("SOAT y licencias revisados en {}: {}", negocio.identificadorNegocio(), revisados);
                }
            } catch (RuntimeException e) {
                REGISTRO.error("No se pudieron revisar SOAT y licencias de {}: {}", negocio.identificadorNegocio(),
                        e.getMessage());
            }
        }
    }
}
