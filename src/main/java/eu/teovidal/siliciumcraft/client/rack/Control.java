package eu.teovidal.siliciumcraft.client.rack;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Ce qu'on peut viser sur la façade : une prise, un réglage ou le nom d'un module. */
public sealed interface Control {

    /** Sortie d'un module. */
    record Output(int slot) implements Control {
    }

    /** Entrée d'un module. */
    record Input(int slot, JackSignal signal) implements Control {
    }

    /** Prise de sortie du rack. */
    record Speaker() implements Control {
    }

    /** Bouton d'une entrée sans cordon ; un poussoir si c'est une porte. */
    record Level(int slot, JackSignal signal) implements Control {
    }

    /** Potentiomètre du circuit d'un module. */
    record Pot(int slot, int index) implements Control {
    }

    record Volume() implements Control {
    }

    /** Nom d'un module : un clic ouvre sa fiche. */
    record Name(int slot) implements Control {
    }

    /** @return vrai pour une prise, où un cordon peut aller */
    default boolean isJack() {
        return this instanceof Output || this instanceof Input || this instanceof Speaker;
    }

    /** @return vrai pour un bouton rond ; le poussoir d'une porte n'en est pas un */
    default boolean isKnob() {
        return this instanceof Pot || this instanceof Volume
                || this instanceof Level level && level.signal() != JackSignal.GATE;
    }

    /** @return vrai pour le poussoir d'une porte */
    default boolean isGate() {
        return this instanceof Level level && level.signal() == JackSignal.GATE;
    }
}
