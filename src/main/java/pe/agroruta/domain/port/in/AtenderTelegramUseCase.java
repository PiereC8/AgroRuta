package pe.agroruta.domain.port.in;

import pe.agroruta.domain.model.MensajeTelegram;

/** Lo que pasa cuando alguien escribe al bot o pulsa uno de sus botones (/start código, /salir, «Recibido»). */
public interface AtenderTelegramUseCase {

    void atender(MensajeTelegram mensaje);
}
