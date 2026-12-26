package eu.teovidal.siliciumcraft.client.plot;

import java.util.Arrays;
import java.util.function.DoubleFunction;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;

/**
 * Zone de tracé : un rectangle en pixels physiques et ses deux axes. Sert à l'oscilloscope, et à toute
 * autre courbe (réponse en fréquence, caractéristique). À utiliser dans {@link CanvasPainter#draw}.
 *
 * @param x axe horizontal, de gauche à droite
 * @param y axe vertical, de bas en haut
 */
public record Plot(double left, double top, double right, double bottom, PlotAxis x, PlotAxis y) {

    /** Fond des graduations : elles restent lisibles par-dessus une courbe. */
    private static final int LABEL_BACKGROUND = 0xC0101418;

    /** @return l'abscisse d'une valeur, en pixels */
    public double pixelX(double value) {
        return left + x.fraction(value) * (right - left - 1);
    }

    /** @return l'ordonnée d'une valeur, en pixels */
    public double pixelY(double value) {
        return bottom - 1 - y.fraction(value) * (bottom - top - 1);
    }

    /** Graticule : un trait par graduation. L'axe zéro ressort. */
    public void grid(CanvasPainter painter, Iterable<Double> xTicks, Iterable<Double> yTicks, int color,
                     int zeroColor) {
        for (double tick : xTicks) {
            double px = Math.floor(pixelX(tick));
            painter.rect(px, top, px + 1, bottom, tick == 0.0 && x.min() < 0.0 ? zeroColor : color);
        }
        for (double tick : yTicks) {
            double py = Math.floor(pixelY(tick));
            painter.rect(left, py, right, py + 1, tick == 0.0 ? zeroColor : color);
        }
    }

    /**
     * Valeurs des graduations, dans la zone : les abscisses en bas, les ordonnées à droite. Une abscisse
     * qui chevaucherait la précédente est sautée.
     *
     * @param scale agrandissement du texte, en pixels physiques par pixel de police
     */
    public void labels(CanvasPainter painter, Iterable<Double> xTicks, DoubleFunction<String> xText,
                       Iterable<Double> yTicks, DoubleFunction<String> yText, int scale, int color) {
        abscissas(painter, xTicks, xText, bottom - 9 * scale, true, scale, color);
        for (double tick : yTicks) {
            String text = yText.apply(tick);
            double row = pixelY(tick) - 4 * scale;
            if (row >= top && row <= bottom - 19 * scale) { // la ligne du bas est celle des abscisses
                double start = right - painter.textWidth(text, scale) - scale;
                painter.rect(start - scale, row - scale, right, row + 8 * scale, LABEL_BACKGROUND);
                painter.textAt(text, start, row, scale, color);
            }
        }
    }

    /**
     * Valeurs des abscisses sous la zone, pour ne rien écrire sur la courbe. Une valeur qui chevaucherait la
     * précédente est sautée.
     */
    public void labelsBelow(CanvasPainter painter, Iterable<Double> xTicks, DoubleFunction<String> xText, int scale,
                            int color) {
        abscissas(painter, xTicks, xText, bottom + 2 * scale, false, scale, color);
    }

    /** @param onCurve vrai si la ligne est dans la zone : un fond la détache alors de la courbe */
    private void abscissas(CanvasPainter painter, Iterable<Double> ticks, DoubleFunction<String> text, double row,
                           boolean onCurve, int scale, int color) {
        double free = left;
        for (double tick : ticks) {
            String label = text.apply(tick);
            double width = painter.textWidth(label, scale);
            double start = Math.clamp(pixelX(tick) - width / 2, left, Math.max(left, right - width));
            if (start >= free) {
                if (onCurve) {
                    painter.rect(start - scale, row - scale, start + width + scale, row + 9 * scale, LABEL_BACKGROUND);
                }
                painter.textAt(label, start, row, scale, color);
                free = start + width + 3 * scale;
            }
        }
    }

    /**
     * Valeurs des ordonnées à côté de la zone. Une valeur qui chevaucherait la précédente est sautée.
     *
     * @param onRight vrai pour les écrire à droite de la zone, faux pour les coller à sa gauche
     */
    public void labelsBeside(CanvasPainter painter, Iterable<Double> yTicks, DoubleFunction<String> yText,
                             boolean onRight, int scale, int color) {
        double free = bottom;
        for (double tick : yTicks) { // de bas en haut
            String text = yText.apply(tick);
            double row = Math.clamp(pixelY(tick) - 4 * scale, top, Math.max(top, bottom - 8 * scale));
            if (row + 8 * scale <= free) {
                painter.textAt(text, onRight ? right + 2 * scale : left - painter.textWidth(text, scale) - 2 * scale,
                        row, scale, color);
                free = row;
            }
        }
    }

