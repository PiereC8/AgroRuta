package pe.agroruta.domain.port.out;

import pe.agroruta.domain.model.ResultadoTelegram;

/** El bot de Telegram (o su versión apagada, sin token). Nunca lanza error al enviar: lo dice en el resultado. */
public interface TelegramPort {

    /** false si no hay token: todo sigue por WhatsApp, como antes. */
    boolean activo();

    /** El enlace que abre el bot con el código ya puesto («t.me/bot?start=código»). */
    String enlaceDeInicio(String codigo);

    /** Mensaje con dos botones: «Abrir mi viaje» (abre {@code urlViaje}) y «Recibido» (manda {@code datosRecibido}). */
    ResultadoTelegram enviarViaje(long chatId, String texto, String urlViaje, String datosRecibido);

    void enviarTexto(long chatId, String texto);

    /** Responde al botón pulsado (Telegram muestra el texto como aviso breve). */
    void responderBoton(String idBoton, String texto);
}
