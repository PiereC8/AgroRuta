package pe.agroruta.infrastructure.adapter.in.web;

/*
 * ASISTENTE. ADAPTADOR DE ENTRADA (web): POST /api/asistente. Dueño y Operador (lo exige la seguridad); el rol sale
 * del token, no de lo que mande la página. Va por POST para que la pregunta no quede en la dirección ni en los registros.
 */

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.agroruta.domain.model.RespuestaAsistente;
import pe.agroruta.domain.port.in.PreguntarAsistenteUseCase;
import pe.agroruta.infrastructure.adapter.out.seguridad.ServicioJwt.DatosToken;

@RestController
@RequestMapping("/api/asistente")
public class AsistenteController {

    public record Pregunta(String pregunta) {
    }

    private final PreguntarAsistenteUseCase asistente;

    public AsistenteController(PreguntarAsistenteUseCase asistente) {
        this.asistente = asistente;
    }

    @PostMapping
    public RespuestaAsistente preguntar(@AuthenticationPrincipal DatosToken usuario, @RequestBody Pregunta pregunta) {
        return asistente.preguntar(usuario.identificadorNegocio() + "/" + usuario.nombreUsuario(),
                usuario.rolUsuario(), pregunta.pregunta());
    }
}
