package eu.teovidal.siliciumcraft.sim.silicon;

import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;

/**
 * Ce que devient une porte quand on la grave au lieu de souder ses transistors : les capacités sont
 * bien plus faibles, donc les retards (R·C) et l'énergie de commutation (C·V²/2) aussi.
 *
 * @param delay  facteur sur tous les temps, dans ]0 ; 1] (sans unité)
 * @param energy facteur sur l'énergie de commutation et la puissance statique, dans ]0 ; 1] (sans unité)
 */
public record GateScale(double delay, double energy) {

    /** Transistors discrets. */
    public static final GateScale NONE = new GateScale(1.0, 1.0);

    public GateScale {
        if (!(delay > 0.0 && delay <= 1.0 && energy > 0.0 && energy <= 1.0)) {
            throw new IllegalArgumentException("Facteurs hors de ]0 ; 1] : " + delay + ", " + energy);
        }
    }

    /** @return les caractéristiques de la porte gravée ; un temps non nul reste d'au moins 1 ps */
    public GateSpecs apply(GateSpecs specs) {
        if (equals(NONE)) {
            return specs;
        }
        return new GateSpecs(shorten(specs.propagationDelayPs()), shorten(specs.setupTimePs()),
                shorten(specs.clockToOutputPs()), specs.switchingEnergyJ() * energy,
                specs.staticPowerW() * energy, specs.fanOut());
    }

    private long shorten(long ps) {
        return ps == 0 ? 0 : Math.max(1, Math.round(ps * delay));
    }
}
