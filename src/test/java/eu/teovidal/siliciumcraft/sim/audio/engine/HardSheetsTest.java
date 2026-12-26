package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.ControlledAmplifier;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Filter;
import eu.teovidal.siliciumcraft.sim.audio.bench.HardSheets;
import eu.teovidal.siliciumcraft.sim.audio.bench.MeasuredFilters;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Le banc ne mesure la distorsion qu'à ±5 V. À d'autres niveaux, la voix ne colle au vrai circuit que si l'étage de
 * distorsion a ses harmoniques dans le bon sens, y compris derrière un filtre qui décale la phase, et si le module
 * garde sa polarité.
 */
class HardSheetsTest {

    private static final double RATE_HZ = VoiceProbe.RATE_HZ;
    private static final double DURATION_S = 0.05;
    private static final double FULL_COMMAND_V = 5.0;
    private static final double[] LEVELS_V = {1.0, 2.5, 10.0};

    /** Écart entre la voix et le solveur sur une raie. */
    private record Gap(double db, double degrees) {
    }

    /** Joue le même sinus des deux côtés. */
    private record Pair(double hz, double delayS, double[] exact, double[] fast) {

        static Pair filter(AudioSheet sheet, Filter filter, JackSignal command, double levelV, double hz) {
            FilterVoice voice = new FilterVoice(filter);
            return of(sheet, voice, voice.delayS(), command, 0.0, levelV, hz);
        }

        static Pair amplifier(AudioSheet sheet, ControlledAmplifier amplifier, double levelV, double hz) {
            AmplifierVoice voice = new AmplifierVoice(amplifier);
            return of(sheet, voice, voice.delayS(), JackSignal.CONTROL, FULL_COMMAND_V, levelV, hz);
        }

        private static Pair of(AudioSheet sheet, ModuleVoice voice, double delayS, JackSignal command,
                double commandV, double levelV, double hz) {
            double[] exact = HardSheets.sine(sheet, command, commandV, levelV, hz, DURATION_S, RATE_HZ);
            // Le premier échantillon exact est pris une période d'échantillonnage après le départ.
            double[] fast = VoiceProbe.play(voice, i -> levelV * Math.sin(2.0 * Math.PI * hz * (i + 1) / RATE_HZ),
                    i -> commandV, exact.length);
            return new Pair(hz, delayS, exact, fast);
        }

        Gap at(int rank) {
            int settled = exact.length / 2;
            double lineHz = rank * hz;
            double db = VoiceProbe.decibels(
                    VoiceProbe.line(fast, settled, lineHz) / VoiceProbe.line(exact, settled, lineHz));
            double shift = VoiceProbe.phase(fast, settled, lineHz) - VoiceProbe.phase(exact, settled, lineHz)
                    + 2.0 * Math.PI * lineHz * delayS;
            return new Gap(db, Math.toDegrees(Math.IEEEremainder(shift, 2.0 * Math.PI)));
        }
    }

    private static void check(String name, double levelV, int rank, Gap gap, double maxDb, double maxDegrees) {
        System.out.printf("%s à ±%.1f V, rang %d : %+.2f dB, %+.0f°%n", name, levelV, rank, gap.db(), gap.degrees());
        assertEquals(0.0, gap.db(), maxDb, name + " à ±" + levelV + " V, rang " + rank);
        assertEquals(0.0, gap.degrees(), maxDegrees, name + " à ±" + levelV + " V, rang " + rank);
    }

    @Test
    void aStageBeforeAHighPassFollowsTheSolverAtEveryLevel() {
        AudioSheet sheet = HardSheets.clippedHighPass(500.0, 0.7);
        Filter filter = MeasuredFilters.filter(sheet);
        for (double levelV : LEVELS_V) {
            Pair pair = Pair.filter(sheet, filter, null, levelV, 1.0e3);
            check("diodes, passe-haut", levelV, 1, pair.at(1), 0.3, 3.0);
            if (levelV > 1.0) { // à ±1 V, le vrai écrêtage n'a pas commencé : huit rangs l'arrondissent
                check("diodes, passe-haut", levelV, 3, pair.at(3), 2.5, 10.0);
            }
        }
    }

    @Test
    void aStateVariableBandPassFollowsTheSolverAtEveryLevel() {
        AudioSheet sheet = HardSheets.stateVariableBandPass(1.0e5);
        Filter filter = MeasuredFilters.filter(sheet);
        for (double levelV : LEVELS_V) {
            // Poussé, le vrai filtre se désaccorde : à ±10 V, sa phase au sommet tourne de 61°. On vérifie le sens.
            check("VCF, passe-bande", levelV, 1,
                    Pair.filter(sheet, filter, JackSignal.PITCH, levelV, 522.0).at(1), 1.0, 90.0);
        }
    }

    @Test
    void anInverterKeepsItsPolarityAndItsEvenRanks() {
        AudioSheet sheet = HardSheets.clippedInverter(true);
        Filter filter = MeasuredFilters.filter(sheet);
        for (double levelV : new double[] {2.5, 5.0, 10.0}) {
            Pair pair = Pair.filter(sheet, filter, null, levelV, 440.0);
            check("filtre inverseur", levelV, 1, pair.at(1), 0.5, 5.0);
            check("filtre inverseur", levelV, 2, pair.at(2), 1.0, 10.0);
        }
    }

    @Test
    void anInvertingAmplifierKeepsItsPolarityAndItsEvenRanks() {
        AudioSheet sheet = HardSheets.invertingAmplifier();
        ControlledAmplifier amplifier = MeasuredFilters.amplifier(sheet);
        for (double levelV : new double[] {2.5, 5.0, 10.0}) {
            Pair pair = Pair.amplifier(sheet, amplifier, levelV, 440.0);
            check("ampli inverseur", levelV, 1, pair.at(1), 1.0, 5.0);
            check("ampli inverseur", levelV, 2, pair.at(2), 1.5, 10.0);
        }
    }
}
