package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.function.IntToDoubleFunction;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Harmonic;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters.Complex;

class WaveshaperTest {

    private static final double SMALL_V = 1.0e-3;
    /** Sortie d'un AOP audio en butée, en volts. */
    private static final double OP_AMP_LIMIT_V = 10.67;

    /** Étages types : tension de sortie selon la tension d'entrée. */
    private static Map<String, DoubleUnaryOperator> stages() {
        Map<String, DoubleUnaryOperator> stages = new LinkedHashMap<>();
        stages.put("droit", v -> v);
        stages.put("OTA poussé", v -> 2.0 * Math.tanh(v / 2.0));
        stages.put("OTA", v -> 4.0 * Math.tanh(v / 4.0));
        stages.put("écrêtage d'un côté", v -> Math.min(v, 4.0));
        stages.put("écrêtage des deux", v -> Math.clamp(v, -2.5, 2.5));
        stages.put("AOP en butée", v -> Math.clamp(3.0 * v, -OP_AMP_LIMIT_V, OP_AMP_LIMIT_V));
        stages.put("écrêtage d'un côté, inversé", v -> -Math.min(v, 4.0));
        stages.put("AOP inverseur en butée", v -> Math.clamp(-3.0 * v, -OP_AMP_LIMIT_V, 0.5 * OP_AMP_LIMIT_V));
        stages.put("croisement", v -> 0.01 * v + Math.signum(v) * Math.max(0.0, Math.abs(v) - 0.6));
        return stages;
    }

    /** Filtre sans déphasage, dont seul le gain est donné, par rang. */
    private static Waveshaper.Behind gains(IntToDoubleFunction gain) {
        return behind(gain, rank -> 0.0);
    }

    private static Waveshaper.Behind behind(IntToDoubleFunction gain, IntToDoubleFunction phase) {
        return new Waveshaper.Behind() {
            @Override
            public double gain(int rank) {
                return gain.applyAsDouble(rank);
            }

            @Override
            public double phase(int rank) {
                return phase.applyAsDouble(rank);
            }
        };
    }

    private static double smallGain(DoubleUnaryOperator stage) {
        return Math.abs(stage.applyAsDouble(SMALL_V) / SMALL_V);
    }

    private static Waveshaper of(DoubleUnaryOperator stage) {
        return Waveshaper.of(MeasuredFilters.harmonics(stage, hz -> new Complex(1.0, 0.0), 1.0e3), smallGain(stage),
                gains(rank -> 1.0));
    }

    private static double at(Waveshaper shaper, double volts) {
        double[] one = {volts};
        shaper.process(one, 1);
        return one[0];
    }

    @Test
    void theCurveGivesBackTheMeasuredHarmonics() {
        stages().forEach((name, stage) -> {
            Waveshaper shaper = of(stage);
            for (int rank = 1; rank <= AudioModule.MAX_HARMONICS; rank++) {
                // 10⁻⁴ : en dessous, un harmonique mesuré est pris pour du bruit.
                assertEquals(MeasuredFilters.harmonic(stage, rank),
                        MeasuredFilters.harmonic(volts -> at(shaper, volts), rank), 3.0e-4, name + ", rang " + rank);
            }
        });
    }

    @Test
    void silenceStaysSilentAndASmallSignalKeepsItsGain() {
        stages().forEach((name, stage) -> {
            Waveshaper shaper = of(stage);
            assertEquals(0.0, at(shaper, 0.0), name);
            assertEquals(stage.applyAsDouble(SMALL_V) / SMALL_V, at(shaper, SMALL_V) / SMALL_V, 1.0e-3, name);
        });
    }

    @Test
    void aboveFiveVoltsTheCurveGoesOnSmoothlyBetweenTheRails() {
        double tiny = 1.0e-6;
        stages().forEach((name, stage) -> {
            Waveshaper shaper = of(stage);
            for (double side : new double[] {-1.0, 1.0}) {
                double edge = side * Waveshaper.LEVEL_V;
                double inside = (at(shaper, edge) - at(shaper, edge - side * tiny)) / tiny;
                double outside = (at(shaper, edge + side * tiny) - at(shaper, edge)) / tiny;
                assertEquals(inside, outside, 1.0e-3, name + " : même pente au bord");
                // À 8 V, la courbe suit encore l'étage à 1 V près.
                assertEquals(stage.applyAsDouble(side * 8.0), at(shaper, side * 8.0), 1.0, name + " à 8 V");
            }
            for (double volts = -1.0e3; volts <= 1.0e3; volts += 0.7) {
                assertTrue(Math.abs(at(shaper, volts)) <= ModuleVoice.RAIL_V, name);
            }
        });
    }

    @Test
    void onlyADistortingStageNeedsMoreSpeed() {
        assertTrue(of(volts -> volts).isLinear());
        assertFalse(of(volts -> 4.0 * Math.tanh(volts / 4.0)).isLinear());
    }

