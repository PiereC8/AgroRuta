package pe.agroruta.infrastructure.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Random;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import pe.agroruta.domain.port.out.DibujoCaptchaPort.Dibujo;

class DibujoCaptchaPngTest {

    private static BufferedImage leer(String base64) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
    }

    private static int luz(int argb) {
        return ((argb >> 16) & 0xFF) + ((argb >> 8) & 0xFF) + (argb & 0xFF);
    }

    @Test
    void el_fondo_mide_300_por_150_y_la_pieza_48_por_48() throws IOException {
        Dibujo dibujo = new DibujoCaptchaPng(new Random(1)).dibujar(150, 40);

        BufferedImage fondo = leer(dibujo.fondo());
        BufferedImage pieza = leer(dibujo.pieza());
        assertThat(fondo.getWidth()).isEqualTo(DibujoCaptchaPng.ANCHO);
        assertThat(fondo.getHeight()).isEqualTo(DibujoCaptchaPng.ALTO);
        assertThat(pieza.getWidth()).isEqualTo(DibujoCaptchaPng.CAJA);
        assertThat(pieza.getHeight()).isEqualTo(DibujoCaptchaPng.CAJA);
    }

    @Test
    void la_pieza_tiene_forma_y_fuera_de_ella_es_transparente() throws IOException {
        BufferedImage pieza = leer(new DibujoCaptchaPng(new Random(2)).dibujar(120, 60).pieza());

        assertThat(pieza.getRGB(20, 28) >>> 24).isEqualTo(255);
        assertThat(pieza.getRGB(0, 0) >>> 24).isZero();
        assertThat(pieza.getRGB(47, 47) >>> 24).isZero();
    }

    @Test
    void el_hueco_esta_oscurecido_justo_donde_se_recorto_la_pieza() throws IOException {
        for (int semilla = 0; semilla < 10; semilla++) {
            int x = 90 + semilla * 15;
            int y = 10 + semilla * 8;
            Dibujo dibujo = new DibujoCaptchaPng(new Random(semilla)).dibujar(x, y);
            BufferedImage fondo = leer(dibujo.fondo());
            BufferedImage pieza = leer(dibujo.pieza());
            Shape forma = DibujoCaptchaPng.forma(0, 0);
            int puntos = 0;
            for (int px = 6; px < 36; px += 3) {
                for (int py = 14; py < 44; py += 3) {
                    if (forma.contains(px - 3.0, py - 3.0, 6, 6)) {
                        assertThat(luz(fondo.getRGB(x + px, y + py))).as("semilla %d (%d,%d)", semilla, px, py)
                                .isLessThan(luz(pieza.getRGB(px, py)));
                        puntos++;
                    }
                }
            }
            assertThat(puntos).isGreaterThan(40);
        }
    }

    @Test
    void dos_retos_con_el_mismo_hueco_no_dan_la_misma_imagen() {
        DibujoCaptchaPng dibujo = new DibujoCaptchaPng(new Random(3));

        assertThat(dibujo.dibujar(150, 50).fondo()).isNotEqualTo(dibujo.dibujar(150, 50).fondo());
    }
}
