package eu.teovidal.siliciumcraft.sim.grid;

/**
 * Caractéristiques d'un câble de cuivre : résistance par bloc et modèle d'échauffement
 * (voir {@code docs/03-ENERGIE.md}).
 *
 * <p>Modèle thermique, pour un bloc de câble. Un vrai câble perd une chaleur proportionnelle à son
 * échauffement θ : sous I_max il se stabilise à θ = 50 K (âme à 70 °C, limite permanente du PVC). E est la
 * chaleur <b>au-delà</b> de ce régime nominal, seule à calculer :
 * <pre>
 *   dE/dt = R·(I² − I_max²) − E/τ        avec E ≥ 0 et τ = m·c·50 K / (R·I_max²) ≈ 90 s
 * </pre>
 * En dessous de I_max, E reste nul et rien n'est à calculer. Au-dessus, E tend vers
 * m·c·50 K·((I/I_max)² − 1) : l'isolant ne cède qu'au-delà de √(140/50) = 1,67·I_max en permanence, et
 * d'autant plus vite que la surintensité est forte. Un disjoncteur de calibre I_max, qui déclenche dès
 * 1,3·I_max, protège donc toujours son câble.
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

    /** Échauffement permanent sous I_max, en kelvins : de 20 °C à 70 °C, la limite permanente du PVC. */
    static final double RATED_RISE_K = 50.0;

    /** Câble de cuivre du jeu : 1,5 mm², 16 A ({@code docs/03-ENERGIE.md}). */
    public static final CableSpec COPPER_1_5_MM2 = new CableSpec(1.5e-6, 16.0);

    /** Câble de puissance : 6 mm², 40 A ({@code docs/03-ENERGIE.md}). */
    public static final CableSpec COPPER_6_MM2 = new CableSpec(6.0e-6, 40.0);

    /** @return résistance d'un bloc de câble, R = ρ·L / S, en ohms */
    public double blockResistanceOhm() {
        return COPPER_RESISTIVITY_OHM_M * BLOCK_LENGTH_M / sectionM2;
    }

    /** @return puissance évacuée par bloc en régime nominal, P_cool = R·I_max², en watts */
    public double coolingW() {
        return blockResistanceOhm() * maxCurrentA * maxCurrentA;
    }

    /** @return capacité thermique d'un bloc, m·c, en joules par kelvin */
    private double heatCapacityJPerK() {
        return sectionM2 * BLOCK_LENGTH_M * COPPER_DENSITY_KG_PER_M3 * COPPER_HEAT_CAPACITY_J_PER_KG_K;
    }

    /** @return constante de temps thermique τ, en secondes */
    public double timeConstantS() {
        return heatCapacityJPerK() * RATED_RISE_K / coolingW();
    }

    /** @return chaleur E, au-delà du régime nominal, à laquelle l'isolant cède, en joules par bloc */
    public double heatLimitJ() {
        return heatCapacityJPerK() * (INSULATION_MAX_RISE_K - RATED_RISE_K);
    }

    /**
     * Chaleur E d'un bloc de câble après un pas de temps (solution exacte, stable quel que soit le pas).
     *
     * @param heatJ     chaleur au début du pas, en joules
     * @param jouleW    puissance dissipée par effet Joule, en watts
     * @param timeStepS durée du pas, en secondes
     * @return chaleur à la fin du pas, jamais négative, en joules
     */
    public double heatAfterJ(double heatJ, double jouleW, double timeStepS) {
        double timeConstantS = timeConstantS();
        double finalJ = (jouleW - coolingW()) * timeConstantS;
        return Math.max(0.0, finalJ + (heatJ - finalJ) * Math.exp(-timeStepS / timeConstantS));
    }
}
