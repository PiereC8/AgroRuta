package pe.agroruta.domain.model;

/** Cómo terminó un mensaje al conductor. */
public enum ResultadoTelegram {
    ENVIADO,
    /** El conductor bloqueó el bot o borró su cuenta: hay que desconectarlo y volver a WhatsApp. */
    CHAT_NO_DISPONIBLE,
    /** Telegram no respondió: se usa WhatsApp esta vez, sin desconectar a nadie. */
    NO_DISPONIBLE
}
