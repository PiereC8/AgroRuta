package pe.agroruta.infrastructure.adapter.out.persistence;

/*
 * VÍAS BLOQUEADAS. ADAPTADOR DE SALIDA: reportes en la base de la plataforma (V8__via_bloqueada.sql).
 */

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.Coordenada;
import pe.agroruta.domain.model.TipoVia;
import pe.agroruta.domain.model.ViaBloqueada;
import pe.agroruta.domain.port.out.ViaBloqueadaRepositoryPort;

public class ViaBloqueadaJdbcAdapter implements ViaBloqueadaRepositoryPort {

    private static final String COLUMNAS = "id_via, identificador_negocio, latitud, longitud, tipo_via, descripcion, "
            + "origen, id_envio, reportado_por, fecha_reporte, fecha_vence";

    private static final RowMapper<ViaBloqueada> FILA = (rs, fila) -> new ViaBloqueada(rs.getLong("id_via"),
            rs.getString("identificador_negocio"),
            new Coordenada(rs.getDouble("latitud"), rs.getDouble("longitud")),
            TipoVia.valueOf(rs.getString("tipo_via")), rs.getString("descripcion"),
            ViaBloqueada.Origen.valueOf(rs.getString("origen")),
            rs.getObject("id_envio") == null ? null : rs.getLong("id_envio"), rs.getString("reportado_por"),
            Sql.instante(rs.getTimestamp("fecha_reporte")), Sql.instante(rs.getTimestamp("fecha_vence")));

    private final JdbcTemplate jdbc;

    public ViaBloqueadaJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ViaBloqueada guardar(ViaBloqueada v) {
        long id = Sql.insertar(jdbc, "INSERT INTO via_bloqueada (identificador_negocio, latitud, longitud, tipo_via, "
                        + "descripcion, origen, id_envio, reportado_por, fecha_reporte, fecha_vence) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                v.identificadorNegocio(), v.punto().latitud(), v.punto().longitud(), v.tipo().name(),
                v.descripcion(), v.origen().name(), v.idEnvio(), v.reportadoPor(), Sql.marca(v.fechaReporte()),
                Sql.marca(v.fechaVence()));
        return v.conId(id);
    }

    @Override
    public List<ViaBloqueada> vigentes(Instant ahora) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM via_bloqueada WHERE fecha_vence > ? AND fecha_retiro IS NULL "
                + "ORDER BY fecha_reporte DESC LIMIT 500", FILA, Sql.marca(ahora));
    }

    @Override
    public Optional<ViaBloqueada> buscar(Long idVia) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM via_bloqueada WHERE id_via = ? AND fecha_retiro IS NULL",
                FILA, idVia).stream().findFirst();
    }

    @Override
    public void retirar(Long idVia, Instant ahora) {
        jdbc.update("UPDATE via_bloqueada SET fecha_retiro = ? WHERE id_via = ?", Sql.marca(ahora), idVia);
    }

    @Override
    public int contarDesde(String identificadorNegocio, Instant desde) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM via_bloqueada WHERE identificador_negocio = ? "
                + "AND fecha_reporte >= ?", Integer.class, identificadorNegocio, Sql.marca(desde));
        return total == null ? 0 : total;
    }
}
