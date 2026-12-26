package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter.Kind;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Filtre qui joue : il redonne les gains mesurés à chaque commande et la distorsion mesurée à ±5 V (voir
 * {@code docs/15-AUDIO.md} §7).
 *
 * <pre>
 *   son ──► courbe de distorsion ──► cellules analogiques virtuelles ──► sortie
 *                                              ▲
 *   commande (lue à chaque échantillon) ───────┘
 * </pre>
 */
public final class FilterVoice implements ModuleVoice {

    /** Fréquence d'essai de la distorsion quand la bande passante la contient, en hertz : celle du banc. */
    private static final double TEST_HZ = 1.0e3;

    /** Un module plus faible que cela à la fréquence d'essai est muet : −120 dB, le plancher du banc. */
    private static final double MIN_GAIN = 1.0e-6;

    private final List<JackSignal> inputs;
    private final SoundPath path;
    private final CellBank cells;
    private final CellTable table;
    private final double[][] coefficients;
    private final boolean commanded;

    /** Ajuste le modèle : quelques millisecondes. */
    public FilterVoice(Filter filter) {
        this.inputs = filter.command().map(command -> List.of(JackSignal.AUDIO, command))
                .orElse(List.of(JackSignal.AUDIO));
        FilterFit fit = FilterFit.of(filter);
        Filter.Point widest = widest(filter);
        int tested = nearest(fit.commandsV(), widest.commandV());
        double testHz = testHz(filter.kind(), widest.cutoffHz());
        // La courbe sort le niveau du module à la fréquence d'essai ; les cellules y ont donc un gain de 1.
        double gain = Math.max(MIN_GAIN, fit.gain(tested, testHz));
        this.path = new SoundPath(Waveshaper.of(filter.harmonics(), gain, fit.behind(tested, testHz)));
        this.table = new CellTable(fit, 1.0 / gain);
        this.cells = new CellBank(fit.model().cells());
        this.coefficients = new double[table.width()][MAX_BLOCK];
        this.commanded = filter.command().isPresent() && fit.commandsV().length > 1;
        table.fill(coefficients);
    }

    /** @return le réglage qui laisse passer la bande la plus large : le banc y mesure la distorsion */
    private static Filter.Point widest(Filter filter) {
        Filter.Point widest = filter.points().getFirst();
        for (Filter.Point point : filter.points()) {
            double ratio = point.cutoffHz() / widest.cutoffHz();
            if (filter.kind() == Kind.HIGH_PASS ? ratio < 1.0 : ratio > 1.0) {
                widest = point;
            }
        }
        return widest;
    }

    private static int nearest(double[] commandsV, double commandV) {
        int nearest = 0;
        for (int i = 1; i < commandsV.length; i++) {
            if (Math.abs(commandsV[i] - commandV) < Math.abs(commandsV[nearest] - commandV)) {
                nearest = i;
            }
        }
        return nearest;
    }

    /** @return la fréquence du sinus avec lequel le banc a mesuré la distorsion, en hertz */
    static double testHz(Kind kind, double cutoffHz) {
        double hz = switch (kind) {
            case LOW_PASS, BAND_STOP -> Math.min(TEST_HZ, cutoffHz / 8.0);
            case HIGH_PASS -> Math.max(TEST_HZ, 2.0 * cutoffHz);
            case BAND_PASS -> cutoffHz;
        };
        return Double.isNaN(hz) ? TEST_HZ : Math.clamp(hz, AudioModule.LOWEST_HZ, AudioModule.HIGHEST_HZ);
    }

    @Override
    public List<JackSignal> inputs() {
        return inputs;
    }

    @Override
    public void continueFrom(ModuleVoice before) {
        if (before instanceof FilterVoice old) {
            cells.continueFrom(old.cells);
        }
    }

    @Override
    public void process(double[][] inputs, double[] output, int count) {
        double[] signal = path.enter(inputs[0], count);
        if (commanded) {
            table.read(inputs[1], coefficients, count);
        }
        cells.process(coefficients, signal, count);
        path.leave(output, count);
    }

    /** @return le retard du son dans le grave, sans compter celui du filtre lui-même, en secondes */
    double delayS() {
        return path.delayS();
    }
}
