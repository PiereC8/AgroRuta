package pe.agroruta.infrastructure.adapter.out.persistence;

import java.util.List;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;

import pe.agroruta.domain.port.out.NombresRegistradosPort;

// RFF-05: productos (de lotes y precios) y chacras ya registrados, sin repetir.
public class NombresRegistradosJdbcAdapter implements NombresRegistradosPort {

    private final JdbcTemplate jdbc;

    public NombresRegistradosJdbcAdapter(DataSource negociosDataSource) {
        this.jdbc = new JdbcTemplate(negociosDataSource);
    }

    @Override
    public List<String> registrados(Campo campo) {
        String sql = switch (campo) {
            case PRODUCTO -> "SELECT producto_lote FROM lote UNION SELECT producto_lote FROM precio_destino ORDER BY 1";
            case CHACRA -> "SELECT DISTINCT chacra_origen FROM lote ORDER BY 1";
        };
        return jdbc.queryForList(sql, String.class);
    }
}
