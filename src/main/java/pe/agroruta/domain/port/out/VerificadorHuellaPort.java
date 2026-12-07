package pe.agroruta.domain.port.out;

import pe.agroruta.domain.model.CredencialHuella;

/**
 * Revisa las respuestas WebAuthn del navegador (la firma que hace el equipo al poner el dedo). Todo viaja en
 * base64url. Si algo no cuadra (desafío, sitio, firma o contador), lanza {@code HuellaNoValidaException}.
 */
public interface VerificadorHuellaPort {

    /** Dominio dueño de las huellas (RP ID), por ejemplo «agroruta.vercel.app». */
    String dominio();

    /** 32 bytes al azar, en base64url. */
    String nuevoDesafio();

    LlaveRegistrada verificarRegistro(String desafio, RespuestaRegistro respuesta);

    /** Devuelve el contador de firmas nuevo. */
    long verificarEntrada(String desafio, CredencialHuella credencial, RespuestaEntrada respuesta);

    /** Lo que devuelve {@code navigator.credentials.create()}. */
    record RespuestaRegistro(String objetoAtestacion, String datosCliente) {
    }

    /** Lo que devuelve {@code navigator.credentials.get()}. */
    record RespuestaEntrada(String idCredencial, String datosAutenticador, String datosCliente, String firma) {
    }

    record LlaveRegistrada(String idCredencial, String llavePublica, long contadorFirmas) {
    }
}
