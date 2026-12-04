package pe.agroruta.infrastructure.config;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.port.in.RevisarTransporteUseCase;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;

// Integración (2), opción C: una vez al día mira, en cada negocio, qué SOAT y licencias toca consultar. Cada documento
// se consulta como mucho una vez al mes (VigenciaDocumento.tocaRevisar), con un tope por negocio, para no gastar
// los créditos de json.pe. La tarea puede correr varias veces al día si Render reinicia, pero no repite consultas.
// Solo corre en los negocios de TRANSPORTE_REVISION_AUTOMATICA: los de simulación tienen placas inventadas y
// cada consulta gastaría créditos para nada.
@Component
@EnableScheduling
public class RevisorTransporte {

    private static final Logger REGISTRO = LoggerFactory.getLogger(RevisorTransporte.class);
    private static final int POR_NEGOCIO = 10;

    private final NegocioRepositoryPort negocios;
    private final RevisarTransporteUseCase revisar;
    private final Set<String> conRevision;

    public RevisorTransporte(NegocioRepositoryPort negocios, RevisarTransporteUseCase revisar,
                             @Value("${agroruta.documentos.revision-automatica:}") String conRevision) {
        this.negocios = negocios;
        this.revisar = revisar;
        this.conRevision = Arrays.stream(conRevision.split(","))
                .map(String::strip).filter(n -> !n.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT24H")
    public void revisar() {
        for (Negocio negocio : negocios.listarActivos()) {
            if (!conRevision.contains(negocio.identificadorNegocio())) {
                continue;
            }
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
