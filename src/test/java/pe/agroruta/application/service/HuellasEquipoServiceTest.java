package pe.agroruta.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.agroruta.application.service.EquipoServiceTest.EquipoEnMemoria;
import pe.agroruta.application.service.HuellasFalsas.CredencialesEnMemoria;
import pe.agroruta.application.service.HuellasFalsas.VerificadorFalso;
import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.MiembroEquipo;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ReglasHuella;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.in.HuellasEquipoUseCase.OpcionesRegistro;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaRegistro;
import pe.agroruta.infrastructure.adapter.out.seguridad.DesafiosHuellaEnMemoria;

/** El Dueño registra en Equipo el equipo con el que cada persona entrará con su huella. */
class HuellasEquipoServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-06T15:00:00Z");
    private static final String NEGOCIO = "chacra_demo";

    private final CredencialesEnMemoria credenciales = new CredencialesEnMemoria();
    private final EquipoEnMemoria equipo = new EquipoEnMemoria();
    private final RelojMutable reloj = new RelojMutable(T0);
    private HuellasEquipoService servicio;

    @BeforeEach
    void preparar() {
        equipo.miembros.add(new MiembroEquipo(1L, "dueno.demo", Rol.DUENO, null, false, true));
        equipo.miembros.add(new MiembroEquipo(2L, "ana", Rol.OPERADOR, null, false, true));
        equipo.miembros.add(new MiembroEquipo(3L, "luis", Rol.OPERADOR, null, false, false));
        servicio = new HuellasEquipoService(credenciales, new DesafiosHuellaEnMemoria(), new VerificadorFalso(),
                equipo, new Falsos.GeneradorTokenFalso(), reloj);
    }

    private CredencialHuella registrar(Long idUsuario, String equipoNombre, String atestacion) {
        OpcionesRegistro opciones = servicio.opcionesRegistro(NEGOCIO, idUsuario);
        return servicio.registrar(NEGOCIO, opciones.idDesafio(), equipoNombre,
                new RespuestaRegistro(atestacion, VerificadorFalso.firma(opciones.desafio())));
    }

    @Test
    void registra_el_equipo_y_guarda_solo_la_llave_publica() {
        OpcionesRegistro opciones = servicio.opcionesRegistro(NEGOCIO, 2L);
        assertThat(opciones.nombreUsuario()).isEqualTo("ana");
        assertThat(opciones.dominio()).isEqualTo("localhost");
        assertThat(opciones.idUsuarioHuella()).isEqualTo(ReglasHuella.identificadorPersona(2L)).doesNotContain("ana");
        assertThat(opciones.excluir()).isEmpty();

        CredencialHuella guardada = servicio.registrar(NEGOCIO, opciones.idDesafio(), "  Laptop   de Ana ",
                new RespuestaRegistro("a1", VerificadorFalso.firma(opciones.desafio())));

        assertThat(guardada.idUsuario()).isEqualTo(2L);
        assertThat(guardada.idCredencial()).isEqualTo("cred-a1");
        assertThat(guardada.llavePublica()).isEqualTo("llave-a1");
        assertThat(guardada.nombreEquipo()).isEqualTo("Laptop de Ana");
        assertThat(guardada.fechaRegistro()).isEqualTo(T0);
        assertThat(servicio.listar()).containsExactly(guardada);
        assertThat(servicio.opcionesRegistro(NEGOCIO, 2L).excluir()).containsExactly("cred-a1");
    }

    @Test
    void el_desafio_sirve_una_vez_en_su_negocio_y_antes_de_vencer() {
        OpcionesRegistro opciones = servicio.opcionesRegistro(NEGOCIO, 2L);
        RespuestaRegistro respuesta = new RespuestaRegistro("a1", VerificadorFalso.firma(opciones.desafio()));

        assertThatThrownBy(() -> servicio.registrar("otro_negocio", opciones.idDesafio(), null, respuesta))
                .hasMessage(ReglasHuella.DESAFIO_VENCIDO);
        // Ya se gastó, aunque fuera en el negocio equivocado.
        assertThatThrownBy(() -> servicio.registrar(NEGOCIO, opciones.idDesafio(), null, respuesta))
                .hasMessage(ReglasHuella.DESAFIO_VENCIDO);

        OpcionesRegistro otra = servicio.opcionesRegistro(NEGOCIO, 2L);
        reloj.avanzar(ReglasHuella.VIGENCIA.plus(Duration.ofSeconds(1)));
        assertThatThrownBy(() -> servicio.registrar(NEGOCIO, otra.idDesafio(), null,
                new RespuestaRegistro("a1", VerificadorFalso.firma(otra.desafio()))))
                .hasMessage(ReglasHuella.DESAFIO_VENCIDO);
        assertThat(credenciales.credenciales).isEmpty();
    }

    @Test
    void una_firma_que_no_cuadra_no_registra_y_no_cierra_la_sesion_del_dueno() {
        OpcionesRegistro opciones = servicio.opcionesRegistro(NEGOCIO, 2L);

        assertThatThrownBy(() -> servicio.registrar(NEGOCIO, opciones.idDesafio(), null,
                new RespuestaRegistro("a1", "firma:otra-cosa")))
                .isExactlyInstanceOf(DominioException.class)
                .hasMessageContaining("No pudimos registrar");
        assertThat(credenciales.credenciales).isEmpty();
    }

    @Test
    void no_repite_un_equipo_ni_pasa_del_maximo_por_persona() {
        CredencialHuella primera = registrar(2L, "Laptop", "a1");
        credenciales.credenciales.clear();
        credenciales.credenciales.add(primera.conId(99L).conUso(0, T0));
        // El mismo equipo para otra persona: el navegador lo evita, y aquí también.
        assertThatThrownBy(() -> registrar(1L, "Laptop", "a1"))
                .isInstanceOf(ConflictoDominioException.class).hasMessageContaining("ya está registrado");

        for (int i = 2; i <= ReglasHuella.MAXIMO_POR_USUARIO; i++) {
            registrar(2L, "Equipo " + i, "a" + i);
        }
        assertThatThrownBy(() -> servicio.opcionesRegistro(NEGOCIO, 2L))
                .isInstanceOf(ConflictoDominioException.class).hasMessage(ReglasHuella.DEMASIADOS_EQUIPOS);
    }

    @Test
    void solo_para_personas_activas_del_equipo() {
        assertThatThrownBy(() -> servicio.opcionesRegistro(NEGOCIO, 3L)).hasMessageContaining("Activa la cuenta");
        assertThatThrownBy(() -> servicio.opcionesRegistro(NEGOCIO, 404L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void quita_un_equipo() {
        CredencialHuella guardada = registrar(2L, "Laptop", "a1");

        servicio.quitar(guardada.idHuella());

        assertThat(servicio.listar()).isEmpty();
        assertThatThrownBy(() -> servicio.quitar(guardada.idHuella())).isInstanceOf(RecursoNoEncontradoException.class);
    }
}
