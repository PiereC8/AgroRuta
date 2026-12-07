package pe.agroruta.domain.model;

import java.time.Instant;

/** El enlace «t.me/…?start=código» que conecta a un conductor con el bot, y hasta cuándo sirve. */
public record EnlaceTelegram(String url, Instant fechaExpiracion) {
}
