package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.Arrays;
import java.util.List;

/**
 * Cellules numériques en série, à variables d'état et intégrateurs trapézoïdaux (TPT). Chaque cellule calcule à la
 * fois son passe-haut, son passe-bande et son passe-bas ; la sortie en est un mélange.
 *
 * <pre>
 *   second ordre :  h = (x − (g + k)·s₁ − s₂) / (1 + g·(g + k))      b = g·h + s₁      l = g·b + s₂
 *                   s₁ ← b + g·h        s₂ ← l + g·b                 y = m_h·h + m_b·b + m_l·l
 * </pre>
 *
 * <p><b>Stable quelle que soit la commande.</b> Sans entrée, l'énergie E = s₁² + s₂² varie à chaque échantillon de
 * −4·g·k·b², jamais positif : la cellule s'éteint, même si g et k changent à chaque échantillon.
 */
final class CellBank {

    /** Vrai pour une cellule du premier ordre. */
    private final boolean[] firstOrder;
    private final double[] state1;
    private final double[] state2;

    CellBank(List<CellShape> cells) {
        this.firstOrder = new boolean[cells.size()];
        for (int cell = 0; cell < firstOrder.length; cell++) {
            firstOrder[cell] = cells.get(cell).order() == 1;
        }
        this.state1 = new double[firstOrder.length];
        this.state2 = new double[firstOrder.length];
    }

    /** Reprend la mémoire d'un autre banc s'il a les mêmes cellules : une résonance en cours ne repart pas de zéro. */
    void continueFrom(CellBank before) {
        if (Arrays.equals(firstOrder, before.firstOrder)) {
            System.arraycopy(before.state1, 0, state1, 0, state1.length);
            System.arraycopy(before.state2, 0, state2, 0, state2.length);
        }
    }

    /**
     * Filtre un bloc, sur place.
     *
     * @param coefficients lus dans une {@link CellTable} : le gain, puis g, k, m_h, m_b et m_l de chaque cellule
     * @param signal       {@code 2·count} échantillons à 96 kHz, en volts
     * @param count        nombre de colonnes de coefficients : chacune sert à deux échantillons
     */
    void process(double[][] coefficients, double[] signal, int count) {
        double[] gain = coefficients[0];
        for (int i = 0; i < count; i++) {
            signal[2 * i] *= gain[i];
            signal[2 * i + 1] *= gain[i];
        }
        for (int cell = 0; cell < firstOrder.length; cell++) {
            int at = 1 + CellTable.COEFFICIENTS * cell;
            if (firstOrder[cell]) {
                first(cell, coefficients[at], coefficients[at + 2], coefficients[at + 4], signal, count);
            } else {
                second(cell, coefficients[at], coefficients[at + 1], coefficients[at + 2], coefficients[at + 3],
                        coefficients[at + 4], signal, count);
            }
        }
    }

    private void first(int cell, double[] g, double[] high, double[] low, double[] signal, int count) {
        double s = state1[cell];
        for (int i = 0; i < 2 * count; i++) {
            int column = i >> 1;
            double x = signal[i];
            double move = (x - s) * g[column] / (1.0 + g[column]);
            double l = s + move;
            s = l + move;
            signal[i] = high[column] * (x - l) + low[column] * l;
        }
        state1[cell] = SampleGuard.flush(s);
    }

    private void second(int cell, double[] g, double[] k, double[] high, double[] band, double[] low, double[] signal,
            int count) {
        double s1 = state1[cell];
        double s2 = state2[cell];
        for (int i = 0; i < count; i++) {
            double gi = g[i];
            double loop = gi + k[i];
            double scale = 1.0 / (1.0 + gi * loop);
            double highPart = high[i];
            double bandPart = band[i];
            double lowPart = low[i];
            for (int j = 2 * i; j < 2 * i + 2; j++) {
                double h = (signal[j] - loop * s1 - s2) * scale;
                double move1 = gi * h;
                double b = s1 + move1;
                s1 = b + move1;
                double move2 = gi * b;
                double l = s2 + move2;
                s2 = l + move2;
                signal[j] = highPart * h + bandPart * b + lowPart * l;
            }
        }
        state1[cell] = SampleGuard.flush(s1);
        state2[cell] = SampleGuard.flush(s2);
    }
}
