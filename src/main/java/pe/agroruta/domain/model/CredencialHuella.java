package pe.agroruta.domain.model;

import java.time.Instant;

/**
 * Un equipo (laptop con Windows Hello, celular) con el que una persona puede entrar usando su huella.
 * Solo se guarda la llave pública: la huella y la llave privada nunca salen del equipo.
 *
 * @param idCredencial   identificador que da el equipo, en base64url
 * @param llavePublica   datos de la llave pública (WebAuthn «attested credential data»), en base64url
 * @param contadorFirmas cuántas veces firmó el equipo; si retrocede, la llave pudo ser copiada
 */
public record CredencialHuella(Long idHuella, Long idUsuario, String idCredencial, String llavePublica,
                               long contadorFirmas, String nombreEquipo, Instant fechaRegistro, Instant ultimoUso) {

    public static CredencialHuella nueva(Long idUsuario, String idCredencial, String llavePublica, long contadorFirmas,
                                         String nombreEquipo, Instant ahora) {
        return new CredencialHuella(null, idUsuario, idCredencial, llavePublica, contadorFirmas,
                ReglasHuella.nombreEquipo(nombreEquipo), ahora, null);
    }

    public CredencialHuella conId(Long id) {
        return new CredencialHuella(id, idUsuario, idCredencial, llavePublica, contadorFirmas, nombreEquipo,
                fechaRegistro, ultimoUso);
    }

    public CredencialHuella conUso(long contador, Instant ahora) {
        return new CredencialHuella(idHuella, idUsuario, idCredencial, llavePublica, contador, nombreEquipo,
                fechaRegistro, ahora);
    }
}
