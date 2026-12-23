package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/**
 * Triode ECC83 (une des deux moitiés), modèle de Koren. Avec E_p = V(anode) − V(cathode) et
 * E_g = V(grille) − V(cathode) :
 *
 * <pre>
 *   s = √(300 + E_p²)        u = 600·(1/100 + E_g/s)        sp = ln(1 + eᵘ)        σ = 1/(1 + e⁻ᵘ)
 *   E1 = E_p·sp/600          I_s = 2·E1^1,4 / 1060          (0 si E_p ≤ 0)
 *   K  = 2,8·E1^0,4 / 1060   g_m = K·E_p·σ/s                g_p = K·(sp/600 − E_p²·E_g·σ/s³)
 * </pre>
 *
 * <p>Le courant de grille est {@code I_g = (0,1/2000)·ln(1 + e^(E_g/0,1))}. L'émission de la cathode
 * limite le courant d'anode selon l'échauffement du filament (voir {@code Filament}). Les capacités
 * entre électrodes ne sont pas comprises : ce sont des {@link Capacitor} à part.
 *
 * <p>Le filament chauffe et refroidit avec une constante de temps de 10 s (voir {@code Filament}) :
 * une triode froide ne conduit pas, ni par l'anode ni par la grille.
 *
 * @param anode   anode
 * @param grid    grille de commande
 * @param cathode cathode
 * @param heat    échauffement x du filament : 0 froid, 1 chaud
 * @param heaterV tension du filament, en volts
 * @param plateV  point de fonctionnement E_p de la linéarisation, en volts
 * @param gridV   point de fonctionnement E_g de la linéarisation, en volts
 */
