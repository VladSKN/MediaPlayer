package org.mediaplayer.view;

import javax.swing.Icon;
import java.awt.Color;
import java.awt.Component;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.BasicStroke;
import java.awt.geom.Arc2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Objects;

/** Theme-aware vector icons painted with Graphics2D, sharp at any size. */
public final class PlayerIcons {
    private static final double GRID = 16.0;

    private PlayerIcons() {
    }

    public static Icon play(int size, Color color) {
        return vector(size, color, g -> {
            Path2D.Double triangle = new Path2D.Double();
            triangle.moveTo(5.0, 3.0);
            triangle.lineTo(5.0, 13.0);
            triangle.lineTo(12.6, 8.0);
            triangle.closePath();
            g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.fill(triangle);
            g.draw(triangle);
        });
    }

    public static Icon pause(int size, Color color) {
        return vector(size, color, g -> {
            g.fill(new RoundRectangle2D.Double(4.0, 3.0, 2.8, 10.0, 1.4, 1.4));
            g.fill(new RoundRectangle2D.Double(9.2, 3.0, 2.8, 10.0, 1.4, 1.4));
        });
    }

    public static Icon stop(int size, Color color) {
        return vector(size, color, g -> g.fill(
                new RoundRectangle2D.Double(3.4, 3.4, 9.2, 9.2, 2.2, 2.2)));
    }

    public static Icon previous(int size, Color color) {
        return vector(size, color, g -> {
            g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.fill(new RoundRectangle2D.Double(2.4, 3.1, 2.2, 9.8, 1.2, 1.2));
            Path2D.Double triangle = new Path2D.Double();
            triangle.moveTo(13.4, 3.0);
            triangle.lineTo(13.4, 13.0);
            triangle.lineTo(5.6, 8.0);
            triangle.closePath();
            g.fill(triangle);
            g.draw(triangle);
        });
    }

    public static Icon next(int size, Color color) {
        return vector(size, color, g -> {
            g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.fill(new RoundRectangle2D.Double(11.4, 3.1, 2.2, 9.8, 1.2, 1.2));
            Path2D.Double triangle = new Path2D.Double();
            triangle.moveTo(2.6, 3.0);
            triangle.lineTo(2.6, 13.0);
            triangle.lineTo(10.4, 8.0);
            triangle.closePath();
            g.fill(triangle);
            g.draw(triangle);
        });
    }

    public static Icon volume(int size, Color color) {
        return vector(size, color, g -> {
            Path2D.Double speaker = new Path2D.Double();
            speaker.moveTo(2.0, 6.0);
            speaker.lineTo(5.0, 6.0);
            speaker.lineTo(8.6, 3.0);
            speaker.lineTo(8.6, 13.0);
            speaker.lineTo(5.0, 10.0);
            speaker.lineTo(2.0, 10.0);
            speaker.closePath();
            g.fill(speaker);
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Arc2D.Double(7.4, 4.4, 5.8, 7.2, -55, 110, Arc2D.OPEN));
        });
    }

    public static Icon folder(int size, Color color) {
        return vector(size, color, g -> {
            Path2D.Double folder = new Path2D.Double();
            folder.moveTo(2.0, 4.6);
            folder.lineTo(2.0, 3.2);
            folder.lineTo(6.2, 3.2);
            folder.lineTo(7.8, 5.0);
            folder.lineTo(14.0, 5.0);
            folder.lineTo(14.0, 12.8);
            folder.lineTo(2.0, 12.8);
            folder.closePath();
            g.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.fill(folder);
            g.draw(folder);
        });
    }

    public static Icon plus(int size, Color color) {
        return vector(size, color, g -> {
            g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(8.0, 3.2, 8.0, 12.8));
            g.draw(new Line2D.Double(3.2, 8.0, 12.8, 8.0));
        });
    }

    public static Icon repeat(int size, Color color) {
        return vector(size, color, g -> {
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            arrowLine(g, 3.2, 5.2, 12.4, 5.2);
            arrowLine(g, 12.8, 10.8, 3.6, 10.8);
        });
    }

    public static Icon shuffle(int size, Color color) {
        return vector(size, color, g -> {
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            arrowLine(g, 2.2, 4.8, 11.6, 11.2);
            arrowLine(g, 2.2, 11.2, 11.6, 4.8);
        });
    }

    /** Application icon: gradient tile with a play triangle. */
    public static BufferedImage appImage(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            applyHints(g);
            g.scale(size / 32.0, size / 32.0);
            g.setPaint(new GradientPaint(0f, 0f, new Color(0x7B2FF7), 32f, 32f, new Color(0xF107A3)));
            g.fill(new RoundRectangle2D.Double(1, 1, 30, 30, 8, 8));
            g.translate(16, 16);
            Path2D.Double triangle = new Path2D.Double();
            triangle.moveTo(-4.5, -7.5);
            triangle.lineTo(-4.5, 7.5);
            triangle.lineTo(8.0, 0.0);
            triangle.closePath();
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(4.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.fill(triangle);
            g.draw(triangle);
        } finally {
            g.dispose();
        }
        return image;
    }

    private interface Painter {
        void paint(Graphics2D g);
    }

    private record VectorIcon(int size, Color color, Painter painter) implements Icon {
        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                applyHints(g);
                double scale = size / GRID;
                g.translate(x, y);
                g.scale(scale, scale);
                g.setColor(color);
                painter.paint(g);
            } finally {
                g.dispose();
            }
        }
    }

    private static Icon vector(int size, Color color, Painter painter) {
        return new VectorIcon(size, Objects.requireNonNull(color, "color"), painter);
    }

    private static void applyHints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    private static void arrowLine(Graphics2D g, double x1, double y1, double x2, double y2) {
        g.draw(new Line2D.Double(x1, y1, x2, y2));
        double angle = Math.atan2(y2 - y1, x2 - x1);
        double length = 2.4;
        double spread = Math.toRadians(28);
        double ax = x2 - length * Math.cos(angle - spread);
        double ay = y2 - length * Math.sin(angle - spread);
        double bx = x2 - length * Math.cos(angle + spread);
        double by = y2 - length * Math.sin(angle + spread);
        Path2D.Double head = new Path2D.Double();
        head.moveTo(ax, ay);
        head.lineTo(x2, y2);
        head.lineTo(bx, by);
        g.draw(head);
    }
}
