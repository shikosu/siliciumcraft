package eu.teovidal.siliciumcraft.sim.grid;

/**
 * Caractéristiques d'un câble de cuivre : résistance par bloc et modèle d'échauffement
 * (voir {@code docs/03-ENERGIE.md}).
 *
 * <p>Modèle thermique, pour un bloc de câble qui dissipe P_J = R·I² :
 * <pre>
 *   dQ/dt = P_J − P_cool        avec P_cool = R·I_max² (constant) et Q ≥ 0
 * </pre>
 * Le refroidissement est choisi pour compenser exactement l'effet Joule à I_max : en
 * dessous, la chaleur Q ne s'accumule jamais ; au-dessus, elle monte d'autant plus vite
 * que la surintensité est forte (comme un fusible temporisé).
 *
 * @param sectionM2   section du conducteur en m²
 * @param maxCurrentA courant maximal permanent I_max en ampères
 */
public record CableSpec(double sectionM2, double maxCurrentA) {

    /** Un bloc de Minecraft mesure 1 m de côté. */
    public static final double BLOCK_LENGTH_M = 1.0;

    /** Résistivité du cuivre à 20 °C, en Ω·m ({@code docs/03-ENERGIE.md}). */
    public static final double COPPER_RESISTIVITY_OHM_M = 1.68e-8;

    /** Masse volumique du cuivre, en kg/m³. */
    static final double COPPER_DENSITY_KG_PER_M3 = 8960.0;

    /** Capacité thermique massique du cuivre, en J/(kg·K). */
    static final double COPPER_HEAT_CAPACITY_J_PER_KG_K = 385.0;

    /**
     * Échauffement qui détruit l'isolant, en kelvins : de 20 °C à 160 °C, la limite
     * usuelle d'un isolant PVC en surcharge brève.
     */
    static final double INSULATION_MAX_RISE_K = 140.0;

    /** Câble de cuivre du jeu : 1,5 mm², 16 A ({@code docs/03-ENERGIE.md}). */
    public static final CableSpec COPPER_1_5_MM2 = new CableSpec(1.5e-6, 16.0);

    /** Câble de puissance : 6 mm², 40 A ({@code docs/03-ENERGIE.md}). */
    public static final CableSpec COPPER_6_MM2 = new CableSpec(6.0e-6, 40.0);

    /** @return résistance d'un bloc de câble, R = ρ·L / S, en ohms */
    public double blockResistanceOhm() {
        return COPPER_RESISTIVITY_OHM_M * BLOCK_LENGTH_M / sectionM2;
    }

    /** @return puissance évacuée par bloc, P_cool = R·I_max², en watts */
    public double coolingW() {
        return blockResistanceOhm() * maxCurrentA * maxCurrentA;
    }

    /** @return chaleur stockée par bloc quand l'isolant cède, Q = m·c·ΔT, en joules */
    public double heatLimitJ() {
        double massKg = sectionM2 * BLOCK_LENGTH_M * COPPER_DENSITY_KG_PER_M3;
        return massKg * COPPER_HEAT_CAPACITY_J_PER_KG_K * INSULATION_MAX_RISE_K;
    }

    /**
     * Chaleur d'un bloc de câble après un pas de temps.
     *
     * @param heatJ     chaleur au début du pas, en joules
     * @param jouleW    puissance dissipée par effet Joule, en watts
     * @param timeStepS durée du pas, en secondes
     * @return chaleur à la fin du pas, jamais négative, en joules
     */
    public double heatAfterJ(double heatJ, double jouleW, double timeStepS) {
        return Math.max(0.0, heatJ + (jouleW - coolingW()) * timeStepS);
    }
}
