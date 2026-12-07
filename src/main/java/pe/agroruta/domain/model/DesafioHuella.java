package pe.agroruta.domain.model;

import java.time.Instant;

/**
 * Reto al azar que el equipo debe firmar con la huella. Sirve una sola vez y vence en {@link ReglasHuella#VIGENCIA}.
 *
 * @param idDesafio con qué número lo devuelve el navegador
 * @param desafio   los bytes al azar, en base64url
 * @param idUsuario de quién es la huella que se registra o con la que se entra
 */
public record DesafioHuella(String idDesafio, Tipo tipo, String identificadorNegocio, Long idUsuario,
                            String nombreUsuario, String desafio, Instant vence) {

    /** Registrar un equipo nuevo (desde Equipo) o entrar (desde el login). */
    public enum Tipo { REGISTRO, ENTRADA }

    public boolean sirvePara(Tipo esperado, String negocio, Instant ahora) {
        return tipo == esperado && identificadorNegocio.equals(negocio) && ahora.isBefore(vence);
    }
}
