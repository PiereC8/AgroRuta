package pe.agroruta.infrastructure.adapter.out.seguridad;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.QuadCurve2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.random.RandomGenerator;

import javax.imageio.ImageIO;

import pe.agroruta.domain.model.ReglasCaptcha;
import pe.agroruta.domain.port.out.DibujoCaptchaPort;

/**
 * Dibuja el captcha «Desliza la pieza» en PNG (Java2D, sin fuentes): una vista aérea de parcelas con surcos, un camino
 * y árboles, todo al azar en cada reto. Del dibujo se recorta la pieza y en su lugar queda el hueco oscurecido. Hay
 * además un hueco falso, más tenue y a otra altura, para despistar a los programas que buscan el borde más marcado.
 */
public class DibujoCaptchaPng implements DibujoCaptchaPort {

    static final int ANCHO = ReglasCaptcha.ANCHO;
    static final int ALTO = ReglasCaptcha.ALTO;
    static final int CAJA = ReglasCaptcha.CAJA_PIEZA;
    private static final int LADO = ReglasCaptcha.LADO_PIEZA;
    private static final int SALIENTE = ReglasCaptcha.SALIENTE;

    /** Verdes y ocres de cultivo, vistos desde arriba. */
    private static final int[][] CULTIVOS = {{0x7F, 0xA3, 0x5B}, {0x9B, 0xB8, 0x6A}, {0x5E, 0x8C, 0x4A},
        {0xC9, 0xB4, 0x6F}, {0xA7, 0xB8, 0x6E}, {0x6F, 0x9A, 0x53}, {0xB8, 0xA2, 0x6A}};

    private final RandomGenerator azar;

    public DibujoCaptchaPng(RandomGenerator azar) {
        this.azar = azar;
    }

