package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;

/**
 * Réponse mesurée à une commande, telle que l'ajustement la voit.
 *
 * @param decibels gains aux fréquences {@link AudioModule#responseHz}
 * @param weights  poids de chaque écart, de 0 à 1
 * @param loudness poids de toute la courbe : faible si le module est presque muet à cette commande
 * @param peakDb   gain au sommet d'une résonance, qui peut tomber entre deux fréquences ; {@code NaN} sans résonance
 */
record ResponseTarget(double[] decibels, double[] weights, double loudness, double peakDb) {

    /** Bornes d'un gain mesuré : au-delà, la fiche est abîmée. −120 dB est aussi le plancher du banc. */
    private static final double MIN_GAIN = 1.0e-6;
    private static final double MAX_GAIN = 1.0e4;
    /** Sous ce niveau, un écart s'entend de moins en moins, en décibels sous le maximum. */
    private static final double AUDIBLE_DB = 40.0;
    /** En dessous, le poids est divisé par dix tous les 10 dB : sous −80 dB, on ne lit plus que l'erreur du solveur. */
    private static final double DB_PER_DECADE = 10.0;
    /** Poids le plus faible, sans unité : garde une pente plausible. */
    private static final double MIN_WEIGHT = 1.0e-4;
    /** @return vrai si le banc n'a pas mesuré ce gain, mais seulement un plafond : le vrai peut être plus faible */
    boolean isFloor(int point) {
        return decibels[point] <= decibels(MIN_GAIN);
    }

    /**
     * @param loudestDb plus grand gain du module, toutes commandes confondues, en décibels
     * @param peakGain  gain au sommet d'une résonance ; {@code NaN} s'il n'y en a pas
     */
    static ResponseTarget of(List<Double> gains, double loudestDb, double peakGain) {
        double[] decibels = new double[gains.size()];
        for (int i = 0; i < decibels.length; i++) {
            decibels[i] = decibels(gains.get(i));
        }
        double ownDb = max(decibels);
        double[] weights = new double[decibels.length];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = weight(decibels[i] - ownDb);
        }
        double peakDb = peakGain >= MIN_GAIN && peakGain <= MAX_GAIN ? decibels(peakGain) : Double.NaN;
        return new ResponseTarget(decibels, weights, weight(ownDb - loudestDb), peakDb);
    }

    /** @return le plus grand gain, en décibels */
    static double loudestDb(List<Double> gains) {
        return gains.stream().mapToDouble(ResponseTarget::decibels).max().orElse(decibels(0.0));
    }

    private static double max(double[] values) {
        double max = Double.NEGATIVE_INFINITY;
        for (double value : values) {
            max = Math.max(max, value);
        }
        return max;
    }

    private static double decibels(double gain) {
        return 20.0 * Math.log10(gain >= MIN_GAIN ? Math.min(gain, MAX_GAIN) : MIN_GAIN); // NaN compte pour rien
    }

    private static double weight(double belowMaxDb) {
        return Math.clamp(Math.pow(10.0, (belowMaxDb + AUDIBLE_DB) / DB_PER_DECADE), MIN_WEIGHT, 1.0);
    }
}
