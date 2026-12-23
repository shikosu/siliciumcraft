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
     * E_max  = 0,01344 × 385 × (140 − 50) = 465,7 J
     * τ      = 0,01344 × 385 × 50 / 2,8672 = 90,2 s
     */
    @Test
    @DisplayName("Grandeurs par bloc : 11,2 mΩ, 2,87 W évacués, 466 J avant de fondre, τ = 90 s")
    void blockQuantities() {
        assertEquals(0.0112, CABLE.blockResistanceOhm(), 0.0112 * REL_TOLERANCE);
        assertEquals(2.8672, CABLE.coolingW(), 2.8672 * REL_TOLERANCE);
        assertEquals(465.7, CABLE.heatLimitJ(), 465.7 * REL_TOLERANCE);
        assertEquals(90.23, CABLE.timeConstantS(), 90.23 * REL_TOLERANCE);
    }

    @Test
    @DisplayName("À I_max (16 A) la chaleur ne s'accumule pas, et un câble chaud refroidit à vide")
    void noHeatingUpToMaxCurrent() {
        assertEquals(0.0, CABLE.heatAfterJ(0.0, jouleW(16.0), TICK_S), 1.0e-9);
        // À vide, E tend vers −P_cool·τ = −258,72 J : après 1 s, −258,72 + 358,72·e^(−1/90,23) = 96,046 J.
        assertEquals(96.046, CABLE.heatAfterJ(100.0, 0.0, 1.0), 1.0e-3);
        // La chaleur ne devient jamais négative.
        assertEquals(0.0, CABLE.heatAfterJ(1.0, 0.0, 1.0));
    }

    /*
     * À 32 A (deux fois I_max) : E tend vers 258,72 × (4 − 1) = 776,2 J, et atteint 465,7 J au bout de
     * τ·ln(776,2 / (776,2 − 465,7)) = 90,23 × ln(2,5) = 82,7 s.
     */
    @Test
    @DisplayName("À 32 A, le câble atteint sa limite en 83 s environ")
    void meltsAtTwiceMaxCurrent() {
        double heatJ = 0.0;
        double elapsedS = 0.0;
        while (heatJ < CABLE.heatLimitJ()) {
            heatJ = CABLE.heatAfterJ(heatJ, jouleW(32.0), TICK_S);
            elapsedS += TICK_S;
            assertTrue(elapsedS < 200.0, "le câble aurait dû fondre");
        }
        assertEquals(82.7, elapsedS, 0.1);
    }

    @Test
    @DisplayName("Seuil permanent : 1,67 fois I_max ; en dessous, le câble chauffe sans jamais fondre")
    void toleratesAModerateOverload() {
        double hourS = 3600.0;
        assertTrue(CABLE.heatAfterJ(0.0, jouleW(1.66 * 16.0), hourS) < CABLE.heatLimitJ());
        assertTrue(CABLE.heatAfterJ(0.0, jouleW(1.69 * 16.0), hourS) > CABLE.heatLimitJ());
    }

    /* R = 1,68e-8 / 6e-6 = 2,8 mΩ ; P_cool = 2,8 mΩ × 40² = 4,48 W ; E_max = 4 × 465,7 J. */
    @Test
    @DisplayName("Câble de puissance : 2,8 mΩ, 4,48 W évacués, quatre fois plus de chaleur avant de fondre")
    void powerCable() {
        CableSpec power = CableSpec.COPPER_6_MM2;
        assertEquals(2.8e-3, power.blockResistanceOhm(), 2.8e-3 * REL_TOLERANCE);
        assertEquals(4.48, power.coolingW(), 4.48 * REL_TOLERANCE);
        assertEquals(4 * CABLE.heatLimitJ(), power.heatLimitJ(), REL_TOLERANCE);
    }
}
