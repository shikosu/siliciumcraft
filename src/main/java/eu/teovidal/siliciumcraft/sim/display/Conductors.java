package eu.teovidal.siliciumcraft.sim.display;

import eu.teovidal.siliciumcraft.sim.board.BusWord;

/** Ce qu'un afficheur comprend d'un bus : un conducteur vaut 1 ou rien. */
public final class Conductors {

    private Conductors() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return les conducteurs franchement à 1 ; Z, X et les conflits valent 0 (décisions D88 et D146) */
    public static int ones(BusWord word) {
        return word.high() & ~word.low() & ~word.unknown();
    }
}
