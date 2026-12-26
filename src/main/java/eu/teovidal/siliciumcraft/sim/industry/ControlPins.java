package eu.teovidal.siliciumcraft.sim.industry;

import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.logic.Signal;

/**
 * Connecteur de commande des machines industrielles ({@code docs/14-INDUSTRIE.md}). Un câble simple n'y
 * touche que {@link #RUN} ; un bus de 8 conducteurs donne aussi le choix et les états.
 */
public final class ControlPins {

    /** Entrée : marche. */
    public static final int RUN = 0;
    /** Entrées : numéro choisi, sur {@link #SELECT_BITS} conducteurs, poids faible d'abord. */
    public static final int SELECT = 1;
    public static final int SELECT_BITS = 3;
    /** Sorties : prête, en cycle, pièce finie, défaut. */
    public static final int READY = 4;
    public static final int BUSY = 5;
    public static final int DONE = 6;
    public static final int FAULT = 7;

    private static final int STATUS_MASK = 1 << READY | 1 << BUSY | 1 << DONE | 1 << FAULT;

    private ControlPins() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Un ordre reçu.
     *
     * @param run    vrai si la marche est demandée
     * @param select numéro choisi, de 0 à 7
     */
    public record Command(boolean run, int select) {

        /** Aucun ordre. */
        public static final Command NONE = new Command(false, 0);
    }

    /** Lit un ordre. Un conducteur en l'air ou indéterminé vaut 0 : rien ne démarre par erreur. */
    public static Command read(BusWord word) {
        int select = 0;
        for (int bit = 0; bit < SELECT_BITS; bit++) {
            if (word.signal(SELECT + bit) == Signal.HIGH) {
                select |= 1 << bit;
            }
        }
        return new Command(word.signal(RUN) == Signal.HIGH, select);
    }

    /** @return les quatre états, chacun piloté à 0 ou à 1 */
    public static BusWord status(boolean ready, boolean busy, boolean done, boolean fault) {
        int high = (ready ? 1 << READY : 0) | (busy ? 1 << BUSY : 0) | (done ? 1 << DONE : 0)
                | (fault ? 1 << FAULT : 0);
        return new BusWord(STATUS_MASK & ~high, high, 0);
    }

    /** @return un seul conducteur piloté, le premier : la sortie d'un capteur */
    public static BusWord single(boolean level) {
        return level ? new BusWord(0, 1, 0) : new BusWord(1, 0, 0);
    }
}
