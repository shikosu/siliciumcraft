package eu.teovidal.siliciumcraft.sim.display;

/**
 * Nombre de LED déclaré au réseau d'énergie. Recalculer tout le réseau à chaque chiffre qui change coûterait cher : le
 * nombre est arrondi au palier supérieur, monte tout de suite, et ne redescend qu'après être resté plus bas un moment.
 * Un compteur qui défile garde ainsi une charge constante.
 */
public final class LoadSteps {

    /** Durée pendant laquelle le nombre doit rester sous le palier avant que la charge baisse, en ticks. */
    public static final int HOLD_TICKS = 40;

    private final int step;
    private int declared;
    private int below;
    private int peak;

    /** @param step taille d'un palier, en LED */
    public LoadSteps(int step) {
        this.step = step;
    }

    /** @return le nombre de LED à présenter au réseau */
    public int declared() {
        return declared;
    }

    /**
     * Retire tout de suite la charge des LED, sans attendre : elles viennent d'être coupées par la protection.
     *
     * @return vrai si le nombre déclaré a changé
     */
    public boolean clear() {
        boolean changed = declared != 0;
        declared = 0;
        below = 0;
        peak = 0;
        return changed;
    }

    /**
     * À appeler une fois par tick.
     *
     * @param lit LED allumées pendant ce tick
     * @return vrai si le nombre déclaré a changé, et donc que le réseau doit être recalculé
     */
    public boolean update(int lit) {
        int wanted = (lit + step - 1) / step * step;
        if (wanted >= declared) {
            below = 0;
            peak = 0;
            boolean changed = wanted > declared;
            declared = wanted;
            return changed;
        }
        peak = Math.max(peak, wanted);
        if (++below < HOLD_TICKS) {
            return false;
        }
        declared = peak; // le plus haut palier vu pendant l'attente
        below = 0;
        peak = 0;
        return true;
    }
}
