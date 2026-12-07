package pe.agroruta.infrastructure.adapter.in.web;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import pe.agroruta.domain.model.CredencialHuella;
import pe.agroruta.domain.port.in.HuellasEquipoUseCase;
import pe.agroruta.domain.port.in.HuellasEquipoUseCase.OpcionesRegistro;
import pe.agroruta.domain.port.out.VerificadorHuellaPort.RespuestaRegistro;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

/** Equipo: registrar la huella de una persona en el equipo donde está abierta la pantalla. Solo el Dueño. */
@RestController
@RequestMapping("/api/equipo")
public class HuellaEquipoController {

    private final HuellasEquipoUseCase huellas;

    public HuellaEquipoController(HuellasEquipoUseCase huellas) {
        this.huellas = huellas;
    }

    @GetMapping("/huellas")
    public List<HuellaRespuesta> listar() {
        return huellas.listar().stream().map(HuellaRespuesta::de).toList();
    }

    @PostMapping("/{idUsuario}/huellas/opciones")
    public OpcionesRegistro opciones(@AuthenticationPrincipal DatosToken usuario, @PathVariable Long idUsuario) {
        return huellas.opcionesRegistro(usuario.identificadorNegocio(), idUsuario);
    }

    @PostMapping("/huellas")
    @ResponseStatus(HttpStatus.CREATED)
    public HuellaRespuesta registrar(@AuthenticationPrincipal DatosToken usuario,
                                     @Valid @RequestBody RegistroSolicitud solicitud) {
        return HuellaRespuesta.de(huellas.registrar(usuario.identificadorNegocio(), solicitud.idDesafio(),
                solicitud.nombreEquipo(),
                new RespuestaRegistro(solicitud.objetoAtestacion(), solicitud.datosCliente())));
    }

    @DeleteMapping("/huellas/{idHuella}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitar(@PathVariable Long idHuella) {
        huellas.quitar(idHuella);
    }

    public record RegistroSolicitud(@NotBlank @Size(max = 100) String idDesafio, @Size(max = 100) String nombreEquipo,
                                    @NotBlank @Size(max = 20_000) String objetoAtestacion,
                                    @NotBlank @Size(max = 5_000) String datosCliente) {
    }

    /** Sin la llave pública: la pantalla solo necesita reconocer el equipo. */
    public record HuellaRespuesta(Long idHuella, Long idUsuario, String nombreEquipo, Instant fechaRegistro,
                                  Instant ultimoUso) {
        static HuellaRespuesta de(CredencialHuella c) {
            return new HuellaRespuesta(c.idHuella(), c.idUsuario(), c.nombreEquipo(), c.fechaRegistro(),
                    c.ultimoUso());
        }
    }
}
