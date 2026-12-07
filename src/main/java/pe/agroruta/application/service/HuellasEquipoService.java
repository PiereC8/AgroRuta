package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import pe.agroruta.domain.model.ConflictoDominioException;
import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.model.CredencialesInvalidasException;
import pe.agroruta.domain.model.DesafioHuella;
import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.MiembroEquipo;
import pe.agroruta.domain.model.RecursoNoEncontradoException;
import pe.agroruta.domain.model.ReglasHuella;
import pe.agroruta.domain.port.in.HuellasEquipoUseCase;
import pe.agroruta.domain.port.out.CredencialHuellaRepositoryPort;
import pe.agroruta.domain.port.out.DesafioHuellaPort;
import pe.agroruta.domain.port.out.EquipoRepositoryPort;
import pe.agroruta.domain.port.out.GeneradorTokenPort;
import pe.agroruta.domain.port.out.VerificadorHuellaPort;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.LlaveRegistrada;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaRegistro;

/**
 * Registro de huellas desde Equipo. La persona pone su dedo en el equipo donde se abre la pantalla; Windows Hello
 * crea una llave y aquí se guarda solo la parte pública.
 */
public class HuellasEquipoService implements HuellasEquipoUseCase {

    private static final String NO_SE_REGISTRO = "No pudimos registrar la huella. Vuelve a intentarlo.";

    private final CredencialHuellaRepositoryPort credenciales;
    private final DesafioHuellaPort desafios;
    private final VerificadorHuellaPort verificador;
    private final EquipoRepositoryPort equipo;
    private final GeneradorTokenPort generador;
    private final Clock reloj;

    public HuellasEquipoService(CredencialHuellaRepositoryPort credenciales, DesafioHuellaPort desafios,
                                VerificadorHuellaPort verificador, EquipoRepositoryPort equipo,
                                GeneradorTokenPort generador, Clock reloj) {
        this.credenciales = credenciales;
        this.desafios = desafios;
        this.verificador = verificador;
        this.equipo = equipo;
        this.generador = generador;
        this.reloj = reloj;
    }

    @Override
    public OpcionesRegistro opcionesRegistro(String identificadorNegocio, Long idUsuario) {
        MiembroEquipo miembro = equipo.buscar(idUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe esa persona en el equipo."));
        if (!miembro.activo()) {
            throw new DominioException("Activa la cuenta antes de registrar su huella.");
        }
        List<String> registradas = idsDe(idUsuario);
        Instant ahora = reloj.instant();
        DesafioHuella desafio = new DesafioHuella(generador.nuevoToken(), DesafioHuella.Tipo.REGISTRO,
                identificadorNegocio, idUsuario, miembro.nombreUsuario(), verificador.nuevoDesafio(),
                ahora.plus(ReglasHuella.VIGENCIA));
        desafios.guardar(desafio, ahora);
        return new OpcionesRegistro(desafio.idDesafio(), desafio.desafio(), verificador.dominio(),
                ReglasHuella.identificadorPersona(idUsuario), miembro.nombreUsuario(), registradas);
    }

    @Override
    public CredencialHuella registrar(String identificadorNegocio, String idDesafio, String nombreEquipo,
                                      RespuestaRegistro respuesta) {
        Instant ahora = reloj.instant();
        DesafioHuella desafio = desafios.tomar(idDesafio)
                .filter(d -> d.sirvePara(DesafioHuella.Tipo.REGISTRO, identificadorNegocio, ahora))
                .orElseThrow(() -> new DominioException(ReglasHuella.DESAFIO_VENCIDO));
        idsDe(desafio.idUsuario());

        LlaveRegistrada llave;
        try {
            llave = verificador.verificarRegistro(desafio.desafio(), respuesta);
        } catch (CredencialesInvalidasException e) {
            // Aquí no es un login fallido: un 401 sacaría al Dueño de su sesión.
            throw new DominioException(NO_SE_REGISTRO);
        }
        if (credenciales.buscarPorIdCredencial(llave.idCredencial()).isPresent()) {
            throw new ConflictoDominioException("Este equipo ya está registrado.");
        }
        return credenciales.guardar(CredencialHuella.nueva(desafio.idUsuario(), llave.idCredencial(),
                llave.llavePublica(), llave.contadorFirmas(), nombreEquipo, ahora));
    }

    @Override
    public List<CredencialHuella> listar() {
        return credenciales.listar();
    }

    @Override
    public void quitar(Long idHuella) {
        if (!credenciales.quitar(idHuella)) {
            throw new RecursoNoEncontradoException("Ese equipo ya no tiene huella registrada.");
        }
    }

    /** Los equipos que ya tiene la persona; si llegó al máximo, no deja registrar otro. */
    private List<String> idsDe(Long idUsuario) {
        List<CredencialHuella> suyas = credenciales.deUsuario(idUsuario);
        if (suyas.size() >= ReglasHuella.MAXIMO_POR_USUARIO) {
            throw new ConflictoDominioException(ReglasHuella.DEMASIADOS_EQUIPOS);
        }
        return suyas.stream().map(CredencialHuella::idCredencial).toList();
    }
}