public record Triode(Node anode, Node grid, Node cathode, double heat, double heaterV, double plateV,
                     double gridV) implements NonlinearComponent, EvolvingComponent {

    /** Tension nominale du filament, en volts. */
    public static final double HEATER_NOMINAL_V = Filament.NOMINAL_V;

    /** Émission de la cathode à chaud, en ampères (choix de jeu, loin au-dessus des 8 mA admis). */
    private static final double EMISSION_A = 0.1;

    // Constantes de Koren pour la 12AX7 / ECC83.
    private static final double MU = 100.0;
    private static final double KP = 600.0;
    private static final double KVB_V2 = 300.0;
    private static final double KG1 = 1060.0;
    private static final double EXPONENT = 1.4;
    /** Au-delà, ln(1 + eᵘ) = u à la précision d'un double. */
    private static final double LINEAR_U = 40.0;
    /** Résistance et arrondi du coude de la diode grille-cathode. */
    private static final double GRID_OHM = 2000.0;
    private static final double GRID_KNEE_V = 0.1;

    public Triode {
        Objects.requireNonNull(anode, "anode");
        Objects.requireNonNull(grid, "grid");
        Objects.requireNonNull(cathode, "cathode");
        Filament.checkHeat(heat, heaterV);
        if (!Double.isFinite(plateV) || !Double.isFinite(gridV)) {
            throw new IllegalArgumentException("Point de fonctionnement invalide : " + plateV + ", " + gridV);
        }
    }

    /** Triode à cet échauffement, filament sous sa tension nominale, calcul partant de 0 V. */
    public Triode(Node anode, Node grid, Node cathode, double heat) {
        this(anode, grid, cathode, heat, HEATER_NOMINAL_V, 0.0, 0.0);
    }

    /** Courant de repos typique d'une triode, en ampères : ce qui sert à juger si elle est chaude. */
    private static final double TYPICAL_A = 1.0e-3;

    /**
     * Chauffe d'un tube telle que le joueur la voit : la part d'un courant de 1 mA que la cathode laisse
     * passer à cet échauffement (12 % après 2 s, 54 % après 3 s, 96 % après 5 s).
     *
     * @param heat échauffement x du filament
     * @return de 0 à 1
     */
    public static double warmth(double heat) {
        double emissionA = Filament.emissionA(heat, EMISSION_A);
        return emissionA / Math.hypot(emissionA, TYPICAL_A);
    }

    private static double softplus(double x) {
        return x > LINEAR_U ? x : Math.log1p(Math.exp(x));
    }

    /** Modèle de Koren sans limite d'émission. */
    static Filament.Anode koren(double epV, double egV) {
        if (!(epV > 0.0)) {
            return new Filament.Anode(0.0, 0.0, 0.0);
        }
        double s = Math.sqrt(KVB_V2 + epV * epV);
        double u = KP * (1.0 / MU + egV / s);
        double sp = softplus(u);
        double sigma = 1.0 / (1.0 + Math.exp(-u));
        double e1 = epV * sp / KP;
        double currentA = 2.0 * Math.pow(e1, EXPONENT) / KG1;
        double k = 2.0 * EXPONENT * Math.pow(e1, EXPONENT - 1.0) / KG1;
        double gm = k * epV * sigma / s;
        double gp = k * (sp / KP - epV * epV * egV * sigma / (s * s * s));
        return new Filament.Anode(currentA, gm, gp);
    }

    /** @return le courant d'anode à cet échauffement, et ses pentes */
    Filament.Anode anodeAt(double epV, double egV) {
        Filament.Anode free = koren(epV, egV);
        return Filament.limit(free.currentA(), free.gmS(), free.gpS(), heat, EMISSION_A);
    }

    /** @return I_g, en ampères */
    static double gridCurrentA(double egV) {
        return GRID_KNEE_V / GRID_OHM * softplus(egV / GRID_KNEE_V);
    }

    /** @return dI_g/dE_g, en siemens */
    static double gridConductanceS(double egV) {
        return 1.0 / (GRID_OHM * (1.0 + Math.exp(-egV / GRID_KNEE_V)));
    }

    @Override
    public void stamp(MnaSystem system) {
        Filament.Anode tangent = anodeAt(plateV, gridV);
        system.stampConductance(anode, cathode, tangent.gpS() + Junction.GMIN_S);
        system.stampTransconductance(anode, cathode, grid, cathode, tangent.gmS());
        system.stampCurrentSource(anode, cathode,
                tangent.currentA() - tangent.gpS() * plateV - tangent.gmS() * gridV);

        Filament.Anode gridTangent = gridAt(gridV);
        system.stampConductance(grid, cathode, gridTangent.gmS() + Junction.GMIN_S);
        system.stampCurrentSource(grid, cathode, gridTangent.currentA() - gridTangent.gmS() * gridV);
    }

    /** @return le courant de grille à cet échauffement, et sa pente ({@code gmS}) */
    private Filament.Anode gridAt(double egV) {
        return Filament.limit(gridCurrentA(egV), gridConductanceS(egV), 0.0, heat, EMISSION_A);
    }

    private double plateVoltageV(Solution solution) {
        return solution.voltage(anode) - solution.voltage(cathode);
    }

    private double gridVoltageV(Solution solution) {
        return solution.voltage(grid) - solution.voltage(cathode);
    }

    @Override
    public Triode linearize(Solution solution) {
        return new Triode(anode, grid, cathode, heat, heaterV,
                Filament.limitStepV(plateV, plateVoltageV(solution)),
                Filament.limitStepV(gridV, gridVoltageV(solution)));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.max(Math.abs(plateVoltageV(solution) - plateV),
                Math.abs(gridVoltageV(solution) - gridV));
    }

    /** La tension de commande est la polarisation négative de la grille. */
    @Override
    public Stress stress(Solution solution) {
        double epV = plateVoltageV(solution);
        double egV = gridVoltageV(solution);
        double currentA = anodeAt(epV, egV).currentA();
        return new Stress(epV * currentA + egV * gridAt(egV).currentA(), currentA, Math.abs(epV),
                Math.max(0.0, -egV));
    }

    // ---- Évolution : la température de la cathode -------------------------------

    @Override
    public Triode begin() {
        return this;
    }

    /** La température suit son exponentielle avant chaque étape : aucun saut entre deux pas. */
    @Override
    public Triode drift(double durationS) {
        double next = Filament.drift(heat, heaterV, durationS);
        return next == heat ? this : new Triode(anode, grid, cathode, next, heaterV, plateV, gridV);
    }

    @Override
    public double nextEventS() {
        return Double.POSITIVE_INFINITY;
    }

    @Override
    public double redoS(EvolvingComponent start, double stepS) {
        return stepS;
    }

    @Override
    public Triode finish(EvolvingComponent start, double stepS) {
        return this;
    }

    @Override
    public double change(EvolvingComponent start) {
        return Filament.change(heat, heaterV, ((Triode) start).heat);
    }

    @Override
    public Triode powered(double newHeaterV) {
        return new Triode(anode, grid, cathode, heat, newHeaterV, plateV, gridV);
    }

    /** @return {x} */
    @Override
    public List<Double> memory() {
        return List.of(heat);
    }

    @Override
    public Triode withMemory(List<Double> values) {
        if (values.size() != 1) {
            throw new IllegalArgumentException("État de triode invalide : " + values);
        }
        return new Triode(anode, grid, cathode, values.getFirst(), heaterV, plateV, gridV);
    }
}