    @Test
    void aFilterAfterTheStageIsCompensated() {
        // L'harmonique 3 sort à −40 dB d'un filtre qui l'affaiblit de moitié : l'étage le produit à −34 dB.
        Waveshaper shaper = Waveshaper.of(
                List.of(new Harmonic(1.0, 0.0), new Harmonic(0.0, 0.0), new Harmonic(0.01, 0.0)), 0.94,
                gains(rank -> rank == 3 ? 0.5 : 1.0));
        assertEquals(0.02, MeasuredFilters.harmonic(volts -> at(shaper, volts), 3), 1.0e-6);
    }

    /** Derrière un passe-haut ou un passe-bande, les phases mesurées n'ont plus rien de 0 ou π. */
    @Test
    void theStageIsFoundBehindAnyFilter() {
        // Gains proches de 1 : un étage déjà en butée, suivi d'un filtre qui amplifie, dépasserait les rails.
        double testHz = 1.0e3;
        Map<String, DoubleFunction<Complex>> filters = Map.of(
                "passe-haut", hz -> MeasuredFilters.highPass(hz, 500.0, 0.7),
                "passe-bande inverseur", hz -> MeasuredFilters.bandPass(hz, testHz, 5.0).times(-0.9),
                "passe-bas", hz -> MeasuredFilters.lowPass(hz, 2.0e3, 3.0).times(0.7));
        filters.forEach((filterName, filter) -> stages().forEach((name, stage) -> {
            double testGain = filter.apply(testHz).magnitude();
            List<Harmonic> measured = MeasuredFilters.harmonics(stage, filter, testHz);
            // La polarité du filtre passe dans l'étage : le modèle du filtre, lui, n'inverse jamais.
            double side = filterName.contains("inverseur") ? -testGain : testGain;
            Waveshaper shaper = Waveshaper.of(measured,
                    smallGain(stage) * testGain, behind(rank -> filter.apply(rank * testHz).magnitude() / testGain,
                            rank -> filter.apply(rank * testHz).times(Math.signum(side)).angle()));
            for (int rank = 1; rank <= AudioModule.MAX_HARMONICS; rank++) {
                if (measured.get(rank - 1).level() < 1.0e-4 * measured.getFirst().level()) {
                    continue; // −80 dB à la sortie du filtre : perdu dans l'erreur du solveur, l'étage l'ignore
                }
                assertEquals(side * MeasuredFilters.harmonic(stage, rank),
                        MeasuredFilters.harmonic(volts -> at(shaper, volts), rank), 3.0e-3 * testGain,
                        name + ", " + filterName + ", rang " + rank);
            }
        }));
    }

    /** Un rang 2 affaibli 25 fois par le filtre demanderait 30 V à l'étage : la distorsion naît donc plus loin. */
    @Test
    void aStageNeverHasToLeaveTheRails() {
        Waveshaper shaper = Waveshaper.of(List.of(new Harmonic(1.0, 0.0), new Harmonic(0.1, 0.0)), 1.0,
                gains(rank -> rank == 2 ? 0.04 : 1.0));
        // La moitié de la compensation, en décibels : 0,1 / √0,04.
        assertEquals(0.5, MeasuredFilters.harmonic(volts -> at(shaper, volts), 2), 1.0e-3);
        assertEquals(1.0, MeasuredFilters.harmonic(volts -> at(shaper, volts), 1), 1.0e-3);
    }

    @Test
    void contradictoryMeasuresGiveUpTheCompensationFirst() {
        // Distorsion née après un filtre étroit : ramenée à l'entrée, elle changerait beaucoup le petit niveau.
        Waveshaper shaper = Waveshaper.of(
                List.of(new Harmonic(1.0, 0.0), new Harmonic(0.0, 0.0), new Harmonic(0.1, Math.PI)), 1.0,
                gains(rank -> rank == 1 ? 1.0 : 0.02));
        assertEquals(1.0, at(shaper, SMALL_V) / SMALL_V, 1.0e-3);
        assertEquals(1.0, MeasuredFilters.harmonic(volts -> at(shaper, volts), 1), 1.0e-3);
    }

    @Test
    void aDamagedSheetNeverEscapesTheRails() {
        for (List<Double> levels : List.of(List.of(0.0), List.of(1.0e300, 1.0e300),
                List.of(Double.POSITIVE_INFINITY, 1.0, Double.POSITIVE_INFINITY, 5.0),
                List.of(0.0, 0.0, 9.0, 9.0, 9.0, 9.0, 9.0, 9.0))) {
            List<Harmonic> harmonics = levels.stream().map(level -> new Harmonic(level, 2.0)).toList();
            for (double small : new double[] {0.0, 1.0, 1.0e300, Double.NaN}) {
                Waveshaper shaper = Waveshaper.of(harmonics, small,
                        behind(rank -> rank == 2 ? Double.NaN : 0.0, rank -> rank == 3 ? Double.NaN : 0.0));
                for (double volts = -12.0; volts <= 12.0; volts += 0.5) {
                    double out = at(shaper, volts);
                    assertTrue(Math.abs(out) <= ModuleVoice.RAIL_V, () -> harmonics + " : " + out);
                }
            }
        }
    }
}
