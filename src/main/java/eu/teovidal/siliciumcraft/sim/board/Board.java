package eu.teovidal.siliciumcraft.sim.board;

/**
 * Carte électronique en service dans le monde. À chaque tick, le jeu lui donne ses entrées, la fait
 * avancer, puis lit ses sorties. Les sorties d'un tick ne sont donc vues par une autre carte qu'au
 * tick suivant.
 */
public sealed interface Board permits LogicBoard {

    /** Durée d'un tick du jeu, en secondes puis en picosecondes. */
    double TICK_S = 0.05;
    long TICK_PS = 50_000_000_000L;

    /** Ralenti maximal : 1 tick = 50 ps, moins que le retard d'une porte. */
    long MAX_SLOWDOWN = 1_000_000_000L;

    /** Niveaux de redstone, de 0 à 15. */
    int MAX_REDSTONE = 15;

    /** @param vccV tension d'alimentation des circuits, après le régulateur, en volts */
    void setVcc(double vccV);

    /** @param slowdown une seconde simulée dure ce nombre de secondes réelles (1 : temps réel) */
    void setSlowdown(long slowdown);

    /** @param word ce que les <b>autres</b> appareils pilotent sur cette face */
    void setBus(BoardFace face, BusWord word);

    /** @param level signal de redstone reçu par cette face, de 0 à 15 */
    void setRedstone(BoardFace face, int level);

    /** @return ce que la carte pilote sur cette face */
    BusWord bus(BoardFace face);

    /** @return le signal de redstone émis par cette face, de 0 à 15 */
    int redstone(BoardFace face);

    /**
     * Fait avancer la carte d'un tick.
     *
     * @param budget travail maximal, en événements (au moins 1)
     */
    BoardStep tick(int budget);

    /**
     * @return la puissance moyenne consommée depuis l'appel précédent, en watts. La moyenne porte sur
     *         le temps <b>simulé</b> : une carte au ralenti consomme comme à pleine vitesse.
     */
    double takePowerW();

    /** @return de quoi reprendre exactement ici, à sauvegarder avec le monde */
    BoardState save();
}
