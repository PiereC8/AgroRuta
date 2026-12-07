package pe.agroruta.domain.model;

/**
 * Lo que escribió o pulsó alguien en el chat del bot. Si {@code idBoton} no es nulo, pulsó un botón y
 * {@code datosBoton} dice cuál; si no, escribió {@code texto}.
 */
public record MensajeTelegram(long chatId, String texto, String idBoton, String datosBoton) {

    public boolean esBoton() {
        return idBoton != null;
    }
}
