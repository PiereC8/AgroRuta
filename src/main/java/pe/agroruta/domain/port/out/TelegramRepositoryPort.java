package pe.agroruta.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import pe.agroruta.domain.model.AvisoTelegram;
import pe.agroruta.domain.model.ConexionTelegram;

/** Códigos, chats y avisos de Telegram (en la base de la plataforma). */
public interface TelegramRepositoryPort {

    void guardarCodigo(String hashCodigo, ConexionTelegram conexion, Instant fechaExpiracion);

    /** Marca el código como usado y dice de quién era; vacío si no existe, ya se usó o venció. */
    Optional<ConexionTelegram> usarCodigo(String hashCodigo, Instant ahora);

    /** Guarda (o cambia) el chat del conductor. */
    void conectar(ConexionTelegram conexion, long chatId, Instant ahora);

    Optional<Long> chatDe(ConexionTelegram conexion);

    /** Ids de los conductores del negocio que tienen Telegram conectado. */
    List<Long> conectados(String identificadorNegocio);

    void desconectar(ConexionTelegram conexion);

    /** Quita todas las conexiones de un chat (el conductor escribió /salir). Devuelve cuántas quitó. */
    int desconectarChat(long chatId);

    /** Guarda el viaje mandado; si se vuelve a mandar el mismo envío, empieza de nuevo sin «Recibido». */
    void registrarAviso(String identificadorNegocio, AvisoTelegram aviso);

    Optional<AvisoTelegram> aviso(String identificadorNegocio, Long idEnvio);

    void marcarRecibido(String identificadorNegocio, Long idEnvio, Instant ahora);

    List<AvisoTelegram> avisosDesde(String identificadorNegocio, Instant desde);
}
