package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;

/**
 * Filtre fixe qui rejoue une réponse mesurée, ramenée à un gain de 1 à une fréquence choisie. Fait pour un ampli
 * commandé : sa réponse est presque plate, avec parfois une liaison dans le grave et une chute dans l'aigu.
 */
final class ResponseFilter {

    /** Amplification la plus forte pour ramener le gain à 1 : le plancher du banc, −120 dB, sans unité. */
    private static final double MAX_SCALE = 1.0e6;

    private final FilterFit fit;
    private final double referenceHz;
    private final CellBank cells;
    private final double[][] coefficients;

    /**
     * @param gains       gains aux fréquences {@link AudioModule#responseHz}
     * @param referenceHz fréquence où ce filtre a un gain de 1, en hertz
     */
    ResponseFilter(List<Double> gains, double referenceHz) {
        this.fit = FilterFit.of(gains);
        this.referenceHz = referenceHz;
        double gain = fit.gain(0, referenceHz);
        // Une fiche abîmée peut donner un gain nul : on ne divise pas par lui.
        CellTable table = new CellTable(fit, gain > 0.0 ? Math.min(1.0 / gain, MAX_SCALE) : 1.0);
        this.cells = new CellBank(fit.model().cells());
        this.coefficients = new double[table.width()][ModuleVoice.MAX_BLOCK];
        table.fill(coefficients);
    }

    /**
     * Filtre un bloc, sur place.
     *
     * @param signal {@code 2·count} échantillons à 96 kHz, en volts
     * @param count  échantillons du bloc à 48 kHz, {@link ModuleVoice#MAX_BLOCK} au plus
     */
    void process(double[] signal, int count) {
        cells.process(coefficients, signal, count);
    }

    /** @return ce filtre tel que le voit un étage de distorsion placé avant lui, essayé à la fréquence de référence */
    Waveshaper.Behind behind() {
        return fit.behind(0, referenceHz);
    }
}
