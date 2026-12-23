package eu.teovidal.siliciumcraft.sim.grid;

/**
 * Accumulateur au plomb : quatre batteries 12 V / 7 Ah, un chargeur et un convertisseur de sortie. Il est à tout
 * instant <b>soit</b> une charge, <b>soit</b> une source, <b>soit</b> débranché. Valeurs d'après la fiche Yuasa
 * NP7-12L (https://docs.rs-online.com/0504/A700000016238796.pdf, p. 1).
 *
 * <p><b>État</b> : la charge Q, en coulombs, additionnée sur les quatre batteries. Elle ne dépend pas du couplage
 * (4 en parallèle = 12 V, 2 × 2 = 24 V, 4 en série = 48 V). L'énergie chimique est U(Q) = ∫ E(q)·dq, où E est la
 * f.é.m. d'<b>une</b> batterie.
 *
 * <p><b>Charge</b> (résistance R = U_nom² / P) : ΔQ = η·U·I·Δt / 14,5 V. Chaque coulomb rangé coûte au réseau
 * 14,5 / 0,85 = 17 J, et n'en vaut au plus que 12,8 : rien n'est créé.
 *
 * <p><b>Décharge</b> (source E_s = 0,96·U_nom) : la tension de sortie est <b>régulée</b>, pas celle des batteries.
 * Sans cela, les 12,8 V d'une batterie pleine prendraient toute la charge à un générateur de 12 V, et rechargeraient
 * sans fin un second accumulateur. L'énergie fournie E_s·I·Δt est prélevée sur U(Q) : ΔQ = E_s·I·Δt / E(Q).
 *
 * <p><b>Pourquoi le réseau n'oscille pas.</b> Les seuils sont rangés autour de la tension de sortie :
 * <pre>
 *   décharge si U &lt; 0,93 U_nom &lt; sortie 0,96 U_nom &lt; charge maintenue si U ≥ 0,965 U_nom
 * </pre>
 * Une tension fournie par des accumulateurs ne dépasse jamais 0,96 U_nom : aucun ne peut donc se recharger sur un
 * autre de même réglage (les rapports 2 et 4 des autres réglages tombent hors de la plage de charge).
 */
public final class LeadAccumulator {

    /** Ce que l'accumulateur présente au réseau. */
    public enum Mode {
        IDLE, CHARGING, DISCHARGING
    }

    /** Batteries dans le bloc. */
    public static final int BATTERIES = 4;
    /** Capacité d'une batterie, 7 Ah, en coulombs. */
    static final double BATTERY_CAPACITY_C = 7.0 * 3600.0;
    /** Capacité du bloc, en coulombs (somme des quatre batteries). */
    public static final double CAPACITY_C = BATTERIES * BATTERY_CAPACITY_C;
    /** Tension nominale d'une batterie, en volts. */
    private static final double BATTERY_NOMINAL_V = 12.0;

    // F.é.m. d'une batterie selon son état de charge : ordres de grandeur d'une batterie au plomb étanche, de
    // mémoire et non tirés de la fiche. Linéaire par morceaux, croissante.
    private static final double[] SOC_POINTS = {0.0, 0.2, 0.9, 1.0};
    private static final double[] EMF_POINTS_V = {11.6, 12.0, 12.6, 12.8};

    /** Tension de charge cyclique d'une batterie, en volts (fiche). */
    static final double CHARGE_V = 14.5;
    /** Courant de charge maximal d'une batterie, en ampères (fiche). */
    static final double CHARGE_A = 1.75;
    /** Rendement du chargeur élévateur, sans unité. */
    static final double CHARGER_EFFICIENCY = 0.85;
    /** Puissance maximale rangée dans les batteries, en watts. */
    private static final double STORED_MAX_W = BATTERIES * CHARGE_V * CHARGE_A;
    /** Puissance prise au réseau par le chargeur à pleine charge : environ 119 W. */
    public static final double CHARGE_INPUT_W = STORED_MAX_W / CHARGER_EFFICIENCY;
    /** Puissance maximale fournie au réseau, en watts. */
    public static final double MAX_OUTPUT_W = 500.0;

    // Seuils de tension, en parts de U_nom (sans unité). Voir la Javadoc de la classe.
    private static final double DISCHARGE_BELOW = 0.93;
    private static final double OUTPUT = 0.96;
    private static final double CHARGE_SUSTAIN = 0.965;
    private static final double CHARGE_START = 0.975;
    private static final double CHARGE_RAISE = 0.99;
    /** Au-delà, le chargeur se protège de la surtension. */
    private static final double CHARGE_MAX = 1.25;
    /** En dessous, la source a disparu : inutile d'essayer une puissance plus faible. */
    private static final double SOURCE_GONE = 0.1;

