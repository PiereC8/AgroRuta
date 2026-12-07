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
 * Arma el reto «Desliza la pieza» y lo revisa. El hueco va solo en la imagen; el navegador devuelve hasta dónde
 * deslizó la pieza y aquí se compara con la posición guardada.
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
        int x = azar.nextInt(ReglasCaptcha.HUECO_MINIMO, ReglasCaptcha.HUECO_MAXIMO + 1);
        int y = azar.nextInt(8, ReglasCaptcha.ALTO - ReglasCaptcha.CAJA_PIEZA - 8 + 1);
        Instant ahora = reloj.instant();
        RetoCaptcha reto = new RetoCaptcha(generador.nuevoToken(), x, ahora.plus(ReglasCaptcha.VIGENCIA));
        retos.guardar(reto, ahora);
        DibujoCaptchaPort.Dibujo imagenes = dibujo.dibujar(x, y);
        return new Reto(reto.idReto(), imagenes.fondo(), imagenes.pieza(), y, ReglasCaptcha.ANCHO,
                ReglasCaptcha.ALTO, ReglasCaptcha.CAJA_PIEZA);
    }

    @Override
    public void comprobar(String idReto, Integer posicionPieza) {
        Instant ahora = reloj.instant();
        boolean resuelto = idReto != null && retos.tomar(idReto)
                .filter(r -> r.resueltoCon(posicionPieza, ahora)).isPresent();
        if (!resuelto) {
            throw new DominioException(ReglasCaptcha.INCORRECTO);
        }
    }
}
