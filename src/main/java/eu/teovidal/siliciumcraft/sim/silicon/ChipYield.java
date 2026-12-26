package eu.teovidal.siliciumcraft.sim.silicon;

import java.util.random.RandomGenerator;

/** Rendement de fabrication : modèle de Poisson de {@code docs/07-FABRICATION.md}. */
public final class ChipYield {

    /**
     * Défauts d'un wafer neuf, en centièmes de défaut par cm². Un entier, et non un {@code double} : deux
     * wafers qui ont suivi le même chemin doivent être égaux, sinon ils ne s'empilent pas.
     */
    public static final int NEW_WAFER_DEFECTS = 50;
    /** Wafer tiré d'un lingot refondu, donc plus pur. */
    public static final int REFINED_WAFER_DEFECTS = 10;
    /** Défauts par cm² représentés par une unité. */
    private static final double PER_CM2 = 0.01;

    /** Défauts dus à la machine elle-même, à chaque passage, en centièmes par cm². */
    private static final double MACHINE_DEFECTS = 2.5;
    /** Défauts dus aux poussières de l'air libre (ISO 9), à chaque passage au tier 1, en centièmes par cm². */
    private static final double DUST_DEFECTS = 60.0;

    /**
     * Rebuts d'un wafer entièrement raté. Il vaut un silicium (8 siliciums donnent 8 wafers), et ce nombre de
     * rebuts en redonne un : recycler ne rapporte jamais plus que ce qu'on a mis.
     */
    public static final int SCRAP_PER_WAFER = 8;

    private ChipYield() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return des défauts par cm², à partir de centièmes de défaut par cm² */
    public static double perCm2(int defects) {
        return defects * PER_CM2;
    }

    /**
     * Défauts ajoutés par un passage dans une machine (insolation ou procédé).
     *
     * @param isoClass propreté de l'air autour de la machine, voir {@link CleanAir#isoClass}
     * @return des centièmes de défaut par cm²
     */
    public static int addedDefects(Lithography tier, int isoClass) {
        return (int) Math.round(MACHINE_DEFECTS
                + DUST_DEFECTS * tier.dustSensitivity() * Math.pow(10, isoClass - CleanAir.OPEN_AIR_ISO));
    }

    /**
     * Probabilité qu'une puce n'ait aucun défaut : Y = exp(−A·D₀).
     *
     * @param areaCm2 surface de la puce, en cm²
     * @param defects défauts du wafer, en centièmes par cm²
     */
    public static double of(double areaCm2, int defects) {
        return Math.exp(-areaCm2 * defects * PER_CM2);
    }

    /** @return les rebuts d'un wafer de {@code dies} puces dont {@code bad} sont ratées, arrondis en dessous */
    public static int scrap(int bad, int dies) {
        return bad * SCRAP_PER_WAFER / dies;
    }

    /** @return le nombre de puces bonnes sur {@code dies}, tirées une par une */
    public static int draw(int dies, double yield, RandomGenerator random) {
        int good = 0;
        for (int i = 0; i < dies; i++) {
            good += random.nextDouble() < yield ? 1 : 0;
        }
        return good;
    }
}