    /** Coupure de décharge profonde, en état de charge ; il reste cette réserve dans un accumulateur « vide ». */
    public static final double CUTOFF_SOC = 0.01;
    /** La décharge ne reprend qu'au-dessus : écart qui évite de s'allumer et s'éteindre en boucle. */
    private static final double RESTART_SOC = 0.02;
    /** Après une charge complète, elle ne reprend qu'en dessous de cet état de charge. */
    private static final double RECHARGE_SOC = 0.98;
    /** Marge de calcul de la f.é.m. en décharge, en état de charge : bien plus qu'un tick n'en consomme. */
    private static final double EMF_MARGIN_SOC = 0.01;
    /** En fin de charge, la puissance est réduite : à partir de 90 % puis de 95 %. */
    private static final double TAPER_SOC = 0.9;
    private static final double TAPER_END_SOC = 0.95;

    /** Plus petite part de la puissance de charge : environ 4 W, ce qu'une dynamo à manivelle peut donner. */
    private static final double MIN_SHARE = 1.0 / 32.0;
    /** Courant inverse à partir duquel une autre source impose sa tension, en ampères. */
    private static final double REVERSE_A = 0.01;

    /** Durée minimale dans un mode avant d'en changer (hors urgence), en ticks : 1 s. */
    public static final int HOLD_TICKS = 20;
    /** Attente après une source trop faible, en ticks : 5 s, doublée à chaque nouvel échec jusqu'à 60 s. */
    static final int RETRY_TICKS = 100;
    private static final int MAX_RETRY_TICKS = 1200;
    /** Temps avant de réessayer une puissance de charge plus forte, en ticks : 60 s. */
    static final int RAISE_TICKS = 1200;

    private final PowerLimiter limiter = new PowerLimiter(MAX_OUTPUT_W);
    private double chargeC;
    /** Batteries en série : 1, 2 ou 4. */
    private int series = 1;
    private Mode mode = Mode.IDLE;
    private double chargeShare = 1.0;
    private int ticksInMode;
    private int ticksSinceReduction;
    private int retryTicks;
    /** Attente qu'imposera le prochain échec ; revient au minimum dès qu'une charge tient. */
    private int nextRetryTicks = RETRY_TICKS;

    /** @return f.é.m. d'une batterie pour cet état de charge (0 à 1), en volts */
    static double batteryEmfV(double soc) {
        int i = 1;
        while (i < SOC_POINTS.length - 1 && soc > SOC_POINTS[i]) {
            i++;
        }
        double part = Math.clamp((soc - SOC_POINTS[i - 1]) / (SOC_POINTS[i] - SOC_POINTS[i - 1]), 0.0, 1.0);
        return EMF_POINTS_V[i - 1] + part * (EMF_POINTS_V[i] - EMF_POINTS_V[i - 1]);
    }

    /** @return énergie chimique pour cette charge, U(Q) = ∫ E·dq (trapèzes exacts, E étant affine), en joules */
    public static double energyJ(double chargeC) {
        double soc = Math.clamp(chargeC / CAPACITY_C, 0.0, 1.0);
        double energyJ = 0.0;
        for (int i = 1; i < SOC_POINTS.length && soc > SOC_POINTS[i - 1]; i++) {
            double top = Math.min(soc, SOC_POINTS[i]);
            energyJ += (top - SOC_POINTS[i - 1]) * CAPACITY_C
                    * (EMF_POINTS_V[i - 1] + batteryEmfV(top)) / 2.0;
        }
        return energyJ;
    }

    public double chargeC() {
        return chargeC;
    }

    /** @return état de charge, de 0 à 1 */
    public double soc() {
        return chargeC / CAPACITY_C;
    }

    public Mode mode() {
        return mode;
    }

    public int series() {
        return series;
    }

    /** @return tension nominale du couplage, en volts */
    public int nominalV() {
        return (int) BATTERY_NOMINAL_V * series;
    }

    /** @return part de la puissance de charge demandée, sans l'effet de la fin de charge */
    public double chargeShare() {
        return chargeShare;
    }

    /** @return f.é.m. de la source en décharge, en volts */
    public double outputEmfV() {
        return OUTPUT * nominalV();
    }

    /** @return résistance interne de la source en décharge (limitation à 500 W), en ohms */
    public double internalOhm() {
        return limiter.internalOhm(outputEmfV());
    }

    /** @return résistance présentée au réseau en charge, en ohms */
    public double chargeLoadOhm() {
        return (double) nominalV() * nominalV() / (CHARGE_INPUT_W * chargeShare * taper());
    }

    private double taper() {
        return soc() < TAPER_SOC ? 1.0 : soc() < TAPER_END_SOC ? 0.5 : 0.25;
    }

