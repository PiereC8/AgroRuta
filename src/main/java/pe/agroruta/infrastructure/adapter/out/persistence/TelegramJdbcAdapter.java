package pe.agroruta.infrastructure.adapter.out.persistence;

/*
 * TELEGRAM. ADAPTADOR DE SALIDA: códigos, chats y avisos en la base de la plataforma (V7__telegram.sql).
 */

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.ConexionTelegram;
import pe.agroruta.domain.port.out.TelegramRepositoryPort;

public class TelegramJdbcAdapter implements TelegramRepositoryPort {

    private static final RowMapper<AvisoTelegram> FILA_AVISO = (rs, fila) -> new AvisoTelegram(
            rs.getLong("id_envio"), rs.getLong("id_transportista"), rs.getLong("chat_id"),
            Sql.instante(rs.getTimestamp("fecha_enviado")), Sql.instante(rs.getTimestamp("fecha_recibido")));

    private final JdbcTemplate jdbc;

    public TelegramJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void guardarCodigo(String hashCodigo, ConexionTelegram conexion, Instant fechaExpiracion) {
        jdbc.update("INSERT INTO codigo_telegram (hash_codigo, identificador_negocio, id_transportista, "
                        + "fecha_expiracion) VALUES (?, ?, ?, ?)", hashCodigo, conexion.identificadorNegocio(),
                conexion.idTransportista(), Sql.marca(fechaExpiracion));
    }

    @Override
    public Optional<ConexionTelegram> usarCodigo(String hashCodigo, Instant ahora) {
        // Se marca como usado solo si estaba sin usar y vigente: si dos llegan a la vez, solo uno lo consigue.
        int usados = jdbc.update("UPDATE codigo_telegram SET codigo_usado = TRUE WHERE hash_codigo = ? "
                + "AND codigo_usado = FALSE AND fecha_expiracion > ?", hashCodigo, Sql.marca(ahora));
        if (usados == 0) {
            return Optional.empty();
        }
        return jdbc.query("SELECT identificador_negocio, id_transportista FROM codigo_telegram WHERE hash_codigo = ?",
                (rs, fila) -> new ConexionTelegram(rs.getString("identificador_negocio"),
                        rs.getLong("id_transportista")), hashCodigo).stream().findFirst();
    }

    @Override
    public void conectar(ConexionTelegram conexion, long chatId, Instant ahora) {
        jdbc.update("INSERT INTO conexion_telegram (identificador_negocio, id_transportista, chat_id, fecha_conexion) "
                        + "VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE chat_id = VALUES(chat_id), "
                        + "fecha_conexion = VALUES(fecha_conexion)",
                conexion.identificadorNegocio(), conexion.idTransportista(), chatId, Sql.marca(ahora));
    }

    @Override
    public Optional<Long> chatDe(ConexionTelegram conexion) {
        return jdbc.queryForList("SELECT chat_id FROM conexion_telegram WHERE identificador_negocio = ? "
                        + "AND id_transportista = ?", Long.class, conexion.identificadorNegocio(),
                conexion.idTransportista()).stream().findFirst();
    }

    @Override
    public List<Long> conectados(String identificadorNegocio) {
        return jdbc.queryForList("SELECT id_transportista FROM conexion_telegram WHERE identificador_negocio = ?",
                Long.class, identificadorNegocio);
    }

    @Override
    public void desconectar(ConexionTelegram conexion) {
        jdbc.update("DELETE FROM conexion_telegram WHERE identificador_negocio = ? AND id_transportista = ?",
                conexion.identificadorNegocio(), conexion.idTransportista());
    }

    @Override
    public int desconectarChat(long chatId) {
        return jdbc.update("DELETE FROM conexion_telegram WHERE chat_id = ?", chatId);
    }

    @Override
    public void registrarAviso(String identificadorNegocio, AvisoTelegram aviso) {
        jdbc.update("INSERT INTO aviso_telegram (identificador_negocio, id_envio, id_transportista, chat_id, "
                        + "fecha_enviado, fecha_recibido) VALUES (?, ?, ?, ?, ?, NULL) ON DUPLICATE KEY UPDATE "
                        + "id_transportista = VALUES(id_transportista), chat_id = VALUES(chat_id), "
                        + "fecha_enviado = VALUES(fecha_enviado), fecha_recibido = NULL",
                identificadorNegocio, aviso.idEnvio(), aviso.idTransportista(), aviso.chatId(),
                Sql.marca(aviso.fechaEnviado()));
    }

    @Override
    public Optional<AvisoTelegram> aviso(String identificadorNegocio, Long idEnvio) {
        return jdbc.query("SELECT id_envio, id_transportista, chat_id, fecha_enviado, fecha_recibido "
                        + "FROM aviso_telegram WHERE identificador_negocio = ? AND id_envio = ?", FILA_AVISO,
                identificadorNegocio, idEnvio).stream().findFirst();
    }

    @Override
    public void marcarRecibido(String identificadorNegocio, Long idEnvio, Instant ahora) {
        jdbc.update("UPDATE aviso_telegram SET fecha_recibido = ? WHERE identificador_negocio = ? AND id_envio = ? "
                + "AND fecha_recibido IS NULL", Sql.marca(ahora), identificadorNegocio, idEnvio);
    }

    @Override
    public List<AvisoTelegram> avisosDesde(String identificadorNegocio, Instant desde) {
        return jdbc.query("SELECT id_envio, id_transportista, chat_id, fecha_enviado, fecha_recibido "
                        + "FROM aviso_telegram WHERE identificador_negocio = ? AND fecha_enviado >= ? "
                        + "ORDER BY fecha_enviado DESC", FILA_AVISO, identificadorNegocio, Sql.marca(desde));
    }
}
