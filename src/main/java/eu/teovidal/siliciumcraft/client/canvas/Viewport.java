package eu.teovidal.siliciumcraft.client.canvas;

/**
 * Conversion entre l'écran et la grille. L'écran est compté en <b>pixels physiques</b> (les vrais
 * pixels de la fenêtre), la grille en pas de grille. Classe sans import Minecraft.
 *
 * <pre>
 *   pixel = origine + grille × pas          grille = (pixel − origine) / pas
 * </pre>
 */
public final class Viewport {

    /** Niveaux de zoom, en pixels physiques par pas de grille. */
    private static final int[] STEPS = {6, 8, 12, 16, 24, 32, 48};

    private int level = 3;
    /** Position à l'écran du point (0, 0) de la grille. */
    private double originX;
    private double originY;

    /** @return le nombre de pixels physiques par pas de grille */
    public int step() {
        return STEPS[level];
    }

    public double screenX(double gridX) {
        return originX + gridX * step();
    }

    public double screenY(double gridY) {
        return originY + gridY * step();
    }

    public double gridX(double screenX) {
        return (screenX - originX) / step();
    }

    public double gridY(double screenY) {
        return (screenY - originY) / step();
    }

    /** Zoome d'un cran (sens = signe), en gardant sous la souris le même point de la grille. */
    public void zoom(double direction, double mouseX, double mouseY) {
        double gridX = gridX(mouseX);
        double gridY = gridY(mouseY);
        level = Math.clamp(level + (int) Math.signum(direction), 0, STEPS.length - 1);
        originX = Math.round(mouseX - gridX * step());
        originY = Math.round(mouseY - gridY * step());
    }

    /** Déplace la vue de {@code (dx, dy)} pixels. */
    public void pan(double dx, double dy) {
        originX += dx;
        originY += dy;
    }

    /**
     * Cadre un dessin : le plus grand zoom (au plus {@code maxStep}) où il tient, centré.
     *
     * @param minX,minY,maxX,maxY boîte du dessin, en pas de grille
     * @param left,top,width,height zone d'affichage, en pixels physiques
     */
    public void fit(double minX, double minY, double maxX, double maxY,
                    double left, double top, double width, double height, int maxStep) {
        level = 0;
        for (int i = 1; i < STEPS.length && STEPS[i] <= maxStep; i++) {
            if ((maxX - minX + 2) * STEPS[i] <= width && (maxY - minY + 2) * STEPS[i] <= height) {
                level = i;
            }
        }
        originX = Math.round(left + width / 2 - (minX + maxX) / 2 * step());
        originY = Math.round(top + height / 2 - (minY + maxY) / 2 * step());
    }
}
