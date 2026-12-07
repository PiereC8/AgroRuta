package pe.agroruta.infrastructure.adapter.in.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.port.in.EntrarConHuellaUseCase;
import pe.agroruta.domain.port.in.EntrarConHuellaUseCase.OpcionesEntrada;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaEntrada;
import pe.agroruta.infrastructure.adapter.in.web.AuthController.LoginRespuesta;
import pe.agroruta.infrastructure.config.TenantContext;

/** Login con huella: pedir el desafío y entregar la firma del equipo. Público, como /api/auth/login. */
@RestController
@RequestMapping("/api/auth/huella")
public class HuellaAccesoController {

    private final EntrarConHuellaUseCase entrar;

    public HuellaAccesoController(EntrarConHuellaUseCase entrar) {
        this.entrar = entrar;
    }

    @PostMapping("/opciones")
    public OpcionesEntrada opciones(@Valid @RequestBody OpcionesSolicitud solicitud) {
        String negocio = Negocio.normalizar(solicitud.identificadorNegocio());
        return TenantContext.ejecutarEn(negocio,
                () -> entrar.opciones(negocio, solicitud.nombreUsuario().strip()));
    }

    @PostMapping
    public LoginRespuesta entrar(@Valid @RequestBody EntradaSolicitud solicitud) {
        String negocio = Negocio.normalizar(solicitud.identificadorNegocio());
        RespuestaEntrada respuesta = new RespuestaEntrada(solicitud.idCredencial(), solicitud.datosAutenticador(),
                solicitud.datosCliente(), solicitud.firma());
        return LoginRespuesta.de(TenantContext.ejecutarEn(negocio,
                () -> entrar.entrar(negocio, solicitud.idDesafio(), respuesta)));
    }

    public record OpcionesSolicitud(@NotBlank @Size(max = 60) String identificadorNegocio,
                                    @NotBlank @Size(max = 50) String nombreUsuario) {
    }

    public record EntradaSolicitud(@NotBlank @Size(max = 60) String identificadorNegocio,
                                   @NotBlank @Size(max = 100) String idDesafio,
                                   @NotBlank @Size(max = 1_400) String idCredencial,
                                   @NotBlank @Size(max = 5_000) String datosAutenticador,
                                   @NotBlank @Size(max = 5_000) String datosCliente,
                                   @NotBlank @Size(max = 2_000) String firma) {
    }
}
