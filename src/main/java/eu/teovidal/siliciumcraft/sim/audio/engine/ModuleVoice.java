package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Un module qui joue : il rejoue en direct les mesures du banc, sans simuler le circuit (voir {@code docs/15-AUDIO.md}
 * §7). Une voix a une mémoire (phase, filtres) : elle ne sert qu'à un seul module, sur un seul fil.
 */
public interface ModuleVoice {

    /** Cadence des échantillons, en hertz. */
    int RATE_HZ = 48_000;
    /** Échantillons d'un bloc, au plus : 0,67 ms. */
    int MAX_BLOCK = 32;
    /** Aucune sortie ne dépasse les rails, en volts. */
    double RAIL_V = 12.0;

    /** @return les jacks d'entrée, dans l'ordre où {@link #process} les attend ; un module n'en a qu'un par signal */
    List<JackSignal> inputs();

    /**
     * Calcule les échantillons suivants. N'alloue rien : la méthode est appelée 1 500 fois par seconde.
     *
     * @param inputs une ligne par jack de {@link #inputs}, en volts ; un jack débranché est à 0 V. Une valeur non
     *               finie compte pour 0 V. Les lignes ne sont jamais modifiées
     * @param output échantillons calculés, en volts, toujours finis et bornés à ±{@link #RAIL_V}
     * @param count  nombre d'échantillons, de 1 à {@link #MAX_BLOCK}
     */
    void process(double[][] inputs, double[] output, int count);

    /**
     * Prend la suite d'une voix du même module, dont le circuit a été remesuré : une note tenue ne rejoue pas son
     * attaque, une période ne repart pas du début. À appeler juste avant le premier {@link #process}, sur le fil des
     * deux voix. Sans effet sur une voix qui n'a rien à reprendre, ou d'un autre genre.
     *
     * @param before ancienne voix ; elle n'est pas modifiée
     */
    default void continueFrom(ModuleVoice before) {
    }
}
