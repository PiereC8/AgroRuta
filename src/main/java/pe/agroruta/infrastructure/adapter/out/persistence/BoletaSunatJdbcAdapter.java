package pe.agroruta.infrastructure.adapter.out.persistence;

import java.sql.Date;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.BoletaSunat;
import pe.agroruta.domain.port.out.BoletaSunatRepositoryPort;

public class BoletaSunatJdbcAdapter implements BoletaSunatRepositoryPort {

    // Sin la columna pdf: el archivo solo se lee cuando alguien lo descarga.
    private static final String COLUMNAS = "id_boleta_sunat, id_pago, serie, numero, fecha_emision, usuario_registro, "
            + "fecha_registro";

    private static final RowMapper<BoletaSunat> FILA = (rs, fila) -> new BoletaSunat(
            rs.getLong("id_boleta_sunat"),
            rs.getLong("id_pago"),
            rs.getString("serie"),
            rs.getInt("numero"),
            rs.getDate("fecha_emision").toLocalDate(),
            rs.getString("usuario_registro"),
            Sql.instante(rs.getTimestamp("fecha_registro")));

    private final JdbcTemplate jdbc;

    public BoletaSunatJdbcAdapter(DataSource negociosDataSource) {
        this.jdbc = new JdbcTemplate(negociosDataSource);
    }

    @Override
    public BoletaSunat guardar(BoletaSunat b, byte[] pdf) {
        long id = Sql.insertar(jdbc, "INSERT INTO boleta_sunat (id_pago, serie, numero, fecha_emision, pdf, "
                        + "usuario_registro, fecha_registro) VALUES (?, ?, ?, ?, ?, ?, ?)",
                b.idPago(), b.serie(), b.numero(), Date.valueOf(b.fechaEmision()), pdf, b.usuarioRegistro(),
                Sql.marca(b.fechaRegistro()));
        return b.conId(id);
    }

    @Override
    public Optional<BoletaSunat> buscarPorPago(Long idPago) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM boleta_sunat WHERE id_pago = ?", FILA, idPago)
                .stream().findFirst();
    }

    @Override
    public boolean existeNumero(String serie, int numero) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM boleta_sunat WHERE serie = ? AND numero = ?",
                Integer.class, serie, numero);
        return total != null && total > 0;
    }

    @Override
    public Optional<byte[]> pdfDePago(Long idPago) {
        return jdbc.query("SELECT pdf FROM boleta_sunat WHERE id_pago = ?", (rs, fila) -> rs.getBytes("pdf"), idPago)
                .stream().findFirst();
    }

    @Override
    public List<BoletaSunat> listar() {
        return jdbc.query("SELECT " + COLUMNAS + " FROM boleta_sunat ORDER BY id_boleta_sunat", FILA);
    }
}
