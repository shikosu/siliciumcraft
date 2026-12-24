package eu.teovidal.siliciumcraft.client.rack;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.rack.BusTaps;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;

/** Les sélecteurs de conducteur de la façade. Passé le dernier choix, on revient au premier. */
public final class Selectors {

    private Selectors() {
    }

    /**
     * @param notches positions à avancer, négatif pour reculer
     * @return le geste qui choisit le conducteur ainsi atteint
     */
    public static RackEdit step(RackState state, Control selector, int notches) {
        return switch (selector) {
            case Control.ConverterTap tap -> {
                List<Integer> ranks = state.firstRanks(tap.slot());
                int at = ranks.indexOf(state.settings().taps().converters().get(tap.slot()));
                yield new RackEdit.TapConverter(tap.slot(), ranks.get(Math.floorMod(at + notches, ranks.size())));
            }
            case Control.GateTap tap -> new RackEdit.TapGate(tap.gate(), Math.floorMod(
                    state.settings().taps().gates().get(tap.gate()) + notches, BusTaps.CONDUCTORS));
            default -> throw new IllegalArgumentException("Pas un sélecteur : " + selector);
        };
    }
}
