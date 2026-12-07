package pe.agroruta.infrastructure.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class DibujoCaptchaPngTest {

    private static BufferedImage leer(String base64) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
    }

    /** Cuántos píxeles «rojo bandera» hay en el cuadrante que contiene la posición dada. */
    private static int rojosCerca(BufferedImage imagen, int posicion) {
        double grados = Math.toRadians(posicion * 30.0);
        int cx = (int) Math.round(120 + 92 * Math.sin(grados));
        int cy = (int) Math.round(120 - 92 * Math.cos(grados));
        int rojos = 0;
        for (int x = Math.max(0, cx - 30); x < Math.min(240, cx + 30); x++) {
            for (int y = Math.max(0, cy - 45); y < Math.min(240, cy + 20); y++) {
                int rgb = imagen.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                if (r > 180 && g < 110 && b < 120) {
                    rojos++;
                }
            }
        }
        return rojos;
    }

    @Test
    void dibuja_un_png_de_240_por_240() throws IOException {
        BufferedImage imagen = leer(new DibujoCaptchaPng(new Random(1)).dibujar(4));

        assertThat(imagen.getWidth()).isEqualTo(DibujoCaptchaPng.LADO);
        assertThat(imagen.getHeight()).isEqualTo(DibujoCaptchaPng.LADO);
    }

    @Test
    void la_bandera_queda_hacia_su_posicion_y_no_en_la_opuesta() throws IOException {
        for (int posicion = 0; posicion < 12; posicion++) {
            BufferedImage imagen = leer(new DibujoCaptchaPng(new Random(posicion)).dibujar(posicion));

            assertThat(rojosCerca(imagen, posicion)).as("posición %d", posicion).isGreaterThan(40);
            assertThat(rojosCerca(imagen, (posicion + 6) % 12)).as("opuesta a %d", posicion).isZero();
        }
    }

    @Test
    void dos_retos_con_la_misma_bandera_no_dan_la_misma_imagen() {
        DibujoCaptchaPng dibujo = new DibujoCaptchaPng(new Random(3));

        assertThat(dibujo.dibujar(5)).isNotEqualTo(dibujo.dibujar(5));
    }

    @Test
    void acepta_posiciones_fuera_de_rango_como_vueltas_completas() throws IOException {
        BufferedImage imagen = leer(new DibujoCaptchaPng(new Random(9)).dibujar(-1));

        assertThat(rojosCerca(imagen, 11)).isGreaterThan(40);
    }
}
