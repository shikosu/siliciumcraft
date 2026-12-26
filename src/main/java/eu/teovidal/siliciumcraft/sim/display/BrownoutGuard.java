package eu.teovidal.siliciumcraft.sim.display;

/**
 * Protection d'un afficheur contre une source trop faible. Si la tension s'effondre <b>pendant qu'il est allumé</b>, il
 * éteint ses LED, ne prend plus que le courant de son électronique, et réessaie après un délai qui double à chaque
 * échec : 2 s, 4 s… jusqu'à 64 s. Sans elle, il rallumerait dès que la tension remonte, et clignoterait sans fin.
 *
 * <p>Une coupure franche (0 V) n'est pas un échec : au retour du courant, il se rallume tout de suite.
 */
public final class BrownoutGuard {

    /** Premier délai avant de réessayer, en ticks. */
    public static final int FIRST_DELAY_TICKS = 40;
    /** Plus long délai, en ticks. */
    public static final int MAX_DELAY_TICKS = 1280;
    /** Durée d'allumage après laquelle le délai revient au premier, en ticks. */
    public static final int STABLE_TICKS = 600;
    /** En dessous, ce n'est plus une sous-tension mais une coupure, en volts. */
    private static final double CUT_V = 0.01;

    private int delay = FIRST_DELAY_TICKS;
    private int wait;
    private int stable;
    private boolean on;
    private boolean tripped;

    /** @return vrai tant que la protection retient les LED éteintes */
    public boolean tripped() {
        return tripped;
    }

    /**
     * À appeler une fois par tick.
     *
     * @param voltageV tension à la prise, en volts
     * @return vrai si les LED peuvent être allumées
     */
    public boolean update(double voltageV) {
        if (voltageV <= CUT_V) {
            tripped = false;
            on = false;
            stable = 0;
            delay = FIRST_DELAY_TICKS;
            return false;
        }
        if (tripped) {
            if (wait > 0) {
                wait--;
                return false;
            }
            if (voltageV < LedSupply.MIN_V) {
                return false;
            }
            tripped = false;
        }
        if (voltageV < LedSupply.MIN_V) {
            if (on) {
                tripped = true;
                wait = delay;
                delay = Math.min(2 * delay, MAX_DELAY_TICKS);
            }
            on = false;
            stable = 0;
            return false;
        }
        on = true;
        if (stable < STABLE_TICKS && ++stable == STABLE_TICKS) {
            delay = FIRST_DELAY_TICKS;
        }
        return true;
    }
}
