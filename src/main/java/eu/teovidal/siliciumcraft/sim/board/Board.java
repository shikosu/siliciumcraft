package eu.teovidal.siliciumcraft.sim.board;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.schematic.Ambient;
import eu.teovidal.siliciumcraft.sim.schematic.Part;

/**
 * Carte électronique en service dans le monde. À chaque tick, le jeu lui donne ses entrées, la fait
 * avancer, puis lit ses sorties. Les sorties d'un tick ne sont donc vues par une autre carte qu'au
 * tick suivant.
 */
public sealed interface Board permits LogicBoard, AnalogBoard, ComputerBoard {

    /** Durée d'un tick du jeu, en secondes puis en picosecondes. */
    double TICK_S = 0.05;
    long TICK_PS = 50_000_000_000L;

    /** Ralenti maximal : 1 tick = 50 ps, moins que le retard d'une porte. */
    long MAX_SLOWDOWN = 1_000_000_000L;

    /** Niveaux de redstone, de 0 à 15. */
    int MAX_REDSTONE = 15;

    /** Face reliée à un bus : une broche que personne ne pilote y est en l'air, et non à 0. */
    int NO_REDSTONE = -1;

    /** @param vccV tension d'alimentation des circuits, après le régulateur, en volts */
    void setVcc(double vccV);

    /** @param slowdown une seconde simulée dure ce nombre de secondes réelles (1 : temps réel) */
    void setSlowdown(long slowdown);

    /** @param word ce que les <b>autres</b> appareils pilotent sur cette face */
    void setBus(BoardFace face, BusWord word);

    /** @param level signal de redstone reçu par cette face, de 0 à 15, ou {@link #NO_REDSTONE} */
    void setRedstone(BoardFace face, int level);

    /** @return vrai si la carte porte un capteur de lumière : le jeu doit lui donner l'éclairement */
    default boolean sensesLight() {
        return false;
    }

    /** @return vrai si la carte porte un capteur de température */
    default boolean sensesTemperature() {
        return false;
    }

    /** Ce qui entoure la carte, lu dans le monde. Sans effet sur une carte sans capteur. */
    default void setAmbient(Ambient ambient) {
    }

    /** @return ce que la carte pilote sur cette face */
    BusWord bus(BoardFace face);

    /** @return le signal de redstone émis par cette face, de 0 à 15 */
    int redstone(BoardFace face);

    /**
     * Fait avancer la carte d'un tick.
     *
     * @param budget travail maximal, au moins 1 : en événements pour une carte logique, en microsecondes
     *               de calcul pour une carte analogique, en instructions pour un ordinateur
     */
    BoardStep tick(int budget);

    /**
     * @return la puissance moyenne consommée depuis l'appel précédent, en watts. La moyenne porte sur
     *         le temps <b>simulé</b> : une carte au ralenti consomme comme à pleine vitesse.
     */
    double takePowerW();

    /**
     * @return les composants détruits depuis l'appel précédent. La carte fonctionne déjà sans eux ; à
     *         l'appelant de les retirer aussi du plan ({@link BoardDesign#without}).
     */
    default List<Part> takeBurnt() {
        return List.of();
    }

    /** @return de quoi reprendre exactement ici, à sauvegarder avec le monde */
    BoardState save();
}
