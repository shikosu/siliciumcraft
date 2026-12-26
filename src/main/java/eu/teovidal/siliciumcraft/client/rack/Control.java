package eu.teovidal.siliciumcraft.client.rack;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Ce qu'on peut viser sur la façade : une prise, un réglage, un sélecteur ou le nom d'un module. */
public sealed interface Control {

    /** Départ de cordon : la sortie d'un module, ou une prise du panneau ({@link RackSource#origin}). */
    record Output(int origin) implements Control {

        public boolean isPanel() {
            return RackSource.of(origin).isPresent();
        }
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

    /** Premier conducteur du bus que lit un convertisseur. */
    record ConverterTap(int slot) implements Control {
    }

    /** Conducteur du bus d'une porte du panneau : 0 pour la porte A, 1 pour la porte B. */
    record GateTap(int gate) implements Control {
    }

    /** Nom d'un module : un clic ouvre sa fiche. */
    record Name(int slot) implements Control {
    }

    /** @return vrai pour une prise, où un cordon peut aller */
    default boolean isJack() {
        return this instanceof Output || this instanceof Input || this instanceof Speaker;
    }

    /** @return vrai pour un sélecteur de conducteur du bus */
    default boolean isSelector() {
        return this instanceof ConverterTap || this instanceof GateTap;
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
