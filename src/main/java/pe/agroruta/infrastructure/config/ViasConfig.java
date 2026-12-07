package pe.agroruta.infrastructure.config;

/*
 * VÍAS BLOQUEADAS. PUNTO DE COMPOSICIÓN.
 */

import java.time.Clock;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import pe.agroruta.application.service.ViasBloqueadasService;
import pe.agroruta.domain.port.out.EnvioRepositoryPort;
import pe.agroruta.domain.port.out.ViaBloqueadaRepositoryPort;
import pe.agroruta.infrastructure.adapter.out.persistence.ViaBloqueadaJdbcAdapter;

/**
 * <pre>
 * ViasController -> ReportarViaUseCase <- ViasBloqueadasService -> ViaBloqueadaRepositoryPort <- ViaBloqueadaJdbcAdapter
 * </pre>
 */
@Configuration
public class ViasConfig {

    @Bean
    ViaBloqueadaRepositoryPort viaBloqueadaRepositoryPort(@Qualifier("plataformaJdbc") JdbcTemplate plataformaJdbc) {
        return new ViaBloqueadaJdbcAdapter(plataformaJdbc);
    }

    @Bean
    ViasBloqueadasService viasBloqueadasService(ViaBloqueadaRepositoryPort vias, EnvioRepositoryPort envios,
                                                Clock reloj) {
        return new ViasBloqueadasService(vias, envios, reloj);
    }
}
