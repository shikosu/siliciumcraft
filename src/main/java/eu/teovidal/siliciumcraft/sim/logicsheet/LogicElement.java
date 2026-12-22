package eu.teovidal.siliciumcraft.sim.logicsheet;

import java.util.UUID;

/**
 * Élément posé sur une feuille logique. L'interface est scellée : un {@code switch} qui oublie un
 * cas ne compile pas.
 */
public sealed interface LogicElement {

    /** Porte inventée, désignée par l'identifiant de son {@link GateModel}. */
    record Gate(UUID modelId) implements LogicElement {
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

    /** Générateur de test, dans l'éditeur seulement ; il démarre à 0. */
    record Clock(long halfPeriodPs) implements LogicElement {
    }

    /** Relie un bus à ses fils, dans les deux sens : éclateur ou regroupeur. */
    record Splitter(int width) implements LogicElement {
    }

    /** Sous-circuit, désigné par le nom de sa feuille dans la bibliothèque du plan. */
    record Chip(String sheetName) implements LogicElement {
    }
}
