package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Convertisseur numérique-analogique : V = V_0 + Σ bits, puis un premier ordre.
 *
 * <p>Le temps d'établissement t_s est celui qu'il faut, après un saut de pleine échelle, pour rester à moins d'un
 * demi-pas. Sur n bits, le saut vaut 2ⁿ − 1 pas, donc (2ⁿ − 1)·e^(−t_s/τ) = 1/2 et
 *
 * <pre>
 *   τ = t_s / ln(2·(2ⁿ − 1))
 * </pre>
 */
public final class ConverterVoice implements ModuleVoice {

    private static final double SAMPLE_S = 1.0 / RATE_HZ;
    /** En dessous, la sortie est arrivée : cela évite les nombres dénormalisés, très lents. En volts. */
    private static final double ARRIVED_V = 1.0e-12;

    private final double zeroV;
    private final double[] bitV;
    /** Part de l'écart parcourue à chaque échantillon ; 1 : immédiat. */
    private final double share;
    private double targetV;
    private double levelV;

    public ConverterVoice(Converter converter) {
        zeroV = finite(converter.zeroV());
        bitV = converter.bitV().stream().mapToDouble(ConverterVoice::finite).toArray();
        double settlingS = converter.settlingS();
        double fullScaleSteps = (1 << bitV.length) - 1;
        share = settlingS >= SAMPLE_S && settlingS < Double.POSITIVE_INFINITY
                ? -Math.expm1(-SAMPLE_S * Math.log(2.0 * fullScaleSteps) / settlingS)
                : 1.0;
        setCode(0);
        levelV = targetV;
    }

    /** Change le code à convertir, à partir de l'échantillon suivant. Les bits en trop sont ignorés. */
    public void setCode(int code) {
        double volts = zeroV;
        for (int bit = 0; bit < bitV.length; bit++) {
            if ((code >> bit & 1) != 0) {
                volts += bitV[bit];
            }
        }
        targetV = Math.clamp(finite(volts), -RAIL_V, RAIL_V);
    }

    @Override
    public List<JackSignal> inputs() {
        return List.of();
    }

    /** La sortie part de l'ancienne tension, puis rejoint la nouvelle. */
    @Override
    public void continueFrom(ModuleVoice before) {
        if (before instanceof ConverterVoice old) {
            levelV = old.levelV;
        }
    }

    @Override
    public void process(double[][] inputs, double[] output, int count) {
        for (int i = 0; i < count; i++) {
            double gapV = targetV - levelV;
            levelV = share == 1.0 || Math.abs(gapV) < ARRIVED_V ? targetV : levelV + share * gapV;
            output[i] = levelV;
        }
    }

    private static double finite(double volts) {
        return Double.isFinite(volts) ? volts : 0.0;
    }
}
