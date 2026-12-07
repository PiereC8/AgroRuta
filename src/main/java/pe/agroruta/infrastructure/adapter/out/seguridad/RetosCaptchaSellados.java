package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

import pe.agroruta.domain.model.PaseCaptcha;
import pe.agroruta.domain.model.RetoCaptcha;
import pe.agroruta.domain.port.out.CifradoPort;
import pe.agroruta.domain.port.out.RetoCaptchaPort;

/**
 * Retos y pases del captcha sellados con AES-256-GCM: el navegador los lleva y los devuelve, pero no puede leerlos
 * (la posición del hueco va adentro) ni inventarlos. Así sobreviven a un reinicio del servidor (Render lo duerme tras
 * 15 minutos sin uso). En memoria solo quedan los ya usados, hasta que vencen.
 */
public class RetosCaptchaSellados implements RetoCaptchaPort {

    private static final String RETO = "R";
    private static final String PASE = "P";

    private record Usado(String id, Instant vence) {
    }

    private final CifradoPort cifrado;
    private final AlmacenTemporal<Usado> usados = new AlmacenTemporal<>(Usado::id, Usado::vence);

    public RetosCaptchaSellados(CifradoPort cifrado) {
        this.cifrado = cifrado;
    }

    @Override
    public String sellar(RetoCaptcha reto) {
        return cifrado.cifrar(String.join("|", RETO, reto.idReto(), String.valueOf(reto.posicionHueco()),
                String.valueOf(reto.vence().toEpochMilli())));
    }

    @Override
    public String sellar(PaseCaptcha pase) {
        return cifrado.cifrar(String.join("|", PASE, pase.idPase(), String.valueOf(pase.vence().toEpochMilli())));
    }

    @Override
    public Optional<RetoCaptcha> abrirReto(String sellado, Instant ahora) {
        return partes(sellado, RETO, 4).map(p -> new RetoCaptcha(p[1], Integer.parseInt(p[2]),
                Instant.ofEpochMilli(Long.parseLong(p[3])))).filter(r -> gastar(r.idReto(), r.vence(), ahora));
    }

    @Override
    public Optional<PaseCaptcha> abrirPase(String sellado, Instant ahora) {
        return partes(sellado, PASE, 3).map(p -> new PaseCaptcha(p[1], Instant.ofEpochMilli(Long.parseLong(p[2]))))
                .filter(p -> gastar(p.idPase(), p.vence(), ahora));
    }

    private Optional<String[]> partes(String sellado, String tipo, int cuantas) {
        if (sellado == null || sellado.isBlank()) {
            return Optional.empty();
        }
        return cifrado.descifrar(sellado).map(t -> t.split(Pattern.quote("|"), -1))
                .filter(p -> p.length == cuantas && tipo.equals(p[0]));
    }

    /** Lo marca como usado; false si ya lo estaba. Lo vencido no hace falta recordarlo (igual se rechaza). */
    private boolean gastar(String id, Instant vence, Instant ahora) {
        return !ahora.isBefore(vence) || usados.guardarNuevo(new Usado(id, vence), ahora);
    }
}
