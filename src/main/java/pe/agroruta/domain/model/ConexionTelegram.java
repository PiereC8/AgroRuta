package pe.agroruta.domain.model;

/** A qué conductor de qué negocio corresponde un código de conexión o un chat. */
public record ConexionTelegram(String identificadorNegocio, Long idTransportista) {
}
