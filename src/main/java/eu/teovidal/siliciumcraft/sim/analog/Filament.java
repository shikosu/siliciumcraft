package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Ce que la température de la cathode autorise, commun aux deux tubes. L'échauffement x vaut 0 à
 * froid et 1 sous la tension nominale du filament.
 *
 * <pre>
 *   T/T0 = x^¼                                          (le filament perd sa chaleur en rayonnant)
 *   I_em = I_0 · (T/T0)² · exp(−11,05·(T0/T − 1))       (Richardson : 1 eV, T0 = 1 050 K)
 *   I    = I_s · I_em / √(I_s² + I_em²)                 (I_s : courant si la cathode émettait sans limite)
 * </pre>
 *
 * L'émission nominale I_0 dépend du tube : la cathode d'une redresseuse émet bien plus que celle d'une
 * petite triode.
 *
 * <p>L'échauffement suit la puissance du filament, proportionnelle au carré de sa tension U_h, avec une
 * constante de temps τ = 10 s (choix de jeu), à la chauffe comme au refroidissement :
 * <pre>
 *   τ·dx/dt = x∞ − x          x∞ = (U_h / 6,3 V)²
 *   x(t + d) = x∞ + (x(t) − x∞)·e^(−d/τ)        (solution exacte, stable quel que soit d)
 * </pre>
 * À moins de {@link #SETTLED_HEAT} de x∞, x prend cette valeur : sans cela l'exponentielle ne finirait
 * jamais, et la carte ne s'endormirait pas (depuis le froid, elle y arrive en 85 s).
 */
final class Filament {

    /** Tension nominale du filament, en volts. */
    static final double NOMINAL_V = 6.3;
    /** Travail de sortie sur k·T0, sans unité. */
    private static final double WORK_RATIO = 11.05;

    /** Constante de temps thermique τ de la cathode, en secondes (choix de jeu). */
    private static final double TIME_S = 10.0;
    /** Écart à x∞ sous lequel la température est considérée établie (sans unité). */
    static final double SETTLED_HEAT = 2.0e-4;

    private Filament() {
    }

    /** @return x∞, l'échauffement final sous cette tension de filament (sans unité) */
    static double targetHeat(double heaterV) {
        double ratio = heaterV / NOMINAL_V;
        return ratio * ratio;
    }

    /** @return l'échauffement après {@code durationS} secondes sous la tension {@code heaterV} */
    static double drift(double heat, double heaterV, double durationS) {
        double target = targetHeat(heaterV);
        double next = target + (heat - target) * Math.exp(-durationS / TIME_S);
        return Math.abs(next - target) <= SETTLED_HEAT ? target : next;
    }

    /**
     * Ce que la carte compare à son seuil de sommeil. Tant que la température n'est pas établie, c'est
     * le chemin qui reste, et non celui du pas : des pas très courts feraient sinon croire au repos.
     */
    static double change(double heat, double heaterV, double startHeat) {
        double target = targetHeat(heaterV);
        return heat == target ? Math.abs(heat - startHeat) : Math.abs(target - heat);
    }

    /**
     * @param nominalA émission I_0 à la température nominale, en ampères
     * @return I_em, en ampères
     */
    static double emissionA(double heat, double nominalA) {
        if (!(heat > 0.0)) {
            return 0.0;
        }
        double temperature = Math.sqrt(Math.sqrt(heat)); // T/T0
        return nominalA * temperature * temperature
                * Math.exp(-WORK_RATIO * (1.0 / temperature - 1.0));
    }

    /**
     * Courant limité par l'émission, et ses pentes.
     *
     * @param currentA courant demandé par la géométrie du tube, en ampères
     * @param gmS      sa pente en tension de grille, en siemens
     * @param gpS      sa pente en tension d'anode, en siemens
     * @param heat     échauffement du filament
     * @param nominalA émission du tube à chaud, en ampères
     */
    static Anode limit(double currentA, double gmS, double gpS, double heat, double nominalA) {
        double emissionA = emissionA(heat, nominalA);
        if (emissionA == 0.0) {
            return new Anode(0.0, 0.0, 0.0);
        }
        double norm = Math.hypot(currentA, emissionA);
        double share = emissionA / norm;
        double slope = share * share * share; // dI/dI_s
        return new Anode(currentA * share, gmS * slope, gpS * slope);
    }

    /** Courant d'anode et ses deux pentes. */
    record Anode(double currentA, double gmS, double gpS) {
    }

    /**
     * Limitation de Newton d'un tube : la tension supposée bouge au plus de 1 V + |v| par itération.
     */
    static double limitStepV(double fromV, double toV) {
        double reachV = 1.0 + Math.abs(fromV);
        return Math.clamp(toV, fromV - reachV, fromV + reachV);
    }

    /** @throws IllegalArgumentException si l'échauffement n'est pas fini et positif */
    static void checkHeat(double heat, double heaterV) {
        if (!(heat >= 0.0 && heaterV >= 0.0) || Double.isInfinite(heat) || Double.isInfinite(heaterV)) {
            throw new IllegalArgumentException("Filament invalide : x = " + heat + ", " + heaterV + " V");
        }
    }
}
