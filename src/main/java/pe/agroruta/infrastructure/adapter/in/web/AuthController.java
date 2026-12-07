package pe.agroruta.infrastructure.adapter.in.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import pe.agroruta.domain.model.Negocio;
import pe.agroruta.domain.model.Rol;
import pe.agroruta.domain.port.in.CaptchaUseCase;
import pe.agroruta.domain.port.in.IniciarSesionUseCase;
import pe.agroruta.domain.port.in.RecuperarClaveUseCase;
import pe.agroruta.domain.port.in.VerificarCodigoUseCase;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String SOLICITUD_RECIBIDA = "Si el negocio y el usuario existen y tienen un correo registrado, "
            + "te enviamos un enlace para cambiar la contraseña. Revisa tu correo (también la carpeta de spam).";

    private final IniciarSesionUseCase iniciarSesion;
    private final RecuperarClaveUseCase recuperarClave;
    private final VerificarCodigoUseCase verificarCodigo;
    private final CaptchaUseCase captcha;
    private final String urlPublica;

    public AuthController(IniciarSesionUseCase iniciarSesion, RecuperarClaveUseCase recuperarClave,
                          VerificarCodigoUseCase verificarCodigo, CaptchaUseCase captcha,
                          @Value("${agroruta.web.url-publica:}") String urlPublica) {
        this.iniciarSesion = iniciarSesion;
        this.recuperarClave = recuperarClave;
        this.verificarCodigo = verificarCodigo;
        this.captcha = captcha;
        this.urlPublica = urlPublica.endsWith("/") ? urlPublica.substring(0, urlPublica.length() - 1) : urlPublica;
    }

    /** Un reto nuevo del captcha «Desliza la pieza». Es POST para que cuente en el límite de intentos por minuto. */
    @PostMapping("/captcha")
    public ResponseEntity<CaptchaUseCase.Reto> nuevoCaptcha() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(captcha.nuevo());
    }

    /** Al soltar la pieza: si encaja, entrega el pase que llevan el login o la recuperación. Gasta el reto. */
    @PostMapping("/captcha/verificar")
    public ResponseEntity<CaptchaUseCase.Pase> verificarCaptcha(@Valid @RequestBody CaptchaSolicitud solicitud) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(captcha.verificar(solicitud.idReto(), solicitud.posicion()));
    }

    @PostMapping("/login")
    public LoginRespuesta iniciar(@Valid @RequestBody LoginSolicitud solicitud) {
        String identificadorNegocio = solicitud.identificadorNegocio() == null
                || solicitud.identificadorNegocio().isBlank() ? null : Negocio.normalizar(solicitud.identificadorNegocio());
        // El captcha va antes de revisar la clave: un intento sin resolverlo no cuenta para el bloqueo.
        // El administrador de la plataforma no tiene pantalla (entra por la API) y no lo usa.
        if (identificadorNegocio != null) {
            captcha.comprobar(solicitud.pase());
        }
        var resultado = iniciarSesion.iniciar(new IniciarSesionUseCase.Comando(
                identificadorNegocio, solicitud.nombreUsuario(), solicitud.clave()));
        return LoginRespuesta.de(resultado);
    }

    /** Segundo paso del Dueño: el código de 6 dígitos que le llegó al correo. Si es correcto, entrega el token. */
    @PostMapping("/verificar")
    public LoginRespuesta verificar(@Valid @RequestBody VerificarSolicitud solicitud) {
        return LoginRespuesta.de(verificarCodigo.verificar(Negocio.normalizar(solicitud.identificadorNegocio()),
                solicitud.desafio(), solicitud.codigo()));
    }

    @PostMapping("/reenviar-codigo")
    public MensajeRespuesta reenviarCodigo(@Valid @RequestBody ReenviarSolicitud solicitud) {
        String correoOculto = verificarCodigo.reenviar(Negocio.normalizar(solicitud.identificadorNegocio()), solicitud.desafio());
        return new MensajeRespuesta("Te enviamos un código nuevo a " + correoOculto + ".");
    }

    /** Responde siempre lo mismo, exista o no la cuenta. */
    @PostMapping("/recuperar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MensajeRespuesta recuperar(@Valid @RequestBody RecuperarSolicitud solicitud) {
        captcha.comprobar(solicitud.pase());
        recuperarClave.solicitar(Negocio.normalizar(solicitud.identificadorNegocio()), solicitud.nombreUsuario().strip(),
                urlPublica.isBlank() ? ServletUriComponentsBuilder.fromCurrentContextPath().toUriString() : urlPublica);
        return new MensajeRespuesta(SOLICITUD_RECIBIDA);
    }

    @PostMapping("/restablecer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecer(@Valid @RequestBody RestablecerSolicitud solicitud) {
        recuperarClave.restablecer(Negocio.normalizar(solicitud.identificadorNegocio()), solicitud.token(),
                solicitud.claveNueva());
    }

    /** {@code idReto} y {@code posicion}: hasta dónde se deslizó la pieza en ese reto. */
    public record CaptchaSolicitud(@Size(max = 400) String idReto, Integer posicion) {
    }

    /** {@code pase}: el que entregó el captcha al encajar la pieza. */
    public record LoginSolicitud(String identificadorNegocio, @NotBlank String nombreUsuario,
                                 @NotBlank String clave, @Size(max = 400) String pase) {
    }

    /**
     * Con {@code requiereCodigo}: no hay token todavía; la pantalla pide el código y lo manda con {@code desafio}.
     * Con {@code avisoCorreo}: el Dueño entró sin correo registrado y se le pide registrarlo.
     */
    public record LoginRespuesta(String token, Rol rolUsuario, String identificadorNegocio, boolean requiereCodigo,
                                 String desafio, String correoOculto, boolean avisoCorreo) {
        static LoginRespuesta de(IniciarSesionUseCase.Resultado r) {
            return new LoginRespuesta(r.token(), r.rolUsuario(), r.identificadorNegocio(), r.requiereCodigo(),
                    r.desafio(), r.correoOculto(), r.sinCorreo());
        }
    }

    public record VerificarSolicitud(@NotBlank @Size(max = 60) String identificadorNegocio,
                                     @NotBlank @Size(max = 100) String desafio,
                                     @NotBlank @Size(max = 20) String codigo) {
    }

    public record ReenviarSolicitud(@NotBlank @Size(max = 60) String identificadorNegocio,
                                    @NotBlank @Size(max = 100) String desafio) {
    }

    public record RecuperarSolicitud(@NotBlank @Size(max = 60) String identificadorNegocio,
                                     @NotBlank @Size(max = 50) String nombreUsuario,
                                     @Size(max = 400) String pase) {
    }

    public record RestablecerSolicitud(@NotBlank @Size(max = 60) String identificadorNegocio,
                                       @NotBlank @Size(max = 100) String token,
                                       @NotBlank @Size(max = 72) String claveNueva) {
    }

    public record MensajeRespuesta(String mensaje) {
    }
}
