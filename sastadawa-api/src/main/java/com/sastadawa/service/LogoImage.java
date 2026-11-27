package com.sastadawa.service;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The SastaDawa AI logo (teal tile, capsule, amber sparkle) as a PNG, drawn from the same 24x24 shapes as
 * AgentLogo.jsx. Used inline in emails, because Gmail and most mail apps do not show SVG.
 */
public final class LogoImage {
    private static final byte[] PNG = draw(192);

    private LogoImage() { }

    public static byte[] png() {
        return PNG.clone();
    }

    static byte[] draw(int size) {
        var img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        double k = size / 36.0;   // same layout as the PDF header: 36pt tile, 22pt icon at (7, 7)
        g.setColor(new Color(0x0F766E));
        g.fill(new RoundRectangle2D.Double(0, 0, size, size, 16 * k, 16 * k));

        AffineTransform base = g.getTransform();
        g.translate(7 * k, 7 * k);
        g.scale(22.0 / 24 * k, 22.0 / 24 * k);

        AffineTransform icon = g.getTransform();
        g.rotate(Math.toRadians(-40), 11, 13);
        var capsule = new RoundRectangle2D.Double(3, 9.5, 16, 7, 7, 7);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(capsule);
        var half = new Area(capsule);
        half.intersect(new Area(new Rectangle2D.Double(11, 9.5, 8, 7)));
        g.fill(half);
        g.setTransform(icon);

        var sparkle = new Path2D.Double();
        double[][] pts = {{19, 1.6}, {20.1, 4.1}, {22.6, 5.2}, {20.1, 6.3}, {19, 8.8}, {17.9, 6.3}, {15.4, 5.2}, {17.9, 4.1}};
        sparkle.moveTo(pts[0][0], pts[0][1]);
        for (int i = 1; i < pts.length; i++) sparkle.lineTo(pts[i][0], pts[i][1]);
        sparkle.closePath();
        g.setColor(new Color(0xFBBF24));
        g.fill(sparkle);

        g.setTransform(base);
        g.dispose();
        try (var out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
