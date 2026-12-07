package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.random.RandomGenerator;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.ReglasCaptcha;
import pe.agroruta.domain.model.RetoCaptcha;
import pe.agroruta.domain.port.in.CaptchaUseCase;
import pe.agroruta.domain.port.out.DibujoCaptchaPort;
import pe.agroruta.domain.port.out.GeneradorTokenPort;
import pe.agroruta.domain.port.out.RetoCaptchaPort;

/**
 * Arma el reto «Gira el camión» y lo revisa. La bandera va solo en la imagen; el navegador devuelve hacia dónde dejó
 * el camión y aquí se compara con la posición guardada.
 */
public class CaptchaService implements CaptchaUseCase {

    private final RetoCaptchaPort retos;
    private final DibujoCaptchaPort dibujo;
    private final GeneradorTokenPort generador;
    private final RandomGenerator azar;
    private final Clock reloj;

    public CaptchaService(RetoCaptchaPort retos, DibujoCaptchaPort dibujo, GeneradorTokenPort generador,
                          RandomGenerator azar, Clock reloj) {
        this.retos = retos;
        this.dibujo = dibujo;
        this.generador = generador;
        this.azar = azar;
        this.reloj = reloj;
    }

    @Override
    public Reto nuevo() {
        int bandera = azar.nextInt(ReglasCaptcha.POSICIONES);
        // El camión empieza mirando a otro lado: siempre hay que girarlo al menos una vez.
        int inicial = ReglasCaptcha.normalizar(bandera + 1 + azar.nextInt(ReglasCaptcha.POSICIONES - 1));
        Instant ahora = reloj.instant();
        RetoCaptcha reto = new RetoCaptcha(generador.nuevoToken(), bandera, ahora.plus(ReglasCaptcha.VIGENCIA));
        retos.guardar(reto, ahora);
        return new Reto(reto.idReto(), dibujo.dibujar(bandera), inicial, ReglasCaptcha.POSICIONES);
    }

    @Override
    public void comprobar(String idReto, Integer posicionCamion) {
        Instant ahora = reloj.instant();
        boolean resuelto = idReto != null && retos.tomar(idReto)
                .filter(r -> r.resueltoCon(posicionCamion, ahora)).isPresent();
        if (!resuelto) {
            throw new DominioException(ReglasCaptcha.INCORRECTO);
        }
    }
}