    /** Change de couplage ; la charge est conservée. L'accumulateur est d'abord débranché. */
    public void setSeries(int newSeries) {
        if (newSeries != 1 && newSeries != 2 && newSeries != 4) {
            throw new IllegalArgumentException("Couplage invalide (1, 2 ou 4 en série) : " + newSeries);
        }
        series = newSeries;
        switchTo(Mode.IDLE);
        retryTicks = 0;
        nextRetryTicks = RETRY_TICKS;
    }

    /** Relit un état sauvegardé ; les valeurs hors bornes sont ramenées dans les bornes. */
    public void restore(double savedChargeC, int savedSeries, Mode savedMode, double savedShare) {
        setSeries(savedSeries == 2 || savedSeries == 4 ? savedSeries : 1);
        chargeC = savedChargeC > 0.0 ? Math.min(savedChargeC, CAPACITY_C) : 0.0;
        mode = savedMode;
        chargeShare = savedShare >= MIN_SHARE && savedShare <= 1.0 ? savedShare : 1.0;
    }

    /**
     * Un tick : fait les comptes avec la dernière mesure, puis choisit le mode.
     *
     * @param voltageV  tension à la prise, calculée avec ce que l'accumulateur présente actuellement
     * @param currentA  courant absorbé en charge, débité en décharge (négatif s'il entre), en ampères
     * @param timeStepS durée du tick, en secondes
     * @return vrai si ce qu'il présente au réseau a changé : le réseau est à recalculer
     */
    public boolean step(double voltageV, double currentA, double timeStepS) {
        if (ticksInMode < Integer.MAX_VALUE) {
            ticksInMode++;
        }
        retryTicks = Math.max(0, retryTicks - 1);
        return switch (mode) {
            case CHARGING -> charge(voltageV, currentA, timeStepS);
            case DISCHARGING -> discharge(currentA, timeStepS);
            case IDLE -> idle(voltageV);
        };
    }

    private boolean charge(double voltageV, double currentA, double timeStepS) {
        double taperBefore = taper();
        double storedW = Math.min(STORED_MAX_W, Math.max(0.0, voltageV * currentA) * CHARGER_EFFICIENCY);
        chargeC = Math.min(CAPACITY_C, chargeC + storedW * timeStepS / CHARGE_V);
        ticksSinceReduction++;
        double part = voltageV / nominalV();
        if (chargeC >= CAPACITY_C || part > CHARGE_MAX) {
            return switchTo(Mode.IDLE);
        }
        if (part < CHARGE_SUSTAIN) {
            // La source s'effondre : demander moins, et renoncer seulement si même le minimum est trop.
            if (chargeShare > MIN_SHARE && part >= SOURCE_GONE) {
                chargeShare /= 2.0;
                ticksSinceReduction = 0;
                return true;
            }
            // Sans ce délai croissant, deux accumulateurs sur une dynamo recommenceraient toutes les 5 s.
            retryTicks = nextRetryTicks;
            nextRetryTicks = Math.min(MAX_RETRY_TICKS, 2 * nextRetryTicks);
            return switchTo(Mode.IDLE);
        }
        if (ticksSinceReduction >= HOLD_TICKS) {
            nextRetryTicks = RETRY_TICKS; // la charge tient
        }
        if (chargeShare < 1.0 && part >= CHARGE_RAISE && ticksSinceReduction >= RAISE_TICKS) {
            chargeShare *= 2.0;
            ticksSinceReduction = 0;
            return true;
        }
        return taper() != taperBefore;
    }

    private boolean discharge(double currentA, double timeStepS) {
        double givenJ = outputEmfV() * Math.max(0.0, currentA) * timeStepS;
        chargeC = Math.max(0.0, chargeC - givenJ / batteryEmfV(soc() - EMF_MARGIN_SOC));
        // Courant inverse : il n'est pas rangé (la diode de sortie d'un vrai convertisseur le bloque).
        if (soc() <= CUTOFF_SOC || currentA < -REVERSE_A) {
            return switchTo(Mode.IDLE);
        }
        return limiter.update(outputEmfV(), currentA);
    }

    private boolean idle(double voltageV) {
        if (ticksInMode < HOLD_TICKS) {
            return false;
        }
        double part = voltageV / nominalV();
        if (part < DISCHARGE_BELOW && soc() > RESTART_SOC) {
            return switchTo(Mode.DISCHARGING);
        }
        if (part >= CHARGE_START && part <= CHARGE_MAX && soc() < RECHARGE_SOC && retryTicks == 0) {
            chargeShare = 1.0;
            ticksSinceReduction = 0;
            return switchTo(Mode.CHARGING);
        }
        return false;
    }

    private boolean switchTo(Mode newMode) {
        boolean changed = mode != newMode;
        mode = newMode;
        ticksInMode = 0;
        return changed;
    }
}
