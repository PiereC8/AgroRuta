package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.Falsos.NegociosEnMemoria;
import pe.agroruta.application.service.Falsos.UsuariosEnMemoria;
import pe.agroruta.application.service.HuellasFalsas.CredencialesEnMemoria;
import pe.agroruta.application.service.HuellasFalsas.VerificadorFalso;
import pe.agroruta.application.service.VerificarCodigoServiceTest.SesionesEnMemoria;
import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.HuellaNoValidaException;
import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.Plan;
import pe.agroruta.domain.model.ReglasHuella;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.model.SesionAbiertaException;
import pe.agroruta.domain.model.Usuario;
import pe.agroruta.domain.port.in.EntrarConHuellaUseCase.OpcionesEntrada;
import pe.agroruta.domain.port.in.IniciarSesionUseCase.Resultado;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaEntrada;
import pe.agroruta.infrastructure.adapter.out.seguridad.DesafiosHuellaEnMemoria;

/** Entrar con huella: mismo token y mismas reglas de cuenta que con la contraseña, sin el código por correo. */
class EntrarConHuellaServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-06T15:00:00Z");
    private static final String NEGOCIO = "chacra_demo";

    private final UsuariosEnMemoria usuarios = new UsuariosEnMemoria();
    private final NegociosEnMemoria negocios = new NegociosEnMemoria(new ArrayList<>());
    private final CredencialesEnMemoria credenciales = new CredencialesEnMemoria();
    private final SesionesEnMemoria sesiones = new SesionesEnMemoria();
    private final RelojMutable reloj = new RelojMutable(T0);
    private EntrarConHuellaService servicio;
    private Usuario dueno;

    @BeforeEach
    void preparar() {
        negocios.guardar(Negocio.nuevo(NEGOCIO, "Chacra Demo", Plan.CHACRA));
        dueno = usuarios.guardar(NEGOCIO, Usuario.nuevo("dueno.demo", "hash:clave-segura-1", Rol.DUENO));
        usuarios.guardar(NEGOCIO, Usuario.nuevo("ana", "hash:clave-segura-2", Rol.OPERADOR));
        credenciales.guardar(CredencialHuella.nueva(dueno.idUsuario(), "cred-laptop", "llave", 3, "Laptop", T0));
        servicio = new EntrarConHuellaService(usuarios, negocios, credenciales, new DesafiosHuellaEnMemoria(),
                new VerificadorFalso(), new Falsos.GeneradorTokenFalso(),
                (negocio, nombre, rol) -> "token:" + negocio + ":" + nombre + ":" + rol, sesiones, reloj);
    }

    private static RespuestaEntrada firmada(OpcionesEntrada opciones, String idCredencial) {
        return new RespuestaEntrada(idCredencial, "autenticador", "cliente", VerificadorFalso.firma(opciones.desafio()));
    }

    @Test
    void entra_con_la_huella_sin_codigo_por_correo_y_abre_la_sesion() {
        OpcionesEntrada opciones = servicio.opciones(NEGOCIO, "dueno.demo");
        assertThat(opciones.permitidas()).containsExactly("cred-laptop");
        assertThat(opciones.dominio()).isEqualTo("localhost");

        Resultado resultado = servicio.entrar(NEGOCIO, opciones.idDesafio(), firmada(opciones, "cred-laptop"));

        assertThat(resultado.token()).isEqualTo("token:chacra_demo:dueno.demo:DUENO");
        assertThat(resultado.requiereCodigo()).isFalse();
        assertThat(sesiones.hashes).containsKey("chacra_demo/dueno.demo");
        CredencialHuella usada = credenciales.credenciales.get(0);
        assertThat(usada.contadorFirmas()).isEqualTo(4);
        assertThat(usada.ultimoUso()).isEqualTo(T0);
    }

    @Test
    void sin_huella_registrada_responde_igual_exista_o_no_la_cuenta() {
        assertThatThrownBy(() -> servicio.opciones(NEGOCIO, "ana")).hasMessage(ReglasHuella.SIN_HUELLAS);
        assertThatThrownBy(() -> servicio.opciones(NEGOCIO, "nadie")).hasMessage(ReglasHuella.SIN_HUELLAS);
        assertThatThrownBy(() -> servicio.opciones("no_existe", "dueno.demo")).hasMessage(ReglasHuella.SIN_HUELLAS);
        assertThatThrownBy(() -> servicio.opciones(null, "admin")).isInstanceOf(DominioException.class);
    }

    @Test
    void una_firma_mala_un_equipo_ajeno_o_un_desafio_usado_no_entran() {
        credenciales.guardar(CredencialHuella.nueva(2L, "cred-ana", "llave", 0, "Celular de Ana", T0));

        OpcionesEntrada opciones = servicio.opciones(NEGOCIO, "dueno.demo");
        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, opciones.idDesafio(),
                new RespuestaEntrada("cred-laptop", "a", "c", "firma:otra")))
                .isInstanceOf(HuellaNoValidaException.class);
        // El desafío ya se gastó en el intento anterior.
        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, opciones.idDesafio(), firmada(opciones, "cred-laptop")))
                .isInstanceOf(HuellaNoValidaException.class);

        OpcionesEntrada otra = servicio.opciones(NEGOCIO, "dueno.demo");
        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, otra.idDesafio(), firmada(otra, "cred-ana")))
                .isInstanceOf(HuellaNoValidaException.class);

        OpcionesEntrada vencida = servicio.opciones(NEGOCIO, "dueno.demo");
        reloj.avanzar(ReglasHuella.VIGENCIA);
        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, vencida.idDesafio(), firmada(vencida, "cred-laptop")))
                .isInstanceOf(HuellaNoValidaException.class).hasMessage(HuellaNoValidaException.MENSAJE);
    }

    @Test
    void una_cuenta_bloqueada_o_desactivada_no_entra_y_un_acceso_bueno_limpia_los_fallos() {
        OpcionesEntrada opciones = servicio.opciones(NEGOCIO, "dueno.demo");
        Usuario bloqueado = dueno;
        for (int i = 0; i < Usuario.MAXIMO_INTENTOS_FALLIDOS; i++) {
            bloqueado = bloqueado.conIntentoFallido(T0);
        }
        usuarios.guardar(NEGOCIO, bloqueado);
        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, opciones.idDesafio(), firmada(opciones, "cred-laptop")))
                .isInstanceOf(HuellaNoValidaException.class);

        reloj.avanzar(Usuario.DURACION_BLOQUEO.plus(Duration.ofMinutes(1)));
        OpcionesEntrada despues = servicio.opciones(NEGOCIO, "dueno.demo");
        servicio.entrar(NEGOCIO, despues.idDesafio(), firmada(despues, "cred-laptop"));
        assertThat(usuarios.buscarPorNombre(NEGOCIO, "dueno.demo").orElseThrow().intentosFallidosSesion()).isZero();

        Usuario u = usuarios.buscarPorNombre(NEGOCIO, "dueno.demo").orElseThrow();
        usuarios.guardar(NEGOCIO, new Usuario(u.idUsuario(), u.nombreUsuario(), u.hashClave(), u.rolUsuario(), 0,
                null, false));
        OpcionesEntrada inactivo = servicio.opciones(NEGOCIO, "dueno.demo");
        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, inactivo.idDesafio(), firmada(inactivo, "cred-laptop")))
                .isInstanceOf(HuellaNoValidaException.class);
    }

    @Test
    void respeta_la_sesion_unica() {
        OpcionesEntrada primera = servicio.opciones(NEGOCIO, "dueno.demo");
        servicio.entrar(NEGOCIO, primera.idDesafio(), firmada(primera, "cred-laptop"));

        OpcionesEntrada segunda = servicio.opciones(NEGOCIO, "dueno.demo");
        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, segunda.idDesafio(), firmada(segunda, "cred-laptop")))
                .isInstanceOf(SesionAbiertaException.class);
    }

    @Test
    void un_negocio_desactivado_despues_de_pedir_el_desafio_no_entra() {
        OpcionesEntrada opciones = servicio.opciones(NEGOCIO, "dueno.demo");
        Negocio n = negocios.registrados.get(NEGOCIO);
        negocios.registrados.put(NEGOCIO, new Negocio(n.idNegocio(), n.identificadorNegocio(), n.nombreNegocio(),
                n.planSuscripcion(), false));

        assertThatThrownBy(() -> servicio.entrar(NEGOCIO, opciones.idDesafio(), firmada(opciones, "cred-laptop")))
                .isInstanceOf(HuellaNoValidaException.class);
    }
}
