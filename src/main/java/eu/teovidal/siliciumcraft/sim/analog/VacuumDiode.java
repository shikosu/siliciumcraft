package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/**
 * Diode à vide (une plaque de 6X4). Le courant suit la loi de Child-Langmuir, puis l'émission de la
 * cathode le limite (voir {@code Filament}) :
 *
 * <pre>
 *   I_s = 6,8·10⁻⁴ · V^1,5      (0 si V ≤ 0)          g = 1,5 · 6,8·10⁻⁴ · √V
 * </pre>
 *
 * <p>Le filament chauffe et refroidit avec une constante de temps de 10 s (voir {@code Filament}) :
 * une diode froide ne conduit pas.
 *
 * @param anode   anode (plaque)
 * @param cathode cathode
 * @param heat    échauffement x du filament : 0 froid, 1 chaud
 * @param heaterV tension du filament, en volts
 * @param plateV  point de fonctionnement de la linéarisation, en volts
 */
public record VacuumDiode(Node anode, Node cathode, double heat, double heaterV, double plateV)
        implements NonlinearComponent, EvolvingComponent {

    /** Pérvéance d'une plaque de 6X4, en A/V^1,5 (22 V à 70 mA, fiche GE ET-T865A). */
    private static final double PERVEANCE = 6.8e-4;
    /**
     * Émission de la cathode à chaud, en ampères. Loin au-dessus des 245 mA de crête de la fiche : à
     * chaud, la courbe reste celle de Child-Langmuir (environ 210 mA à 46 V).
     */
    private static final double EMISSION_A = 1.0;

    public VacuumDiode {
        Objects.requireNonNull(anode, "anode");
        Objects.requireNonNull(cathode, "cathode");
        Filament.checkHeat(heat, heaterV);
        if (!Double.isFinite(plateV)) {
            throw new IllegalArgumentException("Point de fonctionnement invalide : " + plateV + " V");
        }
    }

    /** Diode à cet échauffement, filament sous sa tension nominale, calcul partant de 0 V. */
    public VacuumDiode(Node anode, Node cathode, double heat) {
        this(anode, cathode, heat, Triode.HEATER_NOMINAL_V, 0.0);
    }

    /** @return le courant à cette tension et sa pente ({@code gmS} vaut 0 : pas de grille) */
    Filament.Anode anodeAt(double voltageV) {
        double v = Math.max(0.0, voltageV);
        return Filament.limit(PERVEANCE * v * Math.sqrt(v), 0.0, 1.5 * PERVEANCE * Math.sqrt(v), heat,
                EMISSION_A);
    }

    @Override
    public void stamp(MnaSystem system) {
        Filament.Anode tangent = anodeAt(plateV);
        system.stampConductance(anode, cathode, tangent.gpS() + Junction.GMIN_S);
        system.stampCurrentSource(anode, cathode, tangent.currentA() - tangent.gpS() * plateV);
    }

    private double voltageV(Solution solution) {
        return solution.voltage(anode) - solution.voltage(cathode);
    }

    @Override
    public VacuumDiode linearize(Solution solution) {
        return new VacuumDiode(anode, cathode, heat, heaterV,
                Filament.limitStepV(plateV, voltageV(solution)));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        return Math.abs(voltageV(solution) - plateV);
    }

    /** En direct, la plaque chauffe ; la tension surveillée est l'inverse. */
    @Override
    public Stress stress(Solution solution) {
        double v = voltageV(solution);
        double currentA = anodeAt(v).currentA();
        return new Stress(v * currentA, currentA, Math.max(0.0, -v), 0.0);
    }

    // ---- Évolution : la température de la cathode -------------------------------

    @Override
    public VacuumDiode begin() {
        return this;
    }

    /** La température suit son exponentielle avant chaque étape : aucun saut entre deux pas. */
    @Override
    public VacuumDiode drift(double durationS) {
        double next = Filament.drift(heat, heaterV, durationS);
        return next == heat ? this : new VacuumDiode(anode, cathode, next, heaterV, plateV);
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
    public VacuumDiode finish(EvolvingComponent start, double stepS) {
        return this;
    }

    @Override
    public double change(EvolvingComponent start) {
        return Filament.change(heat, heaterV, ((VacuumDiode) start).heat);
    }

    @Override
    public VacuumDiode powered(double newHeaterV) {
        return new VacuumDiode(anode, cathode, heat, newHeaterV, plateV);
    }

    /** @return {x} */
    @Override
    public List<Double> memory() {
        return List.of(heat);
    }

    @Override
    public VacuumDiode withMemory(List<Double> values) {
        if (values.size() != 1) {
            throw new IllegalArgumentException("État de diode à vide invalide : " + values);
        }
        return new VacuumDiode(anode, cathode, values.getFirst(), heaterV, plateV);
    }
}
