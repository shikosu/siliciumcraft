package eu.teovidal.siliciumcraft.sim.audio.rack;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Un geste sur la façade. Le client l'applique et l'envoie, le serveur le vérifie avec {@link RackState#edit}, puis
 * l'annonce aux autres joueurs qui voient le rack : chacun applique le même code. {@link RackSync} les remet d'accord.
 *
 * <p>Les valeurs arrivent du réseau : elles peuvent être n'importe quoi.
 */
public sealed interface RackEdit {

    /** Tire un cordon, depuis un module ou une prise du panneau ; il remplace celui qui était dans l'entrée. */
    record Plug(int from, int to, JackSignal input) implements RackEdit {
    }

    /** Retire le cordon d'une entrée. */
    record Unplug(int to, JackSignal input) implements RackEdit {
    }

    /** Branche la sortie d'un module à la prise de sortie du rack, ou rien avec {@link RackSettings#NO_OUTPUT}. */
    record PlugOutput(int from) implements RackEdit {
    }

    /** Règle une entrée sans cordon : bouton d'une hauteur ou d'une commande, poussoir d'une porte. */
    record SetLevel(int slot, JackSignal input, double volts) implements RackEdit {
    }

    /** Tourne un potentiomètre du circuit. */
    record TurnPot(int slot, int index, double position) implements RackEdit {
    }

    record SetVolume(double volume) implements RackEdit {
    }

    /** Choisit le premier conducteur du bus que lit un convertisseur. */
    record TapConverter(int slot, int firstRank) implements RackEdit {
    }

    /** Choisit le conducteur du bus d'une porte du panneau, de 0 (porte A) à 1 (porte B). */
    record TapGate(int gate, int rank) implements RackEdit {
    }

    /** @return vrai si ce geste relâche une porte */
    default boolean closesGate() {
        return this instanceof SetLevel set && set.input() == JackSignal.GATE && set.volts() == 0.0;
    }
}
