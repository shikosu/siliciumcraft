package eu.teovidal.siliciumcraft.sim.sheet;

/**
 * Orientation d'un symbole : un nombre de quarts de tour, précédé ou non d'un miroir gauche-droite.
 * Il n'y a que ces 8 cas, quel que soit l'ordre des rotations et des miroirs demandés.
 *
 * <p>Un quart de tour dans le sens horaire (axe y vers le bas) fait {@code (x, y) → (−y, x)}.
 */
public enum Orientation {
    R0, R90, R180, R270,
    /** Miroir gauche-droite, puis 0 à 3 quarts de tour. */
    M0, M90, M180, M270;

    private static final int QUARTERS = 4;

    private static Orientation of(int quarterTurns, boolean mirrored) {
        return values()[Math.floorMod(quarterTurns, QUARTERS) + (mirrored ? QUARTERS : 0)];
    }

    private int quarterTurns() {
        return ordinal() % QUARTERS;
    }

    private boolean isMirrored() {
        return ordinal() >= QUARTERS;
    }

    /** @return cette orientation, tournée d'un quart de tour dans le sens horaire */
    public Orientation rotated() {
        return of(quarterTurns() + 1, isMirrored());
    }

    /** @return cette orientation, retournée de gauche à droite telle qu'on la voit à l'écran */
    public Orientation flipped() {
        // Retourner après k quarts de tour revient à retourner avant, puis tourner de −k.
        return of(-quarterTurns(), !isMirrored());
    }

    /** @return le point transformé, autour de l'origine */
    public GridPoint apply(GridPoint point) {
        return new GridPoint((int) applyX(point.x(), point.y()), (int) applyY(point.x(), point.y()));
    }

    /** @return l'abscisse du point {@code (x, y)} transformé */
    public double applyX(double x, double y) {
        double mirroredX = isMirrored() ? -x : x;
        return switch (quarterTurns()) {
            case 0 -> mirroredX;
            case 1 -> -y;
            case 2 -> -mirroredX;
            default -> y;
        };
    }

    /** @return l'ordonnée du point {@code (x, y)} transformé */
    public double applyY(double x, double y) {
        double mirroredX = isMirrored() ? -x : x;
        return switch (quarterTurns()) {
            case 0 -> y;
            case 1 -> mirroredX;
            case 2 -> -y;
            default -> -mirroredX;
        };
    }
}
