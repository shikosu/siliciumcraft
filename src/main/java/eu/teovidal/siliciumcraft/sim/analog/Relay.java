package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/**
 * Relais à un contact inverseur (RT), défini par la tension nominale U_n de sa bobine.
 *
 * <p><b>Bobine</b> : la résistance r du fil en série avec l'inductance L, elle-même en parallèle avec
 * une résistance Rp (pertes dans le fer) :
 * <pre>
 *   r = U_n² / 0,15 W      L = 1,7 ms · r      Rp = 10 · r
 *   v = r·i + e            i = iL + e/Rp       L·diL/dt = e
 * </pre>
 * En Euler implicite de pas h, avec R' = Rp ∥ L/h : {@code e = R'·(i − iL0)}, donc la bobine est une
 * conductance {@code 1/(r + R')} en parallèle avec une source de courant {@code R'·iL0/(r + R')}.
 *
 * <p><b>Armature</b> : sa position p va de 0 (repos) à 1 (collée) à vitesse constante, en 0,9 ms.
 * Elle est attirée quand |iL| atteint 0,62·U_n/r, relâchée quand |iL| retombe à 0,30·U_n/r. Sous une
 * source parfaite de tension U_n, le contact NO se ferme ainsi après 2,5 ms et le contact NC se
 * referme 0,9 ms après la coupure (Omron G5V-1 : 2,5 ms et 0,9 ms typiques).
 *
 * <p><b>Contacts</b> : de simples résistances, figées pendant un pas. Le contact du record est celui de
 * la solution en cours ; celui qu'impose la nouvelle position prend effet au pas suivant. Sinon
 * {@link #stress} lirait une résistance avec la solution d'une autre, et un contact qui vient de se
 * fermer paraîtrait traversé par un courant énorme.
 *
 * @param coilA    début de la bobine
 * @param coilB    fin de la bobine
 * @param common   contact commun (COM)
 * @param nc       contact fermé au repos (NC)
 * @param no       contact ouvert au repos (NO)
 * @param coilV    tension nominale U_n de la bobine, en volts
 * @param currentA courant iL dans l'inductance, en ampères
 * @param position position de l'armature, de 0 à 1
 * @param pulled   vrai quand la bobine attire l'armature (elle va vers 1)
 * @param contact  contact fermé dans la solution en cours
 */