    @Override
    public Dibujo dibujar(int x, int y) {
        BufferedImage escena = escena();
        Shape forma = forma(x, y);

        BufferedImage pieza = new BufferedImage(CAJA, CAJA, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gp = pieza.createGraphics();
        try {
            suavizar(gp);
            Shape propia = forma(0, 0);
            gp.setClip(propia);
            gp.drawImage(escena, -x, -y, null);
            gp.setClip(null);
            gp.setColor(new Color(255, 255, 255, 235));
            gp.setStroke(new BasicStroke(2f));
            gp.draw(propia);
        } finally {
            gp.dispose();
        }

        BufferedImage fondo = new BufferedImage(ANCHO, ALTO, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gf = fondo.createGraphics();
        try {
            suavizar(gf);
            gf.drawImage(escena, 0, 0, null);
            int[] falso = huecoFalso(x, y);
            gf.setColor(new Color(0, 0, 0, 45 + azar.nextInt(20)));
            gf.fill(forma(falso[0], falso[1]));
            gf.setColor(new Color(0, 0, 0, 120));
            gf.fill(forma);
            gf.setColor(new Color(255, 255, 255, 210));
            gf.setStroke(new BasicStroke(1.5f));
            gf.draw(forma);
        } finally {
            gf.dispose();
        }
        return new Dibujo(png(fondo), png(pieza));
    }

    /**
     * Pieza de rompecabezas: un cuadrado con una saliente arriba y otra a la derecha, y dos entrantes (izquierda y
     * abajo). Ocupa un recuadro de {@code CAJA} por {@code CAJA} con la esquina en (x, y).
     */
    static Shape forma(int x, int y) {
        Area area = new Area(new RoundRectangle2D.Double(0, SALIENTE, LADO, LADO, 6, 6));
        area.add(new Area(circulo(LADO / 2.0, SALIENTE + 1.0, SALIENTE)));
        area.add(new Area(circulo(LADO - 1.0, SALIENTE + LADO / 2.0, SALIENTE)));
        area.subtract(new Area(circulo(0, SALIENTE + LADO / 2.0, 6)));
        area.subtract(new Area(circulo(LADO / 2.0, SALIENTE + LADO, 6)));
        return AffineTransform.getTranslateInstance(x, y).createTransformedShape(area);
    }

    private static Ellipse2D circulo(double cx, double cy, double r) {
        return new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r);
    }

    /** Lejos del hueco de verdad: a otra altura y a más de una pieza de distancia. */
    private int[] huecoFalso(int x, int y) {
        int fx;
        do {
            fx = azar.nextInt(8, ANCHO - CAJA - 8 + 1);
        } while (Math.abs(fx - x) < CAJA + 12);
        int fy = y < ALTO / 2 - CAJA / 2 ? azar.nextInt(ALTO / 2, ALTO - CAJA - 4 + 1) : azar.nextInt(4, ALTO / 4 + 1);
        return new int[] {fx, fy};
    }

    private BufferedImage escena() {
        BufferedImage imagen = new BufferedImage(ANCHO, ALTO, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = imagen.createGraphics();
        try {
            suavizar(g);
            g.setColor(tono(0xC8, 0xB8, 0x8E, 8));
            g.fillRect(0, 0, ANCHO, ALTO);
            parcelas(g);
            camino(g);
            arboles(g);
        } finally {
            g.dispose();
        }
        return imagen;
    }

    /** Columnas de anchos distintos partidas en filas; cada parcela con su cultivo y sus surcos. */
    private void parcelas(Graphics2D g) {
        int x = -azar.nextInt(20);
        while (x < ANCHO) {
            int ancho = 45 + azar.nextInt(46);
            int y = -azar.nextInt(15);
            while (y < ALTO) {
                int alto = 38 + azar.nextInt(43);
                parcela(g, new Rectangle2D.Double(x + 2.0, y + 2.0, ancho - 4.0, alto - 4.0));
                y += alto;
            }
            x += ancho;
        }
    }

    private void parcela(Graphics2D g, Rectangle2D caja) {
        int[] cultivo = CULTIVOS[azar.nextInt(CULTIVOS.length)];
        Color color = tono(cultivo[0], cultivo[1], cultivo[2], 10);
        g.setColor(color);
        g.fill(caja);
        Shape antes = g.getClip();
        g.clip(caja);
        g.setColor(color.darker());
        g.setStroke(new BasicStroke(1.2f));
        int paso = 5 + azar.nextInt(3);
        int sentido = azar.nextInt(3);
        int x0 = (int) caja.getX();
        int y0 = (int) caja.getY();
        int x1 = (int) caja.getMaxX();
        int y1 = (int) caja.getMaxY();
        int largo = (int) (caja.getWidth() + caja.getHeight());
        for (int d = 0; d <= largo; d += paso) {
            switch (sentido) {
                case 0 -> g.drawLine(x0, y0 + d, x1, y0 + d);
                case 1 -> g.drawLine(x0 + d, y0, x0 + d, y1);
                default -> g.drawLine(x0 + d, y0, x0 + d - largo, y0 + largo);
            }
        }
        g.setClip(antes);
    }

    private void camino(Graphics2D g) {
        QuadCurve2D curva = new QuadCurve2D.Double(-10, 20 + azar.nextInt(ALTO - 40), ANCHO / 2.0,
                azar.nextInt(ALTO), ANCHO + 10.0, 20 + azar.nextInt(ALTO - 40));
        g.setColor(tono(0x8C, 0x7A, 0x5A, 6));
        g.setStroke(new BasicStroke(11f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(curva);
        g.setColor(tono(0xE6, 0xDC, 0xC3, 6));
        g.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(curva);
        g.setColor(new Color(255, 255, 255, 140));
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[] {6f, 6f}, 0f));
        g.draw(curva);
    }

    /** Grupos de árboles con su sombra. */
    private void arboles(Graphics2D g) {
        int grupos = 2 + azar.nextInt(3);
        for (int i = 0; i < grupos; i++) {
            int cx = azar.nextInt(ANCHO);
            int cy = azar.nextInt(ALTO);
            int cuantos = 3 + azar.nextInt(5);
            for (int j = 0; j < cuantos; j++) {
                int x = cx + azar.nextInt(-16, 17);
                int y = cy + azar.nextInt(-10, 11);
                int r = 3 + azar.nextInt(3);
                g.setColor(new Color(0, 0, 0, 50));
                g.fill(circulo(x + 2.0, y + 2.0, r));
                g.setColor(tono(0x2F, 0x5E, 0x33, 12));
                g.fill(circulo(x, y, r));
            }
        }
    }

    private static void suavizar(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static String png(BufferedImage imagen) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            ImageIO.write(imagen, "png", salida);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Base64.getEncoder().encodeToString(salida.toByteArray());
    }

    private Color tono(int r, int g, int b, int variacion) {
        return new Color(ajustar(r, variacion), ajustar(g, variacion), ajustar(b, variacion));
    }

    private int ajustar(int canal, int variacion) {
        return Math.clamp(canal + azar.nextInt(-variacion, variacion + 1), 0, 255);
    }
}
