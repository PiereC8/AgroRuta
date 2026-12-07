package pe.agroruta.domain.port.in;

import java.util.List;

import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaEntrada;

/**
 * RFF-01 con huella: entrar sin contraseña poniendo el dedo en un equipo registrado. Emite el mismo token que el
 * login con clave y respeta el bloqueo y la sesión única. No pide el código por correo del Dueño: la huella ya es
 * el segundo factor (el equipo que se tiene y el dedo).
 */
public interface EntrarConHuellaUseCase {

    OpcionesEntrada opciones(String identificadorNegocio, String nombreUsuario);

    IniciarSesionUseCase.Resultado entrar(String identificadorNegocio, String idDesafio, RespuestaEntrada respuesta);

    /** @param permitidas equipos de la persona con los que puede firmar */
    record OpcionesEntrada(String idDesafio, String desafio, String dominio, List<String> permitidas) {
    }
}
