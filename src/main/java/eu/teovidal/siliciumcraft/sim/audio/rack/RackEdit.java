package eu.teovidal.siliciumcraft.sim.audio.rack;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Un geste sur la façade. Le client l'applique et l'envoie, le serveur le vérifie avec {@link RackState#edit}, puis
 * l'annonce aux autres joueurs qui voient le rack : chacun applique le même code. {@link RackSync} les remet d'accord.
 *
 * <p>Les valeurs arrivent du réseau : elles peuvent être n'importe quoi.
 */
public sealed interface RackEdit {

    /** Tire un cordon ; il remplace celui qui était dans l'entrée. */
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

    /** @return vrai si ce geste relâche une porte */
    default boolean closesGate() {
        return this instanceof SetLevel set && set.input() == JackSignal.GATE && set.volts() == 0.0;
    }
}
