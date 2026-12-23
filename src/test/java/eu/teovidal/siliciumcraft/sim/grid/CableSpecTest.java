package eu.teovidal.siliciumcraft.sim.grid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tests du câble de 1,5 mm² : résistance et modèle d'échauffement (docs/03). */
class CableSpecTest {

    private static final double REL_TOLERANCE = 1.0e-3;

    /** Durée d'un tick de jeu : 50 ms. */
    private static final double TICK_S = 0.05;

    private static final CableSpec CABLE = CableSpec.COPPER_1_5_MM2;

    private static double jouleW(double currentA) {
        return CABLE.blockResistanceOhm() * currentA * currentA;
    }

    /*
     * R      = 1,68e-8 × 1 / 1,5e-6 = 0,0112 Ω par bloc
     * P_cool = 0,0112 × 16² = 2,8672 W
     * masse  = 1,5e-6 × 1 × 8960 = 0,01344 kg
     * Q_max  = 0,01344 × 385 × 140 = 724,4 J
     */
    @Test
    @DisplayName("Grandeurs par bloc : 11,2 mΩ, 2,87 W évacués, 724 J avant de fondre")
    void blockQuantities() {
        assertEquals(0.0112, CABLE.blockResistanceOhm(), 0.0112 * REL_TOLERANCE);
        assertEquals(2.8672, CABLE.coolingW(), 2.8672 * REL_TOLERANCE);
        assertEquals(724.4, CABLE.heatLimitJ(), 724.4 * REL_TOLERANCE);
    }

    @Test
    @DisplayName("À I_max (16 A) la chaleur ne s'accumule pas, et un câble chaud refroidit à vide")
    void noHeatingUpToMaxCurrent() {
        assertEquals(0.0, CABLE.heatAfterJ(0.0, jouleW(16.0), TICK_S), 1.0e-9);
        // À vide pendant 1 s : 100 − 2,8672 = 97,13 J.
        assertEquals(97.1328, CABLE.heatAfterJ(100.0, 0.0, 1.0), 1.0e-6);
        // La chaleur ne devient jamais négative.
        assertEquals(0.0, CABLE.heatAfterJ(1.0, 0.0, 1.0));
    }

    /*
     * À 32 A (deux fois I_max) : P_J = 0,0112 × 1024 = 11,4688 W ; bilan 11,4688 − 2,8672
     * = 8,6016 W. Le câble fond au bout de 724,416 / 8,6016 = 84,2 s.
     */
    @Test
    @DisplayName("À 32 A, le câble atteint sa limite en 84 s environ")
    void meltsAtTwiceMaxCurrent() {
        double heatJ = 0.0;
        double elapsedS = 0.0;
        while (heatJ < CABLE.heatLimitJ()) {
            heatJ = CABLE.heatAfterJ(heatJ, jouleW(32.0), TICK_S);
            elapsedS += TICK_S;
            assertTrue(elapsedS < 200.0, "le câble aurait dû fondre");
        }
        assertEquals(84.2, elapsedS, 0.1);
    }

    /* R = 1,68e-8 / 6e-6 = 2,8 mΩ ; P_cool = 2,8 mΩ × 40² = 4,48 W ; Q_max = 4 × 724,4 J. */
    @Test
    @DisplayName("Câble de puissance : 2,8 mΩ, 4,48 W évacués, quatre fois plus de chaleur avant de fondre")
    void powerCable() {
        CableSpec power = CableSpec.COPPER_6_MM2;
        assertEquals(2.8e-3, power.blockResistanceOhm(), 2.8e-3 * REL_TOLERANCE);
        assertEquals(4.48, power.coolingW(), 4.48 * REL_TOLERANCE);
        assertEquals(4 * CABLE.heatLimitJ(), power.heatLimitJ(), REL_TOLERANCE);
    }
}
