package eu.teovidal.siliciumcraft.sim.sheet;

/**
 * Fil droit, horizontal ou vertical. Les extrémités sont rangées dans l'ordre croissant : le même
 * fil tracé dans l'autre sens est donc égal à celui-ci.
 */
public record WireSegment(int x1, int y1, int x2, int y2) {

    public WireSegment {
        if ((x1 == x2) == (y1 == y2)) { // les deux : longueur nulle ; aucun des deux : oblique
            throw new IllegalArgumentException("Un fil est horizontal ou vertical, et non nul : ("
                    + x1 + ", " + y1 + ") → (" + x2 + ", " + y2 + ")");
        }
        if (x1 > x2 || y1 > y2) {
            int swap = x1;
            x1 = x2;
            x2 = swap;
            swap = y1;
            y1 = y2;
            y2 = swap;
        }
    }

    public WireSegment(GridPoint from, GridPoint to) {
        this(from.x(), from.y(), to.x(), to.y());
    }

    public GridPoint start() {
        return new GridPoint(x1, y1);
    }

    public GridPoint end() {
        return new GridPoint(x2, y2);
    }

    /** @return {@code true} si le point est sur le fil, extrémités comprises */
    public boolean contains(GridPoint point) {
        return x1 <= point.x() && point.x() <= x2 && y1 <= point.y() && point.y() <= y2;
    }

    public WireSegment translated(int dx, int dy) {
        return new WireSegment(x1 + dx, y1 + dy, x2 + dx, y2 + dy);
    }
}
