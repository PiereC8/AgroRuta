package pe.agroruta.infrastructure.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.port.out.CredencialHuellaRepositoryPort;

public class CredencialHuellaJdbcAdapter implements CredencialHuellaRepositoryPort {

    private static final String COLUMNAS = "id_huella, id_usuario, id_credencial, llave_publica, contador_firmas, "
            + "nombre_equipo, fecha_registro, ultimo_uso";

    private static final RowMapper<CredencialHuella> FILA = (rs, fila) -> new CredencialHuella(
            rs.getLong("id_huella"),
            rs.getLong("id_usuario"),
            rs.getString("id_credencial"),
            rs.getString("llave_publica"),
            rs.getLong("contador_firmas"),
            rs.getString("nombre_equipo"),
            Sql.instante(rs.getTimestamp("fecha_registro")),
            Sql.instante(rs.getTimestamp("ultimo_uso")));

    private final JdbcTemplate jdbc;

    public CredencialHuellaJdbcAdapter(DataSource negociosDataSource) {
        this.jdbc = new JdbcTemplate(negociosDataSource);
    }

    @Override
    public CredencialHuella guardar(CredencialHuella c) {
        long id = Sql.insertar(jdbc, "INSERT INTO credencial_huella (id_usuario, id_credencial, llave_publica, "
                        + "contador_firmas, nombre_equipo, fecha_registro) VALUES (?, ?, ?, ?, ?, ?)",
                c.idUsuario(), c.idCredencial(), c.llavePublica(), c.contadorFirmas(), c.nombreEquipo(),
                Sql.marca(c.fechaRegistro()));
        return c.conId(id);
    }

    @Override
    public List<CredencialHuella> listar() {
        return jdbc.query("SELECT " + COLUMNAS + " FROM credencial_huella ORDER BY id_usuario, id_huella", FILA);
    }

    @Override
    public List<CredencialHuella> deUsuario(Long idUsuario) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM credencial_huella WHERE id_usuario = ? ORDER BY id_huella",
                FILA, idUsuario);
    }

    @Override
    public Optional<CredencialHuella> buscarPorIdCredencial(String idCredencial) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM credencial_huella WHERE id_credencial = ?", FILA,
                idCredencial).stream().findFirst();
    }

    @Override
    public void registrarUso(Long idHuella, long contadorFirmas, Instant ahora) {
        jdbc.update("UPDATE credencial_huella SET contador_firmas = ?, ultimo_uso = ? WHERE id_huella = ?",
                contadorFirmas, Sql.marca(ahora), idHuella);
    }

    @Override
    public boolean quitar(Long idHuella) {
        return jdbc.update("DELETE FROM credencial_huella WHERE id_huella = ?", idHuella) > 0;
    }
}
