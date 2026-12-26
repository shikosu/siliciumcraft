package eu.teovidal.siliciumcraft.sim.challenge;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;

/**
 * Pourquoi un circuit rate un défi, avec de quoi comprendre : le cas essayé, ce qui était demandé et ce qui a
 * été mesuré. L'interface en tire une phrase traduite ; les textes d'ici ne contiennent que des repères, des
 * nombres et des unités.
 */
public sealed interface ChallengeFailure {

    /** Le plan lui-même est incorrect (fil en l'air, sortance dépassée…). */
    record Refused(ErcIssue issue) implements ChallengeFailure {
    }

    /**
     * Une règle du défi n'est pas respectée.
     *
     * @param detail ports ou pièces en cause ; peut être vide
     */
    record Broken(Rule rule, String detail) implements ChallengeFailure {
    }

    /**
     * Une sortie logique est fausse.
     *
     * @param cycle    cycle d'horloge depuis le début de l'essai ; {@link #NO_CYCLE} sans horloge
     * @param inputs   entrées appliquées, « A=3 B=5 »
     * @param expected sorties attendues, « S=8 » ; un tiret pour une sortie libre
     * @param obtained sorties lues
     */
    record WrongOutput(int cycle, String inputs, String expected, String obtained) implements ChallengeFailure {
        public static final int NO_CYCLE = -1;
    }

    /**
     * Une grandeur analogique sort de sa tolérance.
     *
     * @param condition conditions de la mesure, « VCC = 9 V, I = 1 mA » ; peut être vide
     * @param value     valeur mesurée, dans l'unité de {@code check}
     * @param min       plus petite valeur permise ; −∞ sans minimum
     * @param max       plus grande valeur permise ; +∞ sans maximum
     */
    record OutOfRange(Check check, String condition, double value, double min, double max)
            implements ChallengeFailure {
    }

    /**
     * Un composant dépasse ses limites.
     *
     * @param unit unité de {@code value} et de {@code limit}
     */
    record Burnt(String ref, String condition, double value, double limit, String unit)
            implements ChallengeFailure {
    }

    /** Règles des bancs. Ajouter à la fin. */
    enum Rule {
        /** Port absent, ou de mauvaise largeur. */
        MISSING_PORTS,
        /** Entrée que le banc ne connaît pas : il ne saurait qu'y mettre. */
        EXTRA_INPUTS,
        /** Circuit combinatoire demandé, mais le plan a une mémoire. */
        HAS_MEMORY,
        /** Seules les bascules D mémorisent. */
        LATCH,
        /** L'horloge va directement, et seulement, à l'entrée d'horloge des bascules. */
        CLOCK,
        /** Boucle sans bascule. */
        LOOP,
        TOO_MANY_GATES,
        /** La simulation demande plus de calcul que le banc n'en permet. */
        OVERWORKED,
        /** Alimentation du schéma différente de celle du défi. */
        WRONG_SUPPLY,
        /** Le solveur ne trouve pas de point de repos dans les conditions données. */
        NO_REST_POINT,
        /** La sortie n'oscille pas, ou pas régulièrement. */
        NO_OSCILLATION,
        /** La sortie ne bascule jamais dans la plage essayée. */
        NEVER_SWITCHES,
        /** L'oscillateur vit sur l'énergie rangée dans ses condensateurs et ses bobines : il va s'arrêter. */
        RUNS_DOWN
    }

    /** Grandeur analogique vérifiée. Ajouter à la fin. */
    enum Check {
        OUTPUT_VOLTAGE("V"),
        CUTOFF("Hz"),
        CENTRE("Hz"),
        GAIN("dB"),
        FREQUENCY("Hz"),
        SWING("V"),
        HIGH_THRESHOLD("V"),
        LOW_THRESHOLD("V"),
        LOW_LEVEL("V"),
        HIGH_LEVEL("V"),
        QUALITY(""),
        DISTORTION("%");

        private final String unit;

        Check(String unit) {
            this.unit = unit;
        }

        public String unit() {
            return unit;
        }
    }
}
