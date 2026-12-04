package pe.agroruta.infrastructure.adapter.out.persistence;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;

import pe.agroruta.domain.port.out.BaseNegocioPort;
import pe.agroruta.infrastructure.config.NombresBd;

public class BaseNegocioAdapter implements BaseNegocioPort {

    private final JdbcTemplate jdbc;
    private final NombresBd nombres;
    private final String usuario;
    private final String clave;

    public BaseNegocioAdapter(JdbcTemplate jdbc,
                              NombresBd nombres,
                              String usuario,
                              String clave) {
        this.jdbc = jdbc;
        this.nombres = nombres;
        this.usuario = usuario;
        this.clave = clave;
    }

    // SonarQube (java:S2077): un nombre de base no puede ir como parámetro «?»; el dominio ya validó el identificador.
    @SuppressWarnings("java:S2077")
    @Override
    public void crearYMigrar(String identificadorNegocio) {
        // El identificador ya fue validado por el dominio (solo minúsculas, números y guion bajo).
        jdbc.execute("CREATE DATABASE IF NOT EXISTS `" + nombres.deIdentificador(identificadorNegocio)
                + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        Flyway.configure()
                .dataSource(nombres.urlDeIdentificador(identificadorNegocio), usuario, clave)
                .locations("classpath:db/migration/negocio")
                .load()
                .migrate();
    }
}
