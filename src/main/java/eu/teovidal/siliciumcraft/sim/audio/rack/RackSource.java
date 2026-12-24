package eu.teovidal.siliciumcraft.sim.audio.rack;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Prises de sortie du panneau d'entrée du rack : ce qui vient du bloc clavier et du bus. On en tire des cordons comme
 * d'un module ; elles suivent les emplacements dans la numérotation des départs de cordon.
 */
public enum RackSource {

    /** Hauteur de la dernière touche enfoncée, 1 V par octave, 0 V au do du milieu. */
    KEYBOARD_PITCH(JackSignal.PITCH),
    /** 5 V tant qu'une touche est enfoncée. */
    KEYBOARD_GATE(JackSignal.GATE),
    /** 5 V tant que le conducteur choisi du bus est à 1. */
    GATE_A(JackSignal.GATE),
    GATE_B(JackSignal.GATE);

    /** Nombre de départs de cordon possibles : les emplacements, puis ces prises. */
    public static final int ORIGINS = RackSettings.SLOTS + values().length;

    private final JackSignal signal;

    RackSource(JackSignal signal) {
        this.signal = signal;
    }

    public JackSignal signal() {
        return signal;
    }

    /** @return son numéro dans {@link RackSettings.Cable#from} */
    public int origin() {
        return RackSettings.SLOTS + ordinal();
    }

    /** @return la prise de ce numéro ; vide si c'est un emplacement */
    public static Optional<RackSource> of(int origin) {
        return origin < RackSettings.SLOTS || origin >= ORIGINS ? Optional.empty()
                : Optional.of(values()[origin - RackSettings.SLOTS]);
    }
}