public record Relay(Node coilA, Node coilB, Node common, Node nc, Node no, double coilV, double currentA,
                    double position, boolean pulled, Contact contact)
        implements ReactiveComponent, EvolvingComponent {

    /** Contact relié au commun. {@code NONE} pendant le vol de l'armature et les rebonds. */
    public enum Contact {
        NC, NONE, NO
    }

    /** Bornes de la tension nominale d'une bobine, en volts, et valeur par défaut. */
    public static final double MIN_COIL_V = 3.0;
    public static final double MAX_COIL_V = 48.0;
    public static final double DEFAULT_COIL_V = 12.0;
    /** Résistance d'un contact fermé puis ouvert, en ohms. */
    public static final double CLOSED_OHM = 0.1;
    public static final double OPEN_OHM = 1.0e9;
    /** Puissance de la bobine sous U_n, en watts (Omron G5V-1). */
    private static final double COIL_POWER_W = 0.15;
    /** Constante de temps L/r de la bobine, en secondes. */
    private static final double COIL_TIME_S = 1.7e-3;
    /** Résistance des pertes dans le fer, en multiple de r (sans unité). */
    private static final double LOSS_RATIO = 10.0;
    /** Courant de collage puis de décollage, en fraction de U_n/r (choix de jeu, sans unité). */
    private static final double PULL_IN = 0.62;
    private static final double DROP_OUT = 0.30;
    /** Durée du vol complet de l'armature, en secondes. */
    private static final double FLIGHT_S = 0.9e-3;
    /** Une position plus proche que ceci d'un changement de contact y est : évite des pas sans fin. */
    private static final double SNAP = 1.0e-6;

    /*
     * Positions de l'armature (de 0 à 1) où un contact se ferme. À l'arrivée, chaque contact rebondit
     * une fois : il se ferme, se rouvre, puis se ferme pour de bon.
     */
    /** En quittant le repos, NC s'ouvre ici. */
    private static final double NC_OPENS = 0.25;
    /** En collant, NO se ferme ici, se rouvre à {@link #NO_BOUNCE_END}, puis se referme. */
    private static final double NO_CLOSES = 0.75;
    private static final double NO_BOUNCE_END = 0.78;
    private static final double NO_SETTLES = 0.94;
    /** En relâchant, NC se ferme de {@link #NC_OPENS} à ici, puis à partir de {@link #NC_SETTLES}. */
    private static final double NC_BOUNCE_END = 0.22;
    private static final double NC_SETTLES = 0.06;
    /** Les changements de contact dans l'ordre où l'armature les rencontre, puis sa butée. */
    private static final double[] PULLING = {NC_OPENS, NO_CLOSES, NO_BOUNCE_END, NO_SETTLES, 1.0};
    private static final double[] RELEASING = {NO_CLOSES, NC_OPENS, NC_BOUNCE_END, NC_SETTLES, 0.0};

    public Relay {
        Objects.requireNonNull(coilA, "coilA");
        Objects.requireNonNull(coilB, "coilB");
        Objects.requireNonNull(common, "common");
        Objects.requireNonNull(nc, "nc");
        Objects.requireNonNull(no, "no");
        Objects.requireNonNull(contact, "contact");
        if (!(coilV >= MIN_COIL_V && coilV <= MAX_COIL_V)) {
            throw new IllegalArgumentException("Tension de bobine hors limites : " + coilV + " V");
        }
        if (!Double.isFinite(currentA)) {
            throw new IllegalArgumentException("Courant de bobine invalide : " + currentA + " A");
        }
        if (!(position >= 0.0 && position <= 1.0)) {
            throw new IllegalArgumentException("Position d'armature hors de [0, 1] : " + position);
        }
    }

    /** Relais au repos, sans courant dans la bobine. */
    public Relay(Node coilA, Node coilB, Node common, Node nc, Node no, double coilV) {
        this(coilA, coilB, common, nc, no, coilV, 0.0, 0.0, false, Contact.NC);
    }

    /** @return r, résistance du fil en ohms */
    public double coilOhm() {
        return coilV * coilV / COIL_POWER_W;
    }

    /** @return L, inductance en henrys (valeur armature ouverte, gardée constante) */
    public double coilH() {
        return COIL_TIME_S * coilOhm();
    }

    /** @return Rp, résistance des pertes en parallèle sur L, en ohms */
    public double lossOhm() {
        return LOSS_RATIO * coilOhm();
    }

    /**
     * @param position position de l'armature, de 0 à 1
     * @param pulled   vrai si elle va vers 1
     * @return le contact fermé à cet endroit
     */
    public static Contact contactAt(double position, boolean pulled) {
        if (pulled) {
            if (position < NC_OPENS) {
                return Contact.NC;
            }
            return position >= NO_CLOSES && position < NO_BOUNCE_END || position >= NO_SETTLES
                    ? Contact.NO : Contact.NONE;
        }
        if (position > NO_CLOSES) {
            return Contact.NO;
        }
        return position > NC_BOUNCE_END && position <= NC_OPENS || position <= NC_SETTLES
                ? Contact.NC : Contact.NONE;
    }

    @Override
    public void stamp(MnaSystem system) {
        double timeStepS = system.timeStepS();
        if (!(timeStepS > 0.0)) {
            throw new IllegalStateException(
                    "Relais en régime continu pur (pas de temps nul) : utiliser AdaptiveSolver");
        }
        double transientOhm = transientOhm(timeStepS);
        double conductanceS = 1.0 / (coilOhm() + transientOhm);
        system.stampConductance(coilA, coilB, conductanceS);
        system.stampCurrentSource(coilA, coilB, conductanceS * transientOhm * currentA);
        system.stampConductance(common, nc, contactS(Contact.NC));
        system.stampConductance(common, no, contactS(Contact.NO));
    }

    /** R' = Rp ∥ L/h */
    private double transientOhm(double timeStepS) {
        return 1.0 / (1.0 / lossOhm() + timeStepS / coilH());
    }

    private double contactS(Contact side) {
        return 1.0 / (contact == side ? CLOSED_OHM : OPEN_OHM);
    }

    private double voltage(Solution solution, Node plus, Node minus) {
        return solution.voltage(plus) - solution.voltage(minus);
    }

    @Override
    public Relay advance(Solution solution, double timeStepS) {
        double voltageV = voltage(solution, coilA, coilB);
        double transientOhm = transientOhm(timeStepS);
        double terminalA = (voltageV + transientOhm * currentA) / (coilOhm() + transientOhm);
        return withState(currentA + timeStepS / coilH() * (voltageV - coilOhm() * terminalA));
    }

    @Override
    public double state() {
        return currentA;
    }

    @Override
    public Relay withState(double newCurrentA) {
        return new Relay(coilA, coilB, common, nc, no, coilV, newCurrentA, position, pulled, contact);
    }

    /** La bobine d'abord, puis les contacts NC et NO tels qu'ils sont. */
    @Override
    public List<Resistor> steady() {
        return List.of(new Resistor(coilA, coilB, coilOhm()),
                new Resistor(common, nc, 1.0 / contactS(Contact.NC)),
                new Resistor(common, no, 1.0 / contactS(Contact.NO)));
    }

    /** L'inductance est un fil : iL = v/r. L'armature ne bouge pas (voir {@link #armatureAtRest}). */
    @Override
    public Relay settled(Solution solution) {
        return withState(voltage(solution, coilA, coilB) / coilOhm());
    }

    /**
     * @return ce relais une fois l'armature arrivée là où le courant iL l'envoie, rebonds finis ; {@code this} si elle
     *         y est déjà
     */
    Relay armatureAtRest() {
        boolean attracted = attracts(pulled, currentA);
        double end = attracted ? 1.0 : 0.0;
        return attracted == pulled && position == end && contact == contactAt(end, attracted) ? this
                : new Relay(coilA, coilB, common, nc, no, coilV, currentA, end, attracted, contactAt(end, attracted));
    }

    /**
     * Armature immobile : à l'échelle d'un petit signal elle n'a aucune raison de partir. La bobine vaut donc
     * r + (Rp ∥ jωL), et les contacts gardent leur résistance.
     */
    @Override
    public void stampAc(AcSystem system) {
        Complex core = new Complex(1.0 / lossOhm(), -1.0 / (system.radPerS() * coilH())).inverse();
        system.stampAdmittance(coilA, coilB, core.plus(new Complex(coilOhm(), 0.0)).inverse());
        system.stampAdmittance(common, nc, new Complex(contactS(Contact.NC), 0.0));
        system.stampAdmittance(common, no, new Complex(contactS(Contact.NO), 0.0));
    }

    /** La bobine chauffe ; le courant est celui des contacts, la tension la plus grande des deux côtés. */
    @Override
    public Stress stress(Solution solution) {
        double coilVoltageV = voltage(solution, coilA, coilB);
        // Courant de la bobine, connaissant iL : i = iL + (v − r·i)/Rp.
        double terminalA = (currentA * lossOhm() + coilVoltageV) / (lossOhm() + coilOhm());
        double coreV = coilVoltageV - coilOhm() * terminalA;
        double powerW = coilOhm() * terminalA * terminalA + coreV * coreV / lossOhm();
        double ncV = Math.abs(voltage(solution, common, nc));
        double noV = Math.abs(voltage(solution, common, no));
        double contactA = Math.max(ncV * contactS(Contact.NC), noV * contactS(Contact.NO));
        return new Stress(powerW, contactA, Math.max(Math.abs(coilVoltageV), Math.max(ncV, noV)), 0.0);
    }

    // ---- Armature ----------------------------------------------------------------

    /** @return le prochain arrêt après {@code from} dans ce sens : changement de contact ou butée */
    private static double nextStop(double from, boolean towardsOne) {
        for (double stop : towardsOne ? PULLING : RELEASING) {
            if (towardsOne ? stop > from : stop < from) {
                return stop;
            }
        }
        return from; // en butée
    }

    /** @return la position après {@code durationS}, sans jamais dépasser le prochain arrêt */
    private static double travel(double from, boolean towardsOne, double durationS) {
        double stop = nextStop(from, towardsOne);
        double to = from + (towardsOne ? durationS : -durationS) / FLIGHT_S;
        boolean reached = towardsOne ? to >= stop - SNAP : to <= stop + SNAP;
        return reached ? stop : to;
    }

    /** @return le temps de vol jusqu'au prochain changement de contact, en secondes ; +inf s'il n'y en a plus */
    private static double timeToChange(double from, boolean towardsOne) {
        double stop = nextStop(from, towardsOne);
        boolean onlyTheEndStop = stop == (towardsOne ? 1.0 : 0.0);
        return onlyTheEndStop ? Double.POSITIVE_INFINITY : Math.abs(stop - from) * FLIGHT_S;
    }

    /** @return vrai si la bobine attire l'armature avec ce courant, sachant ce qu'elle faisait avant */
    private boolean attracts(boolean before, double coilA) {
        double nominalA = coilV / coilOhm();
        return before ? Math.abs(coilA) > DROP_OUT * nominalA : Math.abs(coilA) >= PULL_IN * nominalA;
    }

    /** Instant du franchissement du seuil, en interpolant |iL| sur le pas. */
    private double crossingS(Relay start, double stepS) {
        double thresholdA = (start.pulled ? DROP_OUT : PULL_IN) * coilV / coilOhm();
        double fromA = Math.abs(start.currentA);
        double spanA = Math.abs(currentA) - fromA;
        return spanA == 0.0 ? 0.0 : stepS * Math.clamp((thresholdA - fromA) / spanA, 0.0, 1.0);
    }

    @Override
    public Relay begin() {
        Contact now = contactAt(position, pulled);
        return now == contact ? this
                : new Relay(coilA, coilB, common, nc, no, coilV, currentA, position, pulled, now);
    }

    @Override
    public Relay drift(double durationS) {
        double to = travel(position, pulled, durationS);
        return to == position ? this
                : new Relay(coilA, coilB, common, nc, no, coilV, currentA, to, pulled, contact);
    }

    @Override
    public double nextEventS() {
        return timeToChange(position, pulled);
    }

    @Override
    public double redoS(EvolvingComponent start, double stepS) {
        Relay before = (Relay) start;
        boolean after = attracts(before.pulled, currentA);
        if (after == before.pulled) {
            return stepS;
        }
        double crossingS = crossingS(before, stepS);
        double there = travel(before.position, before.pulled, crossingS);
        return Math.min(stepS, crossingS + timeToChange(there, after));
    }

    /** La position repart du début du pas : le sens a pu changer en cours de route. */
    @Override
    public Relay finish(EvolvingComponent start, double stepS) {
        Relay before = (Relay) start;
        boolean after = attracts(before.pulled, currentA);
        double to;
        if (after == before.pulled) {
            to = travel(before.position, before.pulled, stepS);
        } else {
            double crossingS = crossingS(before, stepS);
            to = travel(travel(before.position, before.pulled, crossingS), after, stepS - crossingS);
        }
        return new Relay(coilA, coilB, common, nc, no, coilV, currentA, to, after, contact);
    }

    /** +inf tant que l'armature vole ou qu'un contact n'a pas encore pris effet. */
    @Override
    public double change(EvolvingComponent start) {
        boolean still = pulled == ((Relay) start).pulled && position == (pulled ? 1.0 : 0.0)
                && contact == contactAt(position, pulled);
        return still ? 0.0 : Double.POSITIVE_INFINITY;
    }

    @Override
    public Relay powered(double heaterV) {
        return this;
    }

    /** @return {position, 1 si attirée sinon 0} ; le courant est déjà dans {@link #state} */
    @Override
    public List<Double> memory() {
        return List.of(position, pulled ? 1.0 : 0.0);
    }

    @Override
    public Relay withMemory(List<Double> values) {
        if (values.size() != 2 || values.get(1) != 0.0 && values.get(1) != 1.0) {
            throw new IllegalArgumentException("État de relais invalide : " + values);
        }
        boolean attracted = values.get(1) == 1.0;
        return new Relay(coilA, coilB, common, nc, no, coilV, currentA, values.get(0), attracted,
                contactAt(values.get(0), attracted));
    }
}
