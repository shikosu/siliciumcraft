package eu.teovidal.siliciumcraft.sim.sheet;

/**
 * Point de la grille d'une feuille, en pas de grille. L'axe x va vers la droite et l'axe y vers
 * le <b>bas</b>, comme à l'écran.
 */
public record GridPoint(int x, int y) {

    public GridPoint plus(int dx, int dy) {
        return new GridPoint(x + dx, y + dy);
    }
}
