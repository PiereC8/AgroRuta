package pe.agroruta.infrastructure.adapter.out.persistence;

import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.Comprador;
import pe.agroruta.domain.model.TipoComprador;
import pe.agroruta.domain.port.out.CompradorRepositoryPort;

// RFF-04: guarda y lee compradores en MySQL (JdbcTemplate).
public class CompradorJdbcAdapter implements CompradorRepositoryPort {

    private static final String COLUMNAS = "id_comprador, nombre_comprador, tipo_comprador, documento_comprador, "
            + "telefono_comprador, ciudad_comprador, correo_comprador, comprador_activo, "
            + "documento_verificado_en, autorizacion_datos_en";

    private static final RowMapper<Comprador> FILA = (rs, fila) -> new Comprador(
            rs.getLong("id_comprador"),
            rs.getString("nombre_comprador"),
            TipoComprador.valueOf(rs.getString("tipo_comprador")),
            rs.getString("documento_comprador"),
            rs.getString("telefono_comprador"),
            rs.getString("ciudad_comprador"),
            rs.getString("correo_comprador"),
            rs.getBoolean("comprador_activo"),
            Sql.instante(rs.getTimestamp("documento_verificado_en")),
            Sql.instante(rs.getTimestamp("autorizacion_datos_en")));

    private final JdbcTemplate jdbc;

    public CompradorJdbcAdapter(DataSource negociosDataSource) {
        this.jdbc = new JdbcTemplate(negociosDataSource);
    }

    @Override
    public boolean existePorDocumento(String documentoComprador) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM comprador WHERE documento_comprador = ?", Integer.class, documentoComprador);
        return total != null && total > 0;
    }

    @Override
    public Comprador guardar(Comprador comprador) {
        long id = Sql.insertar(jdbc, "INSERT INTO comprador (nombre_comprador, tipo_comprador, documento_comprador, "
                        + "telefono_comprador, ciudad_comprador, correo_comprador, comprador_activo, "
                        + "documento_verificado_en, autorizacion_datos_en) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                comprador.nombreComprador(), comprador.tipoComprador().name(), comprador.documentoComprador(),
                comprador.telefonoComprador(), comprador.ciudadComprador(), comprador.correoComprador(),
                comprador.compradorActivo(), Sql.marca(comprador.documentoVerificadoEn()),
                Sql.marca(comprador.autorizacionDatosEn()));
        return comprador.conId(id);
    }

    @Override
    public void actualizar(Comprador comprador) {
        jdbc.update("UPDATE comprador SET nombre_comprador = ?, tipo_comprador = ?, documento_comprador = ?, "
                        + "telefono_comprador = ?, ciudad_comprador = ?, correo_comprador = ?, "
                        + "documento_verificado_en = ?, autorizacion_datos_en = ? WHERE id_comprador = ?",
                comprador.nombreComprador(), comprador.tipoComprador().name(), comprador.documentoComprador(),
                comprador.telefonoComprador(), comprador.ciudadComprador(), comprador.correoComprador(),
                Sql.marca(comprador.documentoVerificadoEn()), Sql.marca(comprador.autorizacionDatosEn()),
                comprador.idComprador());
    }

    @Override
    public Optional<Comprador> buscarPorId(Long idComprador) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM comprador WHERE id_comprador = ?", FILA, idComprador)
                .stream().findFirst();
    }

    @Override
    public List<Comprador> listarActivos() {
        return jdbc.query("SELECT " + COLUMNAS + " FROM comprador WHERE comprador_activo = TRUE "
                + "ORDER BY nombre_comprador", FILA);
    }
}
