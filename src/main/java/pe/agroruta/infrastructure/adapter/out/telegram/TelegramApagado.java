package pe.agroruta.infrastructure.adapter.out.telegram;

/*
 * TELEGRAM. ADAPTADOR DE SALIDA para cuando no hay TELEGRAM_BOT_TOKEN (patrón Null Object): todo sigue por WhatsApp.
 */

import pe.agroruta.domain.model.ResultadoTelegram;
import pe.agroruta.domain.port.out.TelegramPort;

public class TelegramApagado implements TelegramPort {

    @Override
    public boolean activo() {
        return false;
    }

    @Override
    public String enlaceDeInicio(String codigo) {
        throw new IllegalStateException("Telegram no está activado");
    }

    @Override
    public ResultadoTelegram enviarViaje(long chatId, String texto, String urlViaje, String datosRecibido) {
        return ResultadoTelegram.NO_DISPONIBLE;
    }

    @Override
    public void enviarTexto(long chatId, String texto) {
        // Sin bot no hay a quién escribir.
    }

    @Override
    public void responderBoton(String idBoton, String texto) {
        // Sin bot no hay botones.
    }
}
