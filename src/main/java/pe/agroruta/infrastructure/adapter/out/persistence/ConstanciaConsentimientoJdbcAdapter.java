package pe.agroruta.infrastructure.adapter.out.persistence;

import java.util.List;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.ConstanciaConsentimiento;
import pe.agroruta.domain.model.MedioConsentimiento;
import pe.agroruta.domain.port.out.ConstanciaConsentimientoPort;

// DNI/RUC (Ley 29733): guarda las constancias de autorización en MySQL (tabla de V25). Solo INSERT y SELECT.
public class ConstanciaConsentimientoJdbcAdapter implements ConstanciaConsentimientoPort {

    private static final RowMapper<ConstanciaConsentimiento> FILA = (rs, fila) -> new ConstanciaConsentimiento(
            rs.getLong("id_constancia"),
            rs.getLong("id_comprador"),
            rs.getString("documento"),
            ConstanciaConsentimiento.Accion.valueOf(rs.getString("accion")),
            rs.getString("version_texto"),
            rs.getString("texto"),
            MedioConsentimiento.valueOf(rs.getString("medio")),
            rs.getString("registrada_por"),
            Sql.instante(rs.getTimestamp("registrada_en")));

    private final JdbcTemplate jdbc;

    public ConstanciaConsentimientoJdbcAdapter(DataSource negociosDataSource) {
        this.jdbc = new JdbcTemplate(negociosDataSource);
    }

    @Override
    public void guardar(ConstanciaConsentimiento c) {
        jdbc.update("INSERT INTO constancia_consentimiento (id_comprador, documento, accion, version_texto, texto, "
                        + "medio, registrada_por, registrada_en) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                c.idComprador(), c.documento(), c.accion().name(), c.versionTexto(), c.texto(), c.medio().name(),
                c.registradaPor(), Sql.marca(c.registradaEn()));
    }

    @Override
    public List<ConstanciaConsentimiento> deComprador(Long idComprador) {
        return jdbc.query("SELECT id_constancia, id_comprador, documento, accion, version_texto, texto, medio, "
                + "registrada_por, registrada_en FROM constancia_consentimiento WHERE id_comprador = ? "
                + "ORDER BY registrada_en DESC, id_constancia DESC", FILA, idComprador);
    }
}
