package pe.agroruta.infrastructure.adapter.out.persistence;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.VigenciaDocumento;
import pe.agroruta.domain.port.out.VigenciaTransportePort;

// Integración (2): guarda la última revisión del SOAT (por vehículo) y de la licencia (por transportista).
public class VigenciaTransporteJdbcAdapter implements VigenciaTransportePort {

    private static final String COLUMNAS =
            "tipo_vigencia, id_registro, detalle, fecha_vence, estado, simulado, revisado_en";

    private static final RowMapper<VigenciaDocumento> FILA = (rs, fila) -> {
        Date vence = rs.getDate("fecha_vence");
        return new VigenciaDocumento(VigenciaDocumento.Tipo.valueOf(rs.getString("tipo_vigencia")),
                rs.getLong("id_registro"), rs.getString("detalle"), vence == null ? null : vence.toLocalDate(),
                rs.getString("estado"), rs.getBoolean("simulado"), rs.getTimestamp("revisado_en").toInstant());
    };

    private final JdbcTemplate jdbc;

    public VigenciaTransporteJdbcAdapter(DataSource negociosDataSource) {
        this.jdbc = new JdbcTemplate(negociosDataSource);
    }

    @Override
    public void guardar(VigenciaDocumento v) {
        jdbc.update("INSERT INTO vigencia_transporte (" + COLUMNAS + ") VALUES (?, ?, ?, ?, ?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE detalle = VALUES(detalle), fecha_vence = VALUES(fecha_vence), "
                        + "estado = VALUES(estado), simulado = VALUES(simulado), revisado_en = VALUES(revisado_en)",
                v.tipo().name(), v.idRegistro(), v.detalle(), v.vence() == null ? null : Date.valueOf(v.vence()),
                v.estado(), v.simulado(), Timestamp.from(v.revisadoEn()));
    }

    @Override
    public Optional<VigenciaDocumento> buscar(VigenciaDocumento.Tipo tipo, Long idRegistro) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM vigencia_transporte WHERE tipo_vigencia = ? "
                + "AND id_registro = ?", FILA, tipo.name(), idRegistro).stream().findFirst();
    }

    @Override
    public Map<Long, VigenciaDocumento> todas(VigenciaDocumento.Tipo tipo) {
        Map<Long, VigenciaDocumento> todas = new LinkedHashMap<>();
        jdbc.query("SELECT " + COLUMNAS + " FROM vigencia_transporte WHERE tipo_vigencia = ?", FILA, tipo.name())
                .forEach(v -> todas.put(v.idRegistro(), v));
        return todas;
    }
}
