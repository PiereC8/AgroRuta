package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.random.RandomGenerator;

import javax.imageio.ImageIO;

import pe.agroruta.domain.model.ReglasCaptcha;
import pe.agroruta.domain.port.out.DibujoCaptchaPort;

/**
 * Dibuja el campo del captcha en PNG (Java2D, sin fuentes). La bandera cae en su posición con un pequeño desvío al
 * azar, y alrededor hay árboles y piedras en otras posiciones, con tonos que cambian en cada reto: así la imagen
 * nunca es la misma y no basta con compararla contra 12 modelos.
 */
public class DibujoCaptchaPng implements DibujoCaptchaPort {

    static final int LADO = 240;
    private static final int CENTRO = LADO / 2;
    private static final Color[] BANDERAS = {new Color(0xD6, 0x45, 0x45), new Color(0xE0, 0x60, 0x2F),
        new Color(0xC9, 0x3A, 0x6B)};

    private final RandomGenerator azar;

    public DibujoCaptchaPng(RandomGenerator azar) {
        this.azar = azar;
    }

    @Override
    public String dibujar(int posicionBandera) {
        BufferedImage imagen = new BufferedImage(LADO, LADO, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = imagen.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            campo(g);
            for (int posicion : posicionesDeRelleno(posicionBandera)) {
                double angulo = angulo(posicion) + desvio(10);
                double radio = 68 + azar.nextDouble() * 40;
                if (azar.nextInt(4) == 0) {
                    piedra(g, x(angulo, radio), y(angulo, radio));
                } else {
                    arbol(g, x(angulo, radio), y(angulo, radio));
                }
            }
            double angulo = angulo(posicionBandera) + desvio(6);
            double radio = 92 + desvio(6);
            bandera(g, x(angulo, radio), y(angulo, radio));
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            ImageIO.write(imagen, "png", salida);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Base64.getEncoder().encodeToString(salida.toByteArray());
    }

    /** De 3 a 5 lugares distintos del de la bandera para los árboles y piedras. */
    private List<Integer> posicionesDeRelleno(int posicionBandera) {
        List<Integer> libres = new ArrayList<>();
        for (int p = 0; p < ReglasCaptcha.POSICIONES; p++) {
            if (p != ReglasCaptcha.normalizar(posicionBandera)) {
                libres.add(p);
            }
        }
        List<Integer> elegidas = new ArrayList<>();
        int cuantas = 3 + azar.nextInt(3);
        for (int i = 0; i < cuantas; i++) {
            elegidas.add(libres.remove(azar.nextInt(libres.size())));
        }
        return elegidas;
    }

    private void campo(Graphics2D g) {
        g.setColor(tono(0xDC, 0xE8, 0xCF, 8));
        g.fill(new Ellipse2D.Double(4, 4, LADO - 8.0, LADO - 8.0));
        // Manchas de tierra y pasto: ruido para que la imagen cambie en cada reto.
        for (int i = 0; i < 160; i++) {
            double angulo = azar.nextDouble() * 2 * Math.PI;
            double radio = Math.sqrt(azar.nextDouble()) * 110;
            int x = (int) (CENTRO + radio * Math.sin(angulo));
            int y = (int) (CENTRO - radio * Math.cos(angulo));
            g.setColor(azar.nextBoolean() ? tono(0xB9, 0xCF, 0xA4, 20) : tono(0xD8, 0xC9, 0xA8, 20));
            int tam = 2 + azar.nextInt(4);
            g.fillOval(x, y, tam, tam);
        }
        // Camino circular y el claro del centro, donde va el camión.
        g.setColor(tono(0xC9, 0xB8, 0x94, 10));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {6f, 7f},
                (float) azar.nextDouble() * 13));
        g.draw(new Ellipse2D.Double(CENTRO - 92.0, CENTRO - 92.0, 184, 184));
        g.setColor(new Color(0xF4, 0xF1, 0xE8));
        g.fill(new Ellipse2D.Double(CENTRO - 44.0, CENTRO - 44.0, 88, 88));
    }

    private void bandera(Graphics2D g, int x, int y) {
        g.setColor(new Color(0x4A, 0x3B, 0x2A));
        g.fillOval(x - 4, y - 2, 8, 5);
        g.setStroke(new BasicStroke(2.5f));
        g.drawLine(x, y, x, y - 28);
        g.setColor(BANDERAS[azar.nextInt(BANDERAS.length)]);
        g.fillPolygon(new Polygon(new int[] {x + 1, x + 19, x + 1}, new int[] {y - 28, y - 22, y - 15}, 3));
    }

    private void arbol(Graphics2D g, int x, int y) {
        g.setColor(new Color(0x7A, 0x55, 0x33));
        g.fillRect(x - 2, y - 4, 4, 10);
        g.setColor(tono(0x3F, 0x8A, 0x4A, 25));
        int tam = 14 + azar.nextInt(8);
        g.fillOval(x - tam / 2, y - 6 - tam, tam, tam);
    }

    private void piedra(Graphics2D g, int x, int y) {
        g.setColor(tono(0x9A, 0x96, 0x8C, 20));
        g.fillOval(x - 8, y - 5, 16 + azar.nextInt(6), 10 + azar.nextInt(4));
    }

    private Color tono(int r, int g, int b, int variacion) {
        return new Color(ajustar(r, variacion), ajustar(g, variacion), ajustar(b, variacion));
    }

    private int ajustar(int canal, int variacion) {
        return Math.clamp(canal + azar.nextInt(-variacion, variacion + 1), 0, 255);
    }

    private double desvio(double grados) {
        return (azar.nextDouble() * 2 - 1) * grados;
    }

    /** Grados en el sentido del reloj, con 0 arriba. */
    private static double angulo(int posicion) {
        return (double) posicion * ReglasCaptcha.GRADOS_POR_PASO;
    }

    private static int x(double grados, double radio) {
        return (int) Math.round(CENTRO + radio * Math.sin(Math.toRadians(grados)));
    }

    private static int y(double grados, double radio) {
        return (int) Math.round(CENTRO - radio * Math.cos(Math.toRadians(grados)));
    }
}
