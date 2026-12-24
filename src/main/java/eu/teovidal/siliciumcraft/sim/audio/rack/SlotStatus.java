package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;

/**
 * Ce que la façade montre d'un module posé. S'il ne joue pas, n'est pas en cours de mesure et n'est pas refusé, sa
 * fiche est abîmée : ni le banc ni le moteur n'ont pu la lire.
 *
 * @param playing   une voix joue ; pendant une mesure, c'est encore l'ancienne
 * @param measuring le banc mesure la position actuelle des potentiomètres, ou la voix se construit
 * @param rejected  pourquoi le banc a refusé la dernière position mesurée : le module est muet
 */
public record SlotStatus(boolean playing, boolean measuring, Optional<AudioReport.Rejected> rejected) {

    /** Un emplacement vide. */
    public static final SlotStatus EMPTY = new SlotStatus(false, false, Optional.empty());

    SlotStatus whileMeasuring() {
        return new SlotStatus(playing, true, rejected);
    }
}
