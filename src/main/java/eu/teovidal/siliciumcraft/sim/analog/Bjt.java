package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Transistor bipolaire, modèle d'Ebers-Moll en version « transport », sans capacités.
 *
 * <p>Deux diodes et deux sources de courant commandées (équations d'un NPN) :
 * <pre>
 *   diode base-émetteur    I_BE = (I_S/β_F) · (exp(V_BE/V_T) − 1)
 *   diode base-collecteur  I_BC = (I_S/β_R) · (exp(V_BC/V_T) − 1)
 *   collecteur → émetteur  I_CE = I_S · (exp(V_BE/V_T) − 1)  −  I_S · (exp(V_BC/V_T) − 1)
 *
 *   I_B = I_BE + I_BC        I_C = I_CE − I_BC
 * </pre>
 * En régime normal, I_BC est négligeable et on retrouve I_C = β_F · I_B. En saturation, les
 * deux diodes conduisent. Un PNP suit les mêmes équations avec tous les signes inversés.
 *
 * @param base           base
 * @param collector      collecteur
 * @param emitter        émetteur
 * @param model          paramètres du transistor
 * @param baseEmitterV   V_BE autour de laquelle il est linéarisé, en volts
 * @param baseCollectorV V_BC autour de laquelle il est linéarisé, en volts
 */
public record Bjt(Node base, Node collector, Node emitter, BjtModel model,
                  double baseEmitterV, double baseCollectorV) implements NonlinearComponent {

    public Bjt {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(collector, "collector");
        Objects.requireNonNull(emitter, "emitter");
        Objects.requireNonNull(model, "model");
        if (!Double.isFinite(baseEmitterV) || !Double.isFinite(baseCollectorV)) {
            throw new IllegalArgumentException("Point de fonctionnement invalide (fini requis) : V_BE = "
                    + baseEmitterV + " V, V_BC = " + baseCollectorV + " V");
        }
    }

    /** Transistor dont le calcul démarre bloqué, à 0 V. */
    public Bjt(Node base, Node collector, Node emitter, BjtModel model) {
        this(base, collector, emitter, model, 0.0, 0.0);
    }

    @Override
    public void stamp(MnaSystem system) {
        stampJunction(system, emitter, baseEmitterV, model.forwardGain(), collector, emitter);
        stampJunction(system, collector, baseCollectorV, model.reverseGain(), emitter, collector);
    }

    /**
     * Écrit une jonction (base → {@code terminal}) et la source de courant qu'elle commande
     * ({@code from} → {@code to}). Le transistor est symétrique : la même méthode sert pour
     * la jonction base-émetteur et pour la jonction base-collecteur.
     */
    private void stampJunction(MnaSystem system, Node terminal, double junctionV, double gain,
                               Node from, Node to) {
        double sign = model.polarity().sign();
        double v = sign * junctionV;

        // Diode : courant de base, β fois plus petit que le courant commandé.
        Junction diode = new Junction(model.saturationCurrentA() / gain, Junction.THERMAL_VOLTAGE_V);
        double diodeS = diode.conductanceS(v);
        system.stampConductance(base, terminal, diodeS);
        system.stampCurrentSource(base, terminal, sign * (diode.currentA(v) - diodeS * v));

        // Source commandée. Le G_min ne concerne que la diode, on le retire donc ici.
        Junction transport = new Junction(model.saturationCurrentA(), Junction.THERMAL_VOLTAGE_V);
        double transportS = transport.conductanceS(v) - Junction.GMIN_S;
        double transportA = transport.currentA(v) - Junction.GMIN_S * v;
        system.stampTransconductance(from, to, base, terminal, transportS);
        system.stampCurrentSource(from, to, sign * (transportA - transportS * v));
    }

    @Override
    public Bjt linearize(Solution solution) {
        return new Bjt(base, collector, emitter, model,
                limit(baseEmitterV, solution.voltage(base) - solution.voltage(emitter)),
                limit(baseCollectorV, solution.voltage(base) - solution.voltage(collector)));
    }

    @Override
    public double linearizationErrorV(Solution solution) {
        double emitterErrorV =
                Math.abs(solution.voltage(base) - solution.voltage(emitter) - baseEmitterV);
        double collectorErrorV =
                Math.abs(solution.voltage(base) - solution.voltage(collector) - baseCollectorV);
        return Math.max(emitterErrorV, collectorErrorV);
    }

    /** Limitation de jonction, appliquée dans le sens passant du NPN ou du PNP. */
    private double limit(double fromV, double targetV) {
        double sign = model.polarity().sign();
        Junction junction = new Junction(model.saturationCurrentA(), Junction.THERMAL_VOLTAGE_V);
        return sign * junction.limitRiseV(sign * fromV, sign * targetV);
    }

    /**
     * P = V_BE·I_BE + V_BC·I_BC + V_CE·I_transport, somme sur les trois branches du modèle. En
     * inverse, la jonction base-émetteur claque à quelques volts : c'est la tension de commande.
     */
    @Override
    public Stress stress(Solution solution) {
        double sign = model.polarity().sign();
        double vbe = sign * (solution.voltage(base) - solution.voltage(emitter));
        double vbc = sign * (solution.voltage(base) - solution.voltage(collector));
        double emitterDiodeA = diode(model.forwardGain()).currentA(vbe);
        double collectorDiodeA = diode(model.reverseGain()).currentA(vbc);
        double transportA = diode(1.0).currentA(vbe) - diode(1.0).currentA(vbc)
                - Junction.GMIN_S * (vbe - vbc);
        double vce = vbe - vbc;
        return new Stress(vbe * emitterDiodeA + vbc * collectorDiodeA + vce * transportA,
                Math.abs(transportA - collectorDiodeA), Math.abs(vce), Math.max(0.0, -vbe));
    }

    /** Jonction dont le courant est {@code gain} fois plus petit que le courant commandé. */
    private Junction diode(double gain) {
        return new Junction(model.saturationCurrentA() / gain, Junction.THERMAL_VOLTAGE_V);
    }
}
