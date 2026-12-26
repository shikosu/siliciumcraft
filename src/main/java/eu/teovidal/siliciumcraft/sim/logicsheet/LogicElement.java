package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.List;
import java.util.UUID;

/**
 * Élément posé sur une feuille logique. L'interface est scellée : un {@code switch} qui oublie un
 * cas ne compile pas.
 */
public sealed interface LogicElement {

    /** @return la répétition de l'élément ; seules les portes et les sous-circuits en ont une */
    default Repeat repeat() {
        return Repeat.ONCE;
    }

    /** Porte inventée, désignée par l'identifiant de son {@link GateModel}. */
    record Gate(UUID modelId, Repeat repeat) implements LogicElement {

        public Gate(UUID modelId) {
            this(modelId, Repeat.ONCE);
        }
    }

    /** Entrée du circuit ; le repère de l'élément est son nom. */
    record Input(int width) implements LogicElement {
    }

    /** Sortie du circuit ; le repère de l'élément est son nom. */
    record Output(int width) implements LogicElement {
    }

    /**
     * Niveau permanent.
     *
     * @param value valeur, bit 0 = poids faible
     */
    record Constant(int width, int value) implements LogicElement {
    }

    /**
     * Horloge ; elle démarre à 0.
     *
     * @param quartz {@code true} pour un oscillateur à quartz, soudé sur la carte ; {@code false} pour un
     *               générateur de test, qui n'existe que dans l'éditeur (sur la carte, c'est une entrée)
     */
    record Clock(long halfPeriodPs, boolean quartz) implements LogicElement {

        /** Plus longue demi-période : 1 s, en picosecondes. */
        public static final long MAX_HALF_PERIOD_PS = 1_000_000_000_000L;
        /** Plus courte demi-période d'un quartz : 200 MHz, le haut de gamme des oscillateurs du commerce. */
        public static final long MIN_QUARTZ_HALF_PERIOD_PS = 2_500L;

        /** Générateur de test. */
        public Clock(long halfPeriodPs) {
            this(halfPeriodPs, false);
        }

        public boolean isValid() {
            return halfPeriodPs >= (quartz ? MIN_QUARTZ_HALF_PERIOD_PS : 1) && halfPeriodPs <= MAX_HALF_PERIOD_PS;
        }
    }

    /** Relie un bus à ses fils, dans les deux sens : éclateur ou regroupeur. */
    record Splitter(int width) implements LogicElement {
    }

    /**
     * Éclateur à tranches : un bus d'un côté, une broche par tranche de l'autre, dans les deux sens. Comme
     * l'éclateur bit à bit, il n'a aucune porte.
     *
     * @param width  largeur du bus
     * @param slices tranches, dans l'ordre des broches
     */
    record Slicer(int width, List<Slice> slices) implements LogicElement {

        public Slicer {
            slices = List.copyOf(slices);
        }
    }

    /**
     * Étiquette de net, comme les « labels » de KiCad : toutes les étiquettes de même nom d'une même
     * feuille sont reliées, sans fil. Le nom désigne le net ; le repère de l'élément reste unique.
     */
    record Label(String name, int width) implements LogicElement {
    }

    /** Sous-circuit, désigné par le nom de sa feuille dans la bibliothèque du plan. */
    record Chip(String sheetName, Repeat repeat) implements LogicElement {

        public Chip(String sheetName) {
            this(sheetName, Repeat.ONCE);
        }
    }
}
