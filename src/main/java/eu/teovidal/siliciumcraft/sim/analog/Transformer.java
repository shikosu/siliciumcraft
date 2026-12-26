package eu.teovidal.siliciumcraft.sim.analog;

import java.util.List;
import java.util.Objects;

/**
 * Petit transformateur (5 VA, étudié à 50 Hz), fuites négligées : un seul état, le courant de
 * magnétisation iₘ vu du primaire.
 *
 * <pre>
 *   p1 ──[r1]──●────────┐          ┌──[r2]── s1          n  = U2 / U1
 *              │        │  1 : n   │                     r1 = U1² / 100 VA      r2 = n²·r1
 *            Lm ∥ Rfe   ╪ (idéal)  ╪                     Lm = U1² / (100 π)
 *   p2 ────────●────────┘          └─────── s2          Rfe = U1² / 0,3 W
 * </pre>
 *
 * <p>Avec i1 et i2 les courants entrant par p1 et s1, e la tension de Lm : {@code v1 = r1·i1 + e},
 * {@code v2 = r2·i2 + n·e} et {@code i1 + n·i2 = iₘ + e/Rfe}. En Euler implicite de pas h,
 * {@code iₘ(fin) = iₘ + h·e/Lm}. En posant gc = h/Lm + 1/Rfe et D = 1/r1 + n²/r2 + gc, on élimine e et
 * il reste un biporte, sans aucune inconnue ajoutée :
 * <pre>
 *   i1 = g11·v1 + g12·v2 + J1      g11 = (n²/r2 + gc)/(r1·D)    g12 = −n/(r1·r2·D)    J1 = iₘ/(r1·D)
 *   i2 = g12·v1 + g22·v2 + J2      g22 = (1/r1 + gc)/(r2·D)                           J2 = n·iₘ/(r2·D)
 * </pre>
 * Pas de saturation : en continu, r1 limite le courant et l'échauffement détruit le composant. Un
 * secondaire sans chemin vers la masse est un nœud flottant.
 *
 * @param p1           borne du primaire
 * @param p2           autre borne du primaire
 * @param s1           borne du secondaire, en phase avec p1
 * @param s2           autre borne du secondaire
 * @param primaryV     tension nominale U1 du primaire, en volts efficaces
 * @param secondaryV   tension nominale U2 du secondaire, en volts efficaces
 * @param magnetizingA courant de magnétisation iₘ, en ampères
 */
