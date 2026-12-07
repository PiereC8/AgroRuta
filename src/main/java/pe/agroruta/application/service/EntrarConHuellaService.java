package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.DesafioHuella;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.HuellaNoValidaException;
import pe.agroruta.domain.model.ReglasHuella;
import pe.agroruta.domain.model.ReglasSesion;
import pe.agroruta.domain.model.SesionAbiertaException;
import pe.agroruta.domain.model.Usuario;
import pe.agroruta.domain.port.in.EntrarConHuellaUseCase;
import pe.agroruta.domain.port.in.IniciarSesionUseCase.Resultado;
import pe.agroruta.domain.port.out.CredencialHuellaRepositoryPort;
import pe.agroruta.domain.port.out.DesafioHuellaPort;
import pe.agroruta.domain.port.out.EmisorTokenPort;
import pe.agroruta.domain.port.out.GeneradorTokenPort;
import pe.agroruta.domain.port.out.NegocioRepositoryPort;
import pe.agroruta.domain.port.out.SesionUsuarioPort;
import pe.agroruta.domain.port.out.UsuarioRepositoryPort;
import pe.agroruta.domain.port.out.VerificadorHuellaPort;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaEntrada;

/**
 * Entrar con huella. Cómo: pide un desafío para la cuenta, el equipo lo firma al poner el dedo y aquí se revisa la
 * firma con la llave pública guardada. Las reglas de la cuenta son las del login con clave: activa, sin bloqueo y
 * sin otra sesión abierta.
 */
public class EntrarConHuellaService implements EntrarConHuellaUseCase {

    private final UsuarioRepositoryPort usuarios;
    private final NegocioRepositoryPort negocios;
    private final CredencialHuellaRepositoryPort credenciales;
    private final DesafioHuellaPort desafios;
    private final VerificadorHuellaPort verificador;
    private final GeneradorTokenPort generador;
    private final EmisorTokenPort emisor;
    private final SesionUsuarioPort sesiones;
    private final Clock reloj;

    public EntrarConHuellaService(UsuarioRepositoryPort usuarios, NegocioRepositoryPort negocios,
                                  CredencialHuellaRepositoryPort credenciales, DesafioHuellaPort desafios,
                                  VerificadorHuellaPort verificador, GeneradorTokenPort generador,
                                  EmisorTokenPort emisor, SesionUsuarioPort sesiones, Clock reloj) {
        this.usuarios = usuarios;
        this.negocios = negocios;
        this.credenciales = credenciales;
        this.desafios = desafios;
        this.verificador = verificador;
        this.generador = generador;
        this.emisor = emisor;
        this.sesiones = sesiones;
        this.reloj = reloj;
    }

    @Override
    public OpcionesEntrada opciones(String identificadorNegocio, String nombreUsuario) {
        // Un solo mensaje si el negocio o la cuenta no existen o no tienen huella: no revela qué cuentas hay.
        if (!negocioActivo(identificadorNegocio)) {
            throw new DominioException(ReglasHuella.SIN_HUELLAS);
        }
        Usuario usuario = usuarios.buscarPorNombre(identificadorNegocio, nombreUsuario)
                .orElseThrow(() -> new DominioException(ReglasHuella.SIN_HUELLAS));
        List<String> permitidas = credenciales.deUsuario(usuario.idUsuario()).stream()
                .map(CredencialHuella::idCredencial).toList();
        if (permitidas.isEmpty()) {
            throw new DominioException(ReglasHuella.SIN_HUELLAS);
        }
        Instant ahora = reloj.instant();
        DesafioHuella desafio = new DesafioHuella(generador.nuevoToken(), DesafioHuella.Tipo.ENTRADA,
                identificadorNegocio, usuario.idUsuario(), usuario.nombreUsuario(), verificador.nuevoDesafio(),
                ahora.plus(ReglasHuella.VIGENCIA));
        desafios.guardar(desafio, ahora);
        return new OpcionesEntrada(desafio.idDesafio(), desafio.desafio(), verificador.dominio(), permitidas);
    }

    @Override
    public Resultado entrar(String identificadorNegocio, String idDesafio, RespuestaEntrada respuesta) {
        Instant ahora = reloj.instant();
        DesafioHuella desafio = desafios.tomar(idDesafio)
                .filter(d -> d.sirvePara(DesafioHuella.Tipo.ENTRADA, identificadorNegocio, ahora))
                .orElseThrow(HuellaNoValidaException::new);
        if (!negocioActivo(identificadorNegocio)) {
            throw new HuellaNoValidaException();
        }
        CredencialHuella credencial = credenciales.buscarPorIdCredencial(respuesta.idCredencial())
                .filter(c -> c.idUsuario().equals(desafio.idUsuario()))
                .orElseThrow(HuellaNoValidaException::new);
        Usuario usuario = usuarios.buscarPorNombre(identificadorNegocio, desafio.nombreUsuario())
                .filter(u -> u.idUsuario().equals(desafio.idUsuario()))
                .filter(u -> u.usuarioActivo() && !u.estaBloqueado(ahora))
                .orElseThrow(HuellaNoValidaException::new);

        long contador = verificador.verificarEntrada(desafio.desafio(), credencial, respuesta);
        credenciales.registrarUso(credencial.idHuella(), contador, ahora);
        if (usuario.intentosFallidosSesion() > 0 || usuario.fechaBloqueoHasta() != null) {
            usuarios.guardar(identificadorNegocio, usuario.conAccesoExitoso());
        }
        return new Resultado(emitirConSesion(identificadorNegocio, usuario, ahora), usuario.rolUsuario(),
                identificadorNegocio);
    }

    private boolean negocioActivo(String identificadorNegocio) {
        return ReglasHuella.aplicaA(identificadorNegocio)
                && negocios.buscarActivoPorIdentificador(identificadorNegocio).isPresent();
    }

    /** Sesión única, igual que con la contraseña: si la cuenta está abierta en otro dispositivo, no entra. */
    private String emitirConSesion(String identificadorNegocio, Usuario usuario, Instant ahora) {
        if (!ReglasSesion.aplicaA(identificadorNegocio)) {
            return emisor.emitir(identificadorNegocio, usuario.nombreUsuario(), usuario.rolUsuario());
        }
        String sesion = generador.nuevoToken();
        if (!sesiones.abrirSiLibre(identificadorNegocio, usuario.nombreUsuario(), generador.hash(sesion), ahora,
                ReglasSesion.libreAntesDe(ahora))) {
            throw new SesionAbiertaException();
        }
        return emisor.emitir(identificadorNegocio, usuario.nombreUsuario(), usuario.rolUsuario(), sesion);
    }
}
