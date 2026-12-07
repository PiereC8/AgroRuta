package pe.agroruta.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.random.RandomGenerator;

import pe.agroruta.domain.model.DominioException;
import pe.agroruta.domain.model.PaseCaptcha;
import pe.agroruta.domain.model.ReglasCaptcha;
import pe.agroruta.domain.model.RetoCaptcha;
import pe.agroruta.domain.port.in.CaptchaUseCase;
import pe.agroruta.domain.port.out.DibujoCaptchaPort;
import pe.agroruta.domain.port.out.GeneradorTokenPort;
import pe.agroruta.domain.port.out.RetoCaptchaPort;

/**
 * Arma el reto «Desliza la pieza» y lo revisa. El hueco va solo en la imagen (y sellado en el identificador, que el
 * navegador no puede leer); al soltar la pieza se compara con esa posición y, si encaja, se entrega un pase.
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
        RetoCaptcha reto = new RetoCaptcha(generador.nuevoToken(), x, reloj.instant().plus(ReglasCaptcha.VIGENCIA));
        DibujoCaptchaPort.Dibujo imagenes = dibujo.dibujar(x, y);
        return new Reto(retos.sellar(reto), imagenes.fondo(), imagenes.pieza(), y, ReglasCaptcha.ANCHO,
                ReglasCaptcha.ALTO, ReglasCaptcha.CAJA_PIEZA);
    }

    @Override
    public Pase verificar(String idReto, Integer posicionPieza) {
        Instant ahora = reloj.instant();
        RetoCaptcha reto = idReto == null ? null : retos.abrirReto(idReto, ahora).orElse(null);
        if (reto == null || !ahora.isBefore(reto.vence())) {
            throw new DominioException(ReglasCaptcha.VENCIDO);
        }
        if (!reto.resueltoCon(posicionPieza, ahora)) {
            throw new DominioException(ReglasCaptcha.INCORRECTO);
        }
        PaseCaptcha pase = new PaseCaptcha(generador.nuevoToken(), ahora.plus(ReglasCaptcha.VIGENCIA_PASE));
        return new Pase(retos.sellar(pase), ReglasCaptcha.VIGENCIA_PASE.toSeconds());
    }

    @Override
    public void comprobar(String pase) {
        Instant ahora = reloj.instant();
        boolean valido = pase != null && retos.abrirPase(pase, ahora).filter(p -> p.vigente(ahora)).isPresent();
        if (!valido) {
            throw new DominioException(ReglasCaptcha.SIN_VERIFICAR);
        }
    }
}
