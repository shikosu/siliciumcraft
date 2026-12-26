package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Converter;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;

/**
 * Essai d'un convertisseur numérique-analogique. Un bus de 16 bits a 65 536 codes : on mesure chaque bit seul, les
 * passages d'une puissance de deux à la suivante, qui sont les pires marches, et quelques codes répartis.
 */
final class ConverterBench {

    /**
     * Ce qu'un bit doit ajouter, au moins, en volts. Un bit muet n'ajoute rien ; le calcul au repos, lui, est exact à
     * mieux qu'un microvolt.
     */
    static final double MIN_BIT_V = 1.0e-6;
    /** Codes répartis sur l'échelle, en plus des puissances de deux : ils voient une sortie qui sature. */
    private static final int SPREAD_CODES = 16;
    /** Au repos, rien ne bouge de plus que cela, en volts : 1/70 du pas d'un 16 bits sur 5 V. */
    private static final double REST_TOLERANCE_V = 1.0e-6;
    private static final double MAX_REST_S = 1.0e6;
    /** Précision du solveur pour le temps d'établissement. */
    private static final double SETTLING_TOLERANCE_SCALE = 1.0e-3;

    private final TestBoard board;
    private final int bits;
    /** Rang, sur la carte, de chaque bit du poids faible au poids fort. */
    private final List<Integer> ranks;
    /** Sortie au repos des codes déjà mesurés, en volts. */
    private final TreeMap<Integer, Double> outputV = new TreeMap<>();
    private Trial.State state;
    private double powerW;

    ConverterBench(TestBoard board) {
        this.board = board;
        this.bits = board.bitCount();
        this.ranks = board.bitsByName();
        this.state = new Trial.State(board.powerUp(), 0.0);
    }

    Converter measure() {
        double zeroV = at(0);
        Trial.State zero = state;
        List<Double> bitV = new ArrayList<>();
        for (int bit = 0; bit < bits; bit++) {
            double weightV = at(1 << bit) - zeroV;
            if (weightV < MIN_BIT_V) {
                throw new RejectedException(weightV > -MIN_BIT_V ? Reason.BIT_WITHOUT_EFFECT : Reason.BIT_FALLS,
                        nameOf(bit), RejectedException.number(weightV));
            }
            if (bit > 0 && weightV <= bitV.getLast()) {
                throw new RejectedException(Reason.BIT_ORDER, nameOf(bit), RejectedException.number(weightV),
                        nameOf(bit - 1), RejectedException.number(bitV.getLast()));
            }
            bitV.add(weightV);
        }
        int full = (1 << bits) - 1;
        double fullV = at(full);
        for (int i = 1; i < SPREAD_CODES; i++) {
            at((int) ((long) full * i / SPREAD_CODES));
        }
        double stepV = (fullV - zeroV) / full;
        return new Converter(board.outputSignal(), zeroV, bitV, fullV, integralError(bitV, zeroV, stepV),
                differentialError(bitV, stepV), settlingS(zero, full, stepV), powerW);
    }

    /** @return la sortie au repos pour ce code, en volts */
    private double at(int code) {
        Double known = outputV.get(code);
        if (known != null) {
            return known;
        }
        Trial trial = new Trial(board, withCode(state, code), state.outputV(), 1.0);
        if (!trial.settle(REST_TOLERANCE_V, MAX_REST_S)) {
            throw new RejectedException(Reason.OSCILLATES);
        }
        trial.requireEndurance();
        state = trial.state();
        powerW = Math.max(powerW, trial.finalPowerW());
        outputV.put(code, state.outputV());
        return state.outputV();
    }

    private String nameOf(int bit) {
        return board.bitName(ranks.get(bit));
    }

    private List<Component> withCode(Trial.State from, int code) {
        List<Component> components = new ArrayList<>(from.components());
        for (int bit = 0; bit < bits; bit++) {
            board.setBit(components, ranks.get(bit), (code >> bit & 1) != 0);
        }
        return components;
    }

    /**
     * INL. Tant que la sortie ne sature pas, elle est la somme des bits : le pire code rassemble tous ceux qui pèsent
     * trop, ou tous ceux qui ne pèsent pas assez. Les codes mesurés ajoutent ce que cette somme ne voit pas.
     */
    private double integralError(List<Double> bitV, double zeroV, double stepV) {
        double aboveV = 0.0;
        double belowV = 0.0;
        for (int bit = 0; bit < bits; bit++) {
            double errorV = bitV.get(bit) - (1 << bit) * stepV;
            aboveV += Math.max(0.0, errorV);
            belowV += Math.max(0.0, -errorV);
        }
        double worstV = Math.max(aboveV, belowV);
        for (var measured : outputV.entrySet()) {
            worstV = Math.max(worstV, Math.abs(measured.getValue() - zeroV - measured.getKey() * stepV));
        }
        return worstV / Math.abs(stepV);
    }

    /** DNL : la marche du code 2^k − 1 au code 2^k, où un bit remplace tous les précédents, est la pire. */
    private double differentialError(List<Double> bitV, double stepV) {
        double worst = 0.0;
        double lowerBitsV = 0.0;
        for (double weightV : bitV) {
            worst = Math.max(worst, Math.abs((weightV - lowerBitsV) / stepV - 1.0));
            lowerBitsV += weightV;
        }
        return worst;
    }

    /** @return le temps pour rester à moins d'un demi-pas de la fin, du code 0 au dernier, en secondes */
    private double settlingS(Trial.State zero, int full, double stepV) {
        Trial trial = new Trial(board, withCode(zero, full), zero.outputV(), SETTLING_TOLERANCE_SCALE);
        if (!trial.settle(REST_TOLERANCE_V, MAX_REST_S)) {
            throw new RejectedException(Reason.OSCILLATES);
        }
        return EnvelopeBench.lastOutside(trial.output(), trial.output().last(), Math.abs(stepV) / 2.0);
    }
}
