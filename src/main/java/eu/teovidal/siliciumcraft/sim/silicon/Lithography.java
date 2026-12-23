package eu.teovidal.siliciumcraft.sim.silicon;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.logic.GateScale;

/**
 * Tiers de lithographie. Un tier plus fin grave des transistors plus petits, donc plus rapides et plus
 * économes, mais il demande plus de couches et souffre de poussières plus petites. Surfaces : valeurs de
 * jeu de {@code docs/07-FABRICATION.md}.
 */
public enum Lithography {

    /** Insolation par contact : un niveau de métal, soit 7 masques, le minimum réel en CMOS. */
    T1(1.0e-4, new GateScale(1.0 / 2.0, 1.0 / 10.0), 1.0, 1),
    /** Photorépéteur. */
    T2(1.0e-5, new GateScale(1.0 / 6.0, 1.0 / 30.0), 3.0, 2),
    /** Laser à excimère. */
    T3(1.0e-6, new GateScale(1.0 / 20.0, 1.0 / 100.0), 10.0, 3);

    private final double transistorCm2;
    private final GateScale scale;
    private final double dustSensitivity;
    private final List<ProcessStep> steps;

    Lithography(double transistorCm2, GateScale scale, double dustSensitivity, int metalLevels) {
        this.transistorCm2 = transistorCm2;
        this.scale = scale;
        this.dustSensitivity = dustSensitivity;
        this.steps = steps(metalLevels);
    }

    private static List<ProcessStep> steps(int metalLevels) {
        List<ProcessStep> steps = new ArrayList<>(List.of(ProcessStep.ISOLATION, ProcessStep.WELL,
                ProcessStep.GATE, ProcessStep.N_IMPLANT, ProcessStep.P_IMPLANT, ProcessStep.CONTACT,
                ProcessStep.METAL));
        for (int level = 2; level <= metalLevels; level++) {
            steps.add(ProcessStep.VIA);
            steps.add(ProcessStep.METAL);
        }
        return List.copyOf(steps);
    }

    /** @return surface moyenne d'un transistor avec ses connexions, en cm² */
    public double transistorCm2() {
        return transistorCm2;
    }

    /** @return ce que gagne une porte gravée à ce tier, par rapport à des transistors discrets */
    public GateScale scale() {
        return scale;
    }

    /**
     * Plus la gravure est fine, plus de poussières sont assez grosses pour tuer une puce.
     *
     * @return nombre de poussières mortelles, rapporté à celui du tier 1 (sans unité)
     */
    public double dustSensitivity() {
        return dustSensitivity;
    }

    /** @return les couches, dans l'ordre de fabrication : une par masque */
    public List<ProcessStep> steps() {
        return steps;
    }
}