public record Transformer(Node p1, Node p2, Node s1, Node s2, double primaryV, double secondaryV,
                          double magnetizingA) implements ReactiveComponent {

    /** Puissance qui fixe la résistance du primaire : r1 = U1² / cette valeur, en volts-ampères. */
    private static final double COPPER_VA = 100.0;
    /** Puissance réactive à vide qui fixe Lm à 50 Hz, en volts-ampères : Lm = U1² / (2π·50·1). */
    private static final double MAGNETIZING_VA = 1.0;
    private static final double ANGULAR_FREQUENCY = 2.0 * Math.PI * 50.0;
    /** Pertes dans le fer sous U1, en watts. */
    private static final double IRON_LOSS_W = 0.3;

    public Transformer {
        Objects.requireNonNull(p1, "p1");
        Objects.requireNonNull(p2, "p2");
        Objects.requireNonNull(s1, "s1");
        Objects.requireNonNull(s2, "s2");
        if (!(primaryV > 0.0 && secondaryV > 0.0) || Double.isInfinite(primaryV)
                || Double.isInfinite(secondaryV)) {
            throw new IllegalArgumentException(
                    "Tensions de transformateur invalides : " + primaryV + " V / " + secondaryV + " V");
        }
        if (!Double.isFinite(magnetizingA)) {
            throw new IllegalArgumentException("Courant de magnétisation invalide : " + magnetizingA + " A");
        }
    }

    /** Transformateur sans courant de magnétisation. */
    public Transformer(Node p1, Node p2, Node s1, Node s2, double primaryV, double secondaryV) {
        this(p1, p2, s1, s2, primaryV, secondaryV, 0.0);
    }

    /** @return n = U2 / U1, sans unité */
    public double ratio() {
        return secondaryV / primaryV;
    }

    /** @return r1, résistance du primaire en ohms */
    public double primaryOhm() {
        return primaryV * primaryV / COPPER_VA;
    }

    /** @return r2 = n²·r1, résistance du secondaire en ohms */
    public double secondaryOhm() {
        return ratio() * ratio() * primaryOhm();
    }

    /** @return Lm, inductance de magnétisation en henrys */
    public double magnetizingH() {
        return primaryV * primaryV / (ANGULAR_FREQUENCY * MAGNETIZING_VA);
    }

    /** @return Rfe, résistance des pertes dans le fer en ohms */
    public double ironOhm() {
        return primaryV * primaryV / IRON_LOSS_W;
    }

    @Override
    public void stamp(MnaSystem system) {
        double timeStepS = system.timeStepS();
        if (!(timeStepS > 0.0)) {
            throw new IllegalStateException(
                    "Transformateur en régime continu pur (pas de temps nul) : utiliser TransientSolver");
        }
        double n = ratio();
        double r1 = primaryOhm();
        double r2 = secondaryOhm();
        double coreS = timeStepS / magnetizingH() + 1.0 / ironOhm();
        double totalS = 1.0 / r1 + n * n / r2 + coreS;
        double transferS = -n / (r1 * r2 * totalS);
        system.stampConductance(p1, p2, (n * n / r2 + coreS) / (r1 * totalS));
        system.stampConductance(s1, s2, (1.0 / r1 + coreS) / (r2 * totalS));
        system.stampTransconductance(p1, p2, s1, s2, transferS);
        system.stampTransconductance(s1, s2, p1, p2, transferS);
        system.stampCurrentSource(p1, p2, magnetizingA / (r1 * totalS));
        system.stampCurrentSource(s1, s2, n * magnetizingA / (r2 * totalS));
    }

    /** e = (v1/r1 + n·v2/r2 − iₘ) / (1/r1 + n²/r2 + g), avec g la conductance restante du noyau. */
    private double coreVoltageV(Solution solution, double coreS) {
        double n = ratio();
        double r1 = primaryOhm();
        double r2 = secondaryOhm();
        return (primaryVoltageV(solution) / r1 + n * secondaryVoltageV(solution) / r2 - magnetizingA)
                / (1.0 / r1 + n * n / r2 + coreS);
    }

    private double primaryVoltageV(Solution solution) {
        return solution.voltage(p1) - solution.voltage(p2);
    }

    private double secondaryVoltageV(Solution solution) {
        return solution.voltage(s1) - solution.voltage(s2);
    }

    @Override
    public Transformer advance(Solution solution, double timeStepS) {
        double coreV = coreVoltageV(solution, timeStepS / magnetizingH() + 1.0 / ironOhm());
        return withState(magnetizingA + timeStepS / magnetizingH() * coreV);
    }

    @Override
    public double state() {
        return magnetizingA;
    }

    @Override
    public Transformer withState(double newMagnetizingA) {
        return new Transformer(p1, p2, s1, s2, primaryV, secondaryV, newMagnetizingA);
    }

    /** En continu, e est nul : il ne reste que les deux fils, sans aucun couplage. */
    @Override
    public List<Resistor> steady() {
        return List.of(new Resistor(p1, p2, primaryOhm()), new Resistor(s1, s2, secondaryOhm()));
    }

    /** e = 0 donne iₘ = i1 + n·i2 */
    @Override
    public Transformer settled(Solution solution) {
        return withState(primaryVoltageV(solution) / primaryOhm()
                + ratio() * secondaryVoltageV(solution) / secondaryOhm());
    }

    /** Le biporte de la Javadoc de la classe, où h/Lm devient l'admittance 1/(jω·Lm). */
    @Override
    public void stampAc(AcSystem system) {
        double n = ratio();
        double r1 = primaryOhm();
        double r2 = secondaryOhm();
        Complex core = new Complex(1.0 / ironOhm(), -1.0 / (system.radPerS() * magnetizingH()));
        Complex total = core.plus(new Complex(1.0 / r1 + n * n / r2, 0.0));
        Complex transfer = total.inverse().times(-n / (r1 * r2));
        system.stampAdmittance(p1, p2, core.plus(new Complex(n * n / r2, 0.0)).dividedBy(total).times(1.0 / r1));
        system.stampAdmittance(s1, s2, core.plus(new Complex(1.0 / r1, 0.0)).dividedBy(total).times(1.0 / r2));
        system.stampTransadmittance(p1, p2, s1, s2, transfer);
        system.stampTransadmittance(s1, s2, p1, p2, transfer);
    }

    /** Pertes cuivre et fer, avec iₘ déjà à la fin du pas. */
    @Override
    public Stress stress(Solution solution) {
        double coreV = coreVoltageV(solution, 1.0 / ironOhm());
        double v1 = primaryVoltageV(solution);
        double v2 = secondaryVoltageV(solution);
        double i1 = (v1 - coreV) / primaryOhm();
        double i2 = (v2 - ratio() * coreV) / secondaryOhm();
        double powerW = primaryOhm() * i1 * i1 + secondaryOhm() * i2 * i2 + coreV * coreV / ironOhm();
        return new Stress(powerW, Math.max(Math.abs(i1), Math.abs(i2)),
                Math.max(Math.abs(v1), Math.abs(v2)), 0.0);
    }
}
