package eu.teovidal.siliciumcraft.sim.invention;

import java.util.List;
import java.util.Optional;

/**
 * Famille logique visée par une invention : sa tension d'alimentation et les niveaux que
 * toute sortie doit respecter pour que deux portes de la même famille se comprennent.
 *
 * @param name           nom affiché
 * @param supplyV        tension d'alimentation VCC, en volts
 * @param maxOutputLowV  V_OL,max : une sortie à 0 doit rester en dessous, en volts
 * @param minOutputHighV V_OH,min : une sortie à 1 doit rester au-dessus, en volts
 */
public record LogicFamily(String name, double supplyV, double maxOutputLowV, double minOutputHighV) {

    /** CMOS sous 5 V : sorties presque égales aux rails, comme la série CD4000B. */
    public static final LogicFamily CMOS_5V = new LogicFamily("CMOS", 5.0, 0.05, 4.95);

    /** TTL standard (série 74). */
    public static final LogicFamily TTL_5V = new LogicFamily("TTL", 5.0, 0.4, 2.4);

    /** Résistances et transistors, sous 5 V. Valeurs de jeu : la RTL d'époque tournait sous 3,6 V. */
    public static final LogicFamily RTL_5V = new LogicFamily("RTL", 5.0, 0.3, 3.0);

    /** Familles proposées par le banc. */
    public static final List<LogicFamily> ALL = List.of(CMOS_5V, TTL_5V, RTL_5V);

    public LogicFamily {
        if (!(0.0 <= maxOutputLowV && maxOutputLowV < minOutputHighV && minOutputHighV <= supplyV)
                || Double.isInfinite(supplyV)) {
            throw new IllegalArgumentException("Niveaux incohérents, il faut 0 ≤ V_OL,max < V_OH,min ≤ VCC : "
                    + maxOutputLowV + " V, " + minOutputHighV + " V, " + supplyV + " V");
        }
    }

    /** @return {@code true} si cette tension de sortie est un 0 valable */
    public boolean isLow(double outputV) {
        return outputV <= maxOutputLowV;
    }

    /** @return {@code true} si cette tension de sortie est un 1 valable */
    public boolean isHigh(double outputV) {
        return outputV >= minOutputHighV;
    }

    /** @return la famille de ce nom : les schémas enregistrés ne gardent que le nom */
    public static Optional<LogicFamily> byName(String name) {
        return ALL.stream().filter(family -> family.name().equals(name)).findFirst();
    }
}