    /**
     * Point d'une courbe le plus proche d'un endroit de l'écran.
     *
     * @param index    rang du point, −1 si la courbe n'en a aucun
     * @param distance distance, en pixels
     */
    public record Nearest(int index, double distance) {
    }

    /** @return le point de cette courbe le plus proche de ({@code px}, {@code py}), en pixels */
    public Nearest nearest(double[] xs, double[] ys, double px, double py) {
        Nearest best = new Nearest(-1, Double.POSITIVE_INFINITY);
        for (int i = 0; i < xs.length; i++) {
            double distance = Math.hypot(pixelX(xs[i]) - px, pixelY(ys[i]) - py);
            if (distance < best.distance) { // jamais vrai pour un point manquant (NaN)
                best = new Nearest(i, distance);
            }
        }
        return best;
    }

    /** Curseur vertical à cette fraction de la largeur. */
    public void cursor(CanvasPainter painter, double fraction, double width, int color) {
        double px = Math.floor(left + fraction * (right - left - 1));
        painter.rect(px, top, px + width, bottom, color);
    }

    /**
     * Courbe dont les abscisses sont croissantes, avec beaucoup plus de points que de colonnes ou
     * beaucoup moins : une barre verticale du minimum au maximum par colonne de pixels. Les
     * {@code NaN} coupent la courbe.
     *
     * @param width épaisseur du trait, en pixels
     */
    public void envelope(CanvasPainter painter, double[] xs, double[] ys, double width, int color) {
        int columns = (int) (right - left);
        if (columns <= 0) {
            return;
        }
        double[] low = new double[columns];   // plus petite ordonnée en pixels
        double[] high = new double[columns];  // plus grande
        Arrays.fill(low, Double.POSITIVE_INFINITY);
        Arrays.fill(high, Double.NEGATIVE_INFINITY);
        for (int i = 1; i < xs.length; i++) {
            double x0 = pixelX(xs[i - 1]) - left;
            double x1 = pixelX(xs[i]) - left;
            double y0 = pixelY(ys[i - 1]);
            double y1 = pixelY(ys[i]);
            if (Double.isNaN(y0 + y1 + x0 + x1) || x1 < 0 || x0 >= columns) {
                continue;
            }
            int first = (int) Math.max(0, Math.floor(x0));
            int last = (int) Math.min(columns - 1, Math.floor(x1));
            double slope = x1 > x0 ? (y1 - y0) / (x1 - x0) : 0.0;
            for (int column = first; column <= last; column++) {
                // Les deux bouts du morceau de segment qui traverse cette colonne.
                double a = x1 > x0 ? y0 + slope * (Math.clamp(column, x0, x1) - x0) : y0;
                double b = x1 > x0 ? y0 + slope * (Math.clamp(column + 1.0, x0, x1) - x0) : y1;
                low[column] = Math.min(low[column], Math.min(a, b));
                high[column] = Math.max(high[column], Math.max(a, b));
            }
        }
        for (int column = 0; column < columns; column++) {
            if (low[column] <= high[column]) {
                double a = Math.floor(Math.clamp(low[column], top, bottom - width));
                double b = Math.floor(Math.clamp(high[column], top, bottom - width));
                painter.rect(left + column, a, left + column + 1, b + width, color);
            }
        }
    }

    /**
     * Une courbe qui sort par le bas longerait le bord de la zone, comme un plateau. Celle-ci s'y arrête.
     *
     * @return les mêmes ordonnées, NaN là où un point et ses deux voisins sont sous {@code min}
     */
    public static double[] croppedBelow(double[] ys, double min) {
        double[] cropped = ys.clone();
        for (int i = 0; i < ys.length; i++) {
            if (Math.max(ys[i], Math.max(ys[Math.max(i - 1, 0)], ys[Math.min(i + 1, ys.length - 1)])) < min) {
                cropped[i] = Double.NaN;
            }
        }
        return cropped;
    }

    /**
     * Courbe quelconque (mode XY), point après point. Un segment qui sort de la zone est ramené au bord.
     *
     * @param width épaisseur du trait, en pixels
     */
    public void path(CanvasPainter painter, double[] xs, double[] ys, double width, int color) {
        double lastX = Double.NaN;
        double lastY = Double.NaN;
        for (int i = 0; i < xs.length; i++) {
            double px = Math.clamp(pixelX(xs[i]), left, right - 1);
            double py = Math.clamp(pixelY(ys[i]), top, bottom - 1);
            if (Double.isNaN(px + py)) {
                lastX = Double.NaN;
                continue;
            }
            if (Double.isNaN(lastX)) {
                lastX = px;
                lastY = py;
            } else if (Math.abs(px - lastX) + Math.abs(py - lastY) >= 1.0) { // au moins un pixel
                painter.line(lastX, lastY, px, py, width, color);
                lastX = px;
                lastY = py;
            }
        }
    }
}
