package pe.agroruta.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.File;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import pe.agroruta.domain.port.out.EmisorTokenPort;

/** Arma todos los módulos con sus *Config, sin base de datos real, y comprueba que no falta ni sobra ninguna pieza. */
class EnsamblajeCompletoTest {

    private static final String PAQUETE_CASOS_DE_USO = "pe.agroruta.domain.port.in";

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PuertosCompartidosConfig.class, AccesoConfig.class, CatalogosConfig.class,
                    OperacionConfig.class, SeguimientoConfig.class, CobroConfig.class, ReportesConfig.class,
                    AvisosConfig.class, ClimaConfig.class, ProveedoresExternosConfig.class, TelegramConfig.class, ViasConfig.class,
                    PiezasDeInfraestructura.class)
            .withPropertyValues("agroruta.jwt.secreto=secreto-de-prueba-de-al-menos-32-caracteres",
                    "agroruta.bd.usuario=u", "agroruta.bd.clave=c");

    /** Lo que en producción pone BaseDeDatosConfig, ConfiguracionSeguridad y WebSocket; aquí, sin conectarse. */
    @org.springframework.context.annotation.Configuration
    static class PiezasDeInfraestructura {
        @org.springframework.context.annotation.Bean
        NombresBd nombresBd() {
            return new NombresBd("jdbc:mysql://localhost:3306/", "agroruta_", "_prueba");
        }

        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        DataSource negociosDataSource() {
            return new DriverManagerDataSource("jdbc:mysql://localhost:3306/ninguna", "u", "c");
        }

        @org.springframework.context.annotation.Bean
        JdbcTemplate plataformaJdbc() {
            return new JdbcTemplate(new DriverManagerDataSource("jdbc:mysql://localhost:3306/ninguna", "u", "c"));
        }

        @org.springframework.context.annotation.Bean
        PlatformTransactionManager transaccionesNegocios() {
            return new DataSourceTransactionManager(negociosDataSource());
        }

        @org.springframework.context.annotation.Bean
        EmisorTokenPort emisorTokenPort() {
            return mock(EmisorTokenPort.class);
        }

        @org.springframework.context.annotation.Bean
        SimpMessagingTemplate simpMessagingTemplate() {
            return mock(SimpMessagingTemplate.class);
        }
    }

    @Test
    void cadaCasoDeUsoTieneExactamenteUnaImplementacionArmada() {
        contexto.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            String[] casosDeUso = new File("src/main/java/pe/agroruta/domain/port/in")
                    .list((dir, nombre) -> nombre.endsWith(".java"));
            assertThat(casosDeUso).hasSize(58);
            for (String archivo : casosDeUso) {
                Class<?> tipo = Class.forName(PAQUETE_CASOS_DE_USO + "." + archivo.replace(".java", ""));
                assertThat(ctx.getBeansOfType(tipo)).as(tipo.getSimpleName()).hasSize(1);
            }
        });
    }
}
