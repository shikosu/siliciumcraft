package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Caractéristiques d'une porte, mesurées par le banc d'invention sur le circuit
 * du joueur. Deux NAND inventées peuvent donc avoir des valeurs différentes.
 *
 * <p>Les temps sont en <b>picosecondes entières</b> ({@code long}) : additionner
 * des millions de retards en {@code double} accumulerait des erreurs d'arrondi, et
 * deux événements simultanés ne tomberaient plus à la même date.
 *
 * @param propagationDelayPs t_pd, retard entrée → sortie ; 0 si sans objet (verrou D, bascule D)
 * @param setupTimePs        t_setup, durée pendant laquelle D doit être stable avant
 *                           le front ; 0 pour une porte combinatoire
 * @param clockToOutputPs    t_clk→q, retard horloge → sortie d'un verrou D ou d'une
 *                           bascule D ; 0 pour les autres portes
 * @param switchingEnergyJ   énergie dissipée à chaque commutation de la sortie, en joules
 * @param staticPowerW       puissance consommée au repos, en watts
 * @param fanOut             sortance : nombre d'entrées que la sortie peut piloter
 */
public record GateSpecs(long propagationDelayPs, long setupTimePs, long clockToOutputPs,
                        double switchingEnergyJ, double staticPowerW, int fanOut) {

    /**
     * Plus grand temps accepté : 1 s. Un relais est de l'ordre de la milliseconde ;
     * cette borne garantit surtout que les sommes de retards tiennent dans un {@code long}.
     */
    public static final long MAX_DELAY_PS = 1_000_000_000_000L;

    public GateSpecs {
        requireDelay("t_pd", propagationDelayPs);
        requireDelay("t_setup", setupTimePs);
        requireDelay("t_clk→q", clockToOutputPs);
        requirePositive("Énergie par commutation", switchingEnergyJ, "J");
        requirePositive("Puissance statique", staticPowerW, "W");
        if (fanOut < 1) {
            throw new IllegalArgumentException("Sortance invalide (>= 1 requis) : " + fanOut);
        }
    }

    /** Caractéristiques d'une porte sans horloge : porte simple, tampon 3 états, verrou SR. */
    public static GateSpecs combinational(long propagationDelayPs, double switchingEnergyJ,
                                          double staticPowerW, int fanOut) {
        return new GateSpecs(propagationDelayPs, 0, 0, switchingEnergyJ, staticPowerW, fanOut);
    }

    /** Caractéristiques d'un verrou D ou d'une bascule D. */
    public static GateSpecs clocked(long setupTimePs, long clockToOutputPs, double switchingEnergyJ,
                                    double staticPowerW, int fanOut) {
        return new GateSpecs(0, setupTimePs, clockToOutputPs, switchingEnergyJ, staticPowerW, fanOut);
    }

    private static void requireDelay(String quantity, long delayPs) {
        if (delayPs < 0 || delayPs > MAX_DELAY_PS) {
            throw new IllegalArgumentException(quantity + " invalide (entre 0 et " + MAX_DELAY_PS
                    + " ps requis) : " + delayPs + " ps");
        }
    }

    private static void requirePositive(String quantity, double value, String unit) {
        if (!(value >= 0.0) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(
                    quantity + " invalide (finie et >= 0 requise) : " + value + " " + unit);
        }
    }
}
