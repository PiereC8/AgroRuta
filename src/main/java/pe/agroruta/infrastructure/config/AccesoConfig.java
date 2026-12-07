package pe.agroruta.infrastructure.config;

import java.security.SecureRandom;
import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.agroruta.application.service.*;
import pe.agroruta.domain.port.in.*;
import pe.agroruta.domain.port.out.*;

/**
 * Punto de composicion del modulo. Acceso: alta de negocios, inicio de sesion en dos pasos, claves, equipo y
 * entrada con huella, y el captcha del login.
 * Cada servicio se crea aqui con new y recibe sus puertos; los puertos (adaptadores) salen de
 * PuertosCompartidosConfig, que los crea una sola vez.
 */
@Configuration
public class AccesoConfig {

    @Bean
    AltaNegocioUseCase altaNegocioUseCase(NegocioRepositoryPort negocios, BaseNegocioPort bases,
                                          UsuarioRepositoryPort usuarios, HashClavePort hashes) {
        return new AltaNegocioService(negocios, bases, usuarios, hashes);
    }

    @Bean
    IniciarSesionUseCase iniciarSesionUseCase(UsuarioRepositoryPort usuarios, NegocioRepositoryPort negocios,
                                              HashClavePort hashes, EmisorTokenPort emisor,
                                              VerificacionSesionPort verificaciones,
                                              GeneradorTokenPort generador,
                                              EnvioCorreoPort correo,
                                              SesionUsuarioPort sesiones, Clock reloj) {
        return new IniciarSesionService(usuarios, negocios, hashes, emisor, verificaciones, generador, correo,
                sesiones, reloj);
    }

    @Bean
    VerificarCodigoUseCase verificarCodigoUseCase(NegocioRepositoryPort negocios,
            VerificacionSesionPort verificaciones, GeneradorTokenPort generador,
            EmisorTokenPort emisor, EnvioCorreoPort correo,
            SesionUsuarioPort sesiones, Clock reloj) {
        return new VerificarCodigoService(negocios, verificaciones, generador, emisor,
                correo, sesiones, reloj);
    }

    @Bean
    CerrarSesionUseCase cerrarSesionUseCase(
            SesionUsuarioPort sesiones, GeneradorTokenPort generador) {
        return new CerrarSesionService(sesiones, generador);
    }

    @Bean
    CambiarClaveUseCase cambiarClaveUseCase(
            UsuarioRepositoryPort usuarios,
            HashClavePort hashes) {
        return new CambiarClaveService(usuarios, hashes);
    }

    @Bean
    RecuperarClaveUseCase recuperarClaveUseCase(
            NegocioRepositoryPort negocios, RecuperacionClavePort recuperaciones,
            GeneradorTokenPort generador, HashClavePort hashes,
            EnvioCorreoPort correo, Clock reloj) {
        return new RecuperarClaveService(negocios, recuperaciones, generador, hashes,
                correo, reloj);
    }

    @Bean
    AdministrarEquipoUseCase administrarEquipoUseCase(EquipoRepositoryPort equipo, HashClavePort hashes) {
        return new EquipoService(equipo, hashes);
    }

    @Bean
    HuellasEquipoUseCase huellasEquipoUseCase(CredencialHuellaRepositoryPort credenciales,
                                              DesafioHuellaPort desafios, VerificadorHuellaPort verificador,
                                              EquipoRepositoryPort equipo, GeneradorTokenPort generador,
                                              Clock reloj) {
        return new HuellasEquipoService(credenciales, desafios, verificador, equipo, generador, reloj);
    }

    @Bean
    EntrarConHuellaUseCase entrarConHuellaUseCase(UsuarioRepositoryPort usuarios, NegocioRepositoryPort negocios,
                                                  CredencialHuellaRepositoryPort credenciales,
                                                  DesafioHuellaPort desafios, VerificadorHuellaPort verificador,
                                                  GeneradorTokenPort generador, EmisorTokenPort emisor,
                                                  SesionUsuarioPort sesiones, Clock reloj) {
        return new EntrarConHuellaService(usuarios, negocios, credenciales, desafios, verificador, generador,
                emisor, sesiones, reloj);
    }

    @Bean
    CaptchaUseCase captchaUseCase(RetoCaptchaPort retos, DibujoCaptchaPort dibujo, GeneradorTokenPort generador,
                                  Clock reloj) {
        return new CaptchaService(retos, dibujo, generador, new SecureRandom(), reloj);
    }
}
