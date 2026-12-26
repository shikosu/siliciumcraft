package eu.teovidal.siliciumcraft.sim.audio.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Oscillator;
import eu.teovidal.siliciumcraft.sim.audio.bench.OscillatorSamples;
import eu.teovidal.siliciumcraft.sim.dsp.Fft;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

class OscillatorVoiceTest {

    private static final int RATE = ModuleVoice.RATE_HZ;

    // ---- Formes connues --------------------------------------------------------------------------------

    /** Dent de scie de ±5 V, qui monte de 0 à la phase 0 : le saut est en 0,5 + décalage. */
    private static DoubleUnaryOperator saw(double shift) {
        return x -> 10.0 * frac(x - shift + 0.5) - 5.0;
    }

    private static DoubleUnaryOperator pulse(double duty, double shift) {
        return x -> frac(x - shift) < duty ? 5.0 : -5.0;
    }

    private static final DoubleUnaryOperator TRIANGLE = x -> 5.0 * (1.0 - 4.0 * Math.abs(frac(x + 0.25) - 0.5));
    private static final DoubleUnaryOperator SINE = x -> 5.0 * Math.sin(2.0 * Math.PI * x);

    private static double frac(double x) {
        return x - Math.floor(x);
    }

    /** Les 256 moyennes du banc, par sommation fine. */
    private static List<Double> cells(DoubleUnaryOperator shape) {
        int fine = 4096;
        List<Double> wave = new ArrayList<>();
        for (int i = 0; i < AudioModule.WAVE_SAMPLES; i++) {
            double sum = 0.0;
            for (int s = 0; s < fine; s++) {
                sum += shape.applyAsDouble((i + (s + 0.5) / fine) / AudioModule.WAVE_SAMPLES);
            }
            wave.add(sum / fine);
        }
        return wave;
    }

    private static Oscillator fixed(List<Double> wave, double hz) {
        return new Oscillator(List.of(new Oscillator.Note(0.0, hz, 5.0, 0.0)), wave, 0.0);
    }

    private static double[] play(ModuleVoice voice, int samples, DoubleUnaryOperator pitchAtSample) {
        double[] out = new double[samples];
        double[][] in = new double[voice.inputs().size()][ModuleVoice.MAX_BLOCK];
        double[] block = new double[ModuleVoice.MAX_BLOCK];
        for (int at = 0; at < samples; at += ModuleVoice.MAX_BLOCK) {
            int count = Math.min(ModuleVoice.MAX_BLOCK, samples - at);
            for (int i = 0; in.length > 0 && i < count; i++) {
                in[0][i] = pitchAtSample.applyAsDouble(at + i);
            }
            voice.process(in, block, count);
            System.arraycopy(block, 0, out, at, count);
        }
        return out;
    }

    /** Fréquence entre le premier et le dernier passage montant au milieu, avec hystérésis. */
    private static double frequencyHz(double[] signal) {
        double low = Arrays.stream(signal).min().orElseThrow();
        double high = Arrays.stream(signal).max().orElseThrow();
        double middle = (low + high) / 2.0;
        boolean armed = false;
        double first = -1.0;
        double last = -1.0;
        int periods = -1;
        for (int i = 1; i < signal.length; i++) {
            if (signal[i] < middle - (high - low) / 4.0) {
                armed = true;
            }
            if (armed && signal[i - 1] < middle && signal[i] >= middle) {
                last = i - 1 + (middle - signal[i - 1]) / (signal[i] - signal[i - 1]);
                first = first < 0 ? last : first;
                periods++;
                armed = false;
            }
        }
        return (double) periods * RATE / (last - first);
    }

    /** Amplitude à une fréquence, avec une fenêtre de Kaiser. */
    private static double amplitude(double[] signal, double[] window, double hz) {
        double re = 0.0;
        double im = 0.0;
        double sum = 0.0;
        for (int i = 0; i < signal.length; i++) {
            double angle = 2.0 * Math.PI * hz * i / RATE;
            re += window[i] * signal[i] * Math.cos(angle);
            im += window[i] * signal[i] * Math.sin(angle);
            sum += window[i];
        }
        return 2.0 * Math.hypot(re, im) / sum;
    }

    private static double[] kaiser(int n) {
        double beta = 14.0;
        double[] w = new double[n];
        for (int i = 0; i < n; i++) {
            double x = 2.0 * i / (n - 1) - 1.0;
            w[i] = bessel(beta * Math.sqrt(1.0 - x * x)) / bessel(beta);
        }
        return w;
    }

    private static double bessel(double x) {
        double term = 1.0;
        double sum = 1.0;
        for (int k = 1; k < 40; k++) {
            term *= (x / (2.0 * k)) * (x / (2.0 * k));
            sum += term;
        }
        return sum;
    }

    /** Coefficient de Fourier (module de l'harmonique k) d'une forme connue. */
    private static double harmonic(DoubleUnaryOperator shape, int k) {
        int n = 1 << 16;
        double re = 0.0;
        double im = 0.0;
        for (int i = 0; i < n; i++) {
            double x = (i + 0.5) / n;
            re += shape.applyAsDouble(x) * Math.cos(2.0 * Math.PI * k * x);
            im += shape.applyAsDouble(x) * Math.sin(2.0 * Math.PI * k * x);
        }
        return 2.0 * Math.hypot(re, im) / n;
    }

    // ---- Sauts -------------------------------------------------------------------------------------------

    private static List<WaveJumps.Jump> jumps(List<Double> wave) {
        return WaveJumps.find(wave.stream().mapToDouble(Double::doubleValue).toArray());
    }

    @Test
    void findsJumpsAtTheirExactPlace() {
        for (double shift : new double[] {0.0, 0.0007, 0.001953125, 0.0031, 0.4999}) {
            List<WaveJumps.Jump> saw = jumps(cells(saw(shift)));
            assertEquals(1, saw.size(), "dent de scie " + shift);
            assertEquals(0.0, distance(saw.getFirst().phase(), 0.5 + shift), 2.0e-5);
            assertEquals(-10.0, saw.getFirst().height(), 0.01);
            for (double duty : new double[] {0.5, 0.1, 0.02}) {
                List<WaveJumps.Jump> pulse = jumps(cells(pulse(duty, shift)));
                assertEquals(2, pulse.size(), "impulsion " + duty + " " + shift);
                for (WaveJumps.Jump jump : pulse) {
                    double expected = jump.height() > 0 ? shift : shift + duty;
                    assertEquals(0.0, distance(jump.phase(), expected), 1.0e-4);
                    assertEquals(10.0, Math.abs(jump.height()), 0.05);
                }
            }
        }
    }

    /** De 0,8 à 5 % : une à treize cases, à toutes les phases. Les deux fronts se gênent dans les pentes locales. */
    @Test
    void findsBothFrontsOfANarrowPulseAtEveryPhase() {
        int steps = 40;
        for (double duty : new double[] {0.008, 0.01, 0.012, 0.016, 0.02, 0.03, 0.05}) {
            for (int step = 0; step < steps; step++) {
                double shift = (double) step / steps / AudioModule.WAVE_SAMPLES;
                String name = "impulsion de " + duty + " à " + shift;
                List<WaveJumps.Jump> pulse = jumps(cells(pulse(duty, shift)));
                assertEquals(2, pulse.size(), name);
                for (WaveJumps.Jump jump : pulse) {
                    assertEquals(0.0, distance(jump.phase(), jump.height() > 0 ? shift : shift + duty), 1.0e-4, name);
                    assertEquals(10.0, Math.abs(jump.height()), 0.05, name);
                }
            }
        }
    }

    @Test
    void aSmallJumpIsFoundBesideALargeOne() {
        // Dent de scie de 10 V et créneau de 1,5 V, soit 13 % du total ; à 0,5 V, il reste dans la forme.
        for (double smallV : new double[] {1.5, 0.5}) {
            DoubleUnaryOperator shape = x -> saw(0.0011).applyAsDouble(x) + smallV / 10.0 * pulse(0.3, 0.7).applyAsDouble(x);
            assertEquals(smallV > 1.0 ? 3 : 1, jumps(cells(shape)).size(), "créneau de " + smallV + " V");
        }
    }

    /** Un petit palier juste avant un front : ses différences ressemblent à un saut, ses droites prolongées non. */
    @Test
    void aStepNextToAFrontIsNotASecondJump() {
        double[][] corners = {{39.63, -3.59}, {167.94, 2.28}, {237.29, 0.70}, {237.90, -2.47}, {239.91, 3.25},
                {251.72, -3.71}, {39.63 + AudioModule.WAVE_SAMPLES, -3.59}}; // en cases et en volts
        List<WaveJumps.Jump> found = jumps(cells(x -> {
            double cell = x * AudioModule.WAVE_SAMPLES;
            cell += cell < corners[0][0] ? AudioModule.WAVE_SAMPLES : 0.0;
            int i = 1;
            while (cell > corners[i][0]) {
                i++;
            }
            double part = (cell - corners[i - 1][0]) / (corners[i][0] - corners[i - 1][0]);
            return corners[i - 1][1] + part * (corners[i][1] - corners[i - 1][1]);
        }));
        assertEquals(1, found.size(), found::toString);
        assertTrue(found.getFirst().height() > 4.0, found::toString);
    }

    private static double distance(double a, double b) {
        double d = frac(a - b);
        return Math.min(d, 1.0 - d);
    }

    @Test
    void findsNoJumpOnSmoothOrNoisyShapes() {
        Random random = new Random(1);
        for (double shift : new double[] {0.0, 0.0013, 0.0029}) {
            assertEquals(List.of(), jumps(cells(x -> TRIANGLE.applyAsDouble(x + shift))));
            assertEquals(List.of(), jumps(cells(x -> SINE.applyAsDouble(x + shift))));
            // Fronts lents : deux cases, puis huit.
            for (double width : new double[] {2.0 / 256, 8.0 / 256}) {
                assertEquals(List.of(), jumps(cells(x -> {
                    double t = frac(x - shift);
                    return t < width ? -5.0 + 10.0 * t / width : 5.0 - 10.0 * (t - width) / (1.0 - width);
                })), "front de " + width * 256 + " cases");
            }
        }
        for (int trial = 0; trial < 50; trial++) {
            List<Double> noisy = cells(SINE).stream().map(v -> v + 0.1 * random.nextGaussian()).toList();
            assertEquals(List.of(), jumps(noisy));
        }
    }

    @Test
    void findsTheResetOfTheRealOscillators() {
        List<WaveJumps.Jump> saw = jumps(OscillatorSamples.vco().wave());
        List<WaveJumps.Jump> square = jumps(OscillatorSamples.relaxation().wave());
        System.out.println("sauts du VCO : " + saw + " ; du relaxation : " + square);
        assertEquals(1, saw.size());
        assertEquals(2, square.size());
    }

    // ---- Justesse ------------------------------------------------------------------------------------

    private static double cents(double from, double to) {
        return 1200.0 * Math.log(to / from) / Math.log(2.0);
    }

    @Test
    void playsTheMeasuredNotesInTune() {
        Oscillator module = OscillatorSamples.vco();
        OscillatorVoice voice = new OscillatorVoice(module);
        assertEquals(List.of(JackSignal.PITCH), voice.inputs());
        double worst = 0.0;
        for (Oscillator.Note note : module.notes()) {
            double[] signal = play(new OscillatorVoice(module), 10 * RATE, i -> note.pitchV());
            double error = cents(note.frequencyHz(), frequencyHz(signal));
            System.out.println(note + " : " + error + " cent");
            worst = Math.max(worst, Math.abs(error));
        }
        System.out.println("justesse aux notes mesurées, pire : " + worst + " cent");
        assertTrue(worst < 0.5);
    }

    @Test
    void playsBetweenNotesLikeTheSolver() {
        Oscillator module = OscillatorSamples.vco();
        double worst = 0.0;
        for (double pitchV : new double[] {-4.5, -2.5, -0.5, 0.25, 1.5, 3.5, 4.5}) {
            double[] signal = play(new OscillatorVoice(module), 10 * RATE, i -> pitchV);
            double error = cents(OscillatorSamples.solverHz(pitchV), frequencyHz(signal));
            System.out.println(pitchV + " V : " + error + " cent du solveur");
            worst = Math.max(worst, Math.abs(error));
        }
        assertTrue(worst < 3.0);
    }

    @Test
    void theFineTableFollowsTheCubic() {
        // Courbe très irrégulière : pentes de 0,05 à 3 octaves par volt.
        double[] hz = {20, 21, 160, 330, 340, 2700, 2710, 9000};
        List<Oscillator.Note> notes = new ArrayList<>();
        for (int i = 0; i < hz.length; i++) {
            notes.add(new Oscillator.Note(i - 3, hz[i], 5, 0));
        }
        PitchCurve curve = new PitchCurve(new Oscillator(notes, cells(SINE), 0));
        PitchCurve.Reading reading = new PitchCurve.Reading();
        double worst = 0.0;
        for (double v = -4.0; v < 6.0; v += 0.000137) {
            curve.read(v, reading);
            worst = Math.max(worst, Math.abs(cents(curve.exactHz(v), reading.increment * RATE)));
        }
        System.out.println("erreur de la table de hauteur : " + worst + " cent");
        assertTrue(worst < 0.05);
    }

    /** Pentes de 0,1 puis 3,9 octaves par volt : une cubique sans limiteur descendrait avant de monter. */
    @Test
    void theCurveNeverOvershootsTheMeasures() {
        double[] octaves = {0.0, 0.1, 4.0, 4.1, 4.1, 8.0};
        List<Oscillator.Note> notes = new ArrayList<>();
        for (int i = 0; i < octaves.length; i++) {
            notes.add(new Oscillator.Note(i, 30.0 * Math.pow(2.0, octaves[i]), 5, 0));
        }
        PitchCurve curve = new PitchCurve(new Oscillator(notes, cells(SINE), 0));
        double beforeHz = 0.0;
        for (double v = 0.0; v <= octaves.length - 1; v += 1.0e-3) {
            double hz = curve.exactHz(v);
            assertTrue(hz >= beforeHz * (1.0 - 1.0e-12), "à " + v + " V : " + beforeHz + " puis " + hz);
            beforeHz = hz;
        }
    }

    @Test
    void notesTooCloseToEachOtherStayFinite() {
        for (double gapV : new double[] {Double.MIN_VALUE, 1.0e-300, 1.0e-160, 1.0e-12}) {
            List<Oscillator.Note> notes = List.of(new Oscillator.Note(-1.0, 100.0, 5.0, 0.0),
                    new Oscillator.Note(0.0, 200.0, 5.0, 1.0), new Oscillator.Note(gapV, 1.0e5, 1.0e-3, -90.0),
                    new Oscillator.Note(2.0 * gapV, 50.0, 90.0, 90.0), new Oscillator.Note(1.0, 400.0, 5.0, 0.0));
            Oscillator forged = new Oscillator(notes, cells(saw(0.0)), 0);
            assertEquals(200.0, new PitchCurve(forged).exactHz(2.0 * gapV), 1.0e-3, "les notes serrées sont ignorées");
            OscillatorVoice voice = new OscillatorVoice(forged);
            for (double v : play(voice, RATE, i -> Math.sin(i * 0.01) * 1.0e-3 * (i % 3))) {
                assertTrue(Double.isFinite(v) && Math.abs(v) <= ModuleVoice.RAIL_V, gapV + " V d'écart : " + v);
            }
            // Et le module joue encore : une valeur finie n'est pas un silence.
            assertEquals(400.0, frequencyHz(play(voice, RATE, i -> 1.0)), 0.1, gapV + " V d'écart");
        }
    }

    // ---- Harmoniques -----------------------------------------------------------------------------------

    @Test
    void keepsTheHarmonicsOfKnownShapes() {
        String[] names = {"scie", "créneau 50 %", "créneau 10 %", "triangle", "sinus"};
        DoubleUnaryOperator[] shapes = {saw(0.0011), pulse(0.5, 0.0), pulse(0.1, 0.0023), TRIANGLE, SINE};
        int samples = RATE;
        double[] window = kaiser(samples);
        for (int s = 0; s < shapes.length; s++) {
            double fundamental = harmonic(shapes[s], 1);
            for (double hz : new double[] {30.0, 261.0, 3000.0}) {
                double[] signal = play(new OscillatorVoice(fixed(cells(shapes[s]), hz)), samples, i -> 0);
                int highest = (int) (15_000 / hz);
                // Jusqu'au rang 30, puis un échantillon des rangs élevés (un coefficient coûte une seconde de signal).
                double worst = 0.0;
                int worstRank = 0;
                for (int k = 1; k <= highest; k += k < 30 ? 1 : 13) {
                    double expected = harmonic(shapes[s], k);
                    if (expected < 1.0e-3 * fundamental) { // −60 dB : harmonique absent de la forme
                        continue;
                    }
                    double error = Math.abs(20 * Math.log10(amplitude(signal, window, k * hz) / expected));
                    if (error > worst) {
                        worst = error;
                        worstRank = k;
                    }
                }
                System.out.printf("%s à %.0f Hz : pire %.3f dB (rang %d)%n", names[s], hz, worst, worstRank);
                assertTrue(worst < 0.5, names[s] + " à " + hz);
            }
        }
    }

    /** Le banc donne des moyennes par case : au rang 100 elles perdent 2,3 dB, que les tables rendent. */
    @Test
    void aHighHarmonicKeepsItsLevel() {
        double hz = 100.0;
        int rank = 100;
        List<Double> wave = cells(x -> 3.0 * SINE.applyAsDouble(x) / 5.0 + 2.0 * Math.sin(2.0 * Math.PI * rank * x));
        double[] window = kaiser(RATE);
        double[] signal = play(new OscillatorVoice(fixed(wave, hz)), RATE, i -> 0);
        double ratio = amplitude(signal, window, rank * hz) / amplitude(signal, window, hz);
        double expected = 2.0 / (3.0 * harmonic(SINE, 1) / 5.0);
        assertEquals(0.0, 20.0 * Math.log10(ratio / expected), 0.1);
    }

    // ---- Repliement -----------------------------------------------------------------------------------

    /** @return le plus fort repliement sous 20 kHz, en décibels sous le fondamental */
    private static double aliasDb(Oscillator module, double hz) {
        int n = 1 << 16;
        double[] signal = play(new OscillatorVoice(module), n, i -> 0);
        double[] window = kaiser(n);
        double[] re = new double[n];
        double[] im = new double[n];
        double sum = 0.0;
        for (int i = 0; i < n; i++) {
            re[i] = window[i] * signal[i];
            sum += window[i];
        }
        Fft.inverse(re, im);
        double bin = (double) RATE / n;
        double fundamental = 0.0;
        double alias = 0.0;
        for (int b = 8; b * bin < 20_000; b++) {
            double level = 2.0 * Math.hypot(re[b], im[b]) / sum;
            double nearest = Math.max(1, Math.rint(b * bin / hz)) * hz;
            if (Math.abs(b * bin - nearest) <= 8 * bin) {
                if (nearest == hz) {
                    fundamental = Math.max(fundamental, level);
                }
            } else {
                alias = Math.max(alias, level);
            }
        }
        if (fundamental == 0.0) { // note trop grave pour être séparée : fondamental connu d'une scie de ±5 V
            fundamental = 10.0 / Math.PI;
        }
        return 20 * Math.log10(alias / fundamental);
    }

    @Test
    void aSawDoesNotAlias() {
        double worst = -200;
        for (double shift : new double[] {0.0, 0.0017}) {
            List<Double> wave = cells(saw(shift));
            for (double hz : new double[] {27.7, 65.4, 261.63, 1234.5, 2489.3, 4321, 7040.7, 9876, 13333, 17777,
                19876}) {
                double db = aliasDb(fixed(wave, hz), hz);
                System.out.printf("repliement à %.1f Hz : %.1f dB%n", hz, db);
                worst = Math.max(worst, db);
            }
        }
        assertTrue(worst < -80, "repliement " + worst);
    }

    @Test
    void theRealSawDoesNotAlias() {
        for (double hz : new double[] {1234.5, 4321, 9876}) {
            double db = aliasDb(fixed(OscillatorSamples.vco().wave(), hz), hz);
            System.out.printf("VCO mesuré à %.1f Hz : %.1f dB%n", hz, db);
            assertTrue(db < -80);
        }
    }

    /** Notes très graves (formule) : les harmoniques sont trop serrés pour être séparés, on prend des notes exactes. */
    @Test
    void aSlowSawDoesNotAlias() {
        int n = 1 << 18;
        for (double cycles : new double[] {107, 87}) { // 19,6 et 15,9 Hz : un nombre entier de périodes en n
            double hz = cycles * RATE / n;
            double[] signal = play(new OscillatorVoice(fixed(cells(saw(0.0017)), hz)), n, i -> 0);
            double[] im = new double[n];
            Fft.inverse(signal, im);
            double alias = 0.0;
            for (int b = 1; (double) b * RATE / n < 20_000; b++) {
                if (b % (int) cycles != 0) {
                    alias = Math.max(alias, Math.hypot(signal[b], im[b]));
                }
            }
            double db = 20 * Math.log10(alias / Math.hypot(signal[(int) cycles], im[(int) cycles]));
            System.out.printf("repliement à %.2f Hz : %.1f dB%n", hz, db);
            assertTrue(db < -80);
        }
    }

    @Test
    void aVerySlowNoteKeepsItsFronts() {
        double hz = 0.5;
        double[] signal = play(new OscillatorVoice(fixed(cells(pulse(0.1, 0.25)), hz)), 2 * RATE, i -> 0);
        // Forme centrée : 9 V en haut, −1 V en bas.
        int rise = (int) (0.25 / hz * RATE);
        assertEquals(-1.0, signal[rise - 4], 0.02);
        assertEquals(9.0, signal[rise + 4], 0.02);
        assertEquals(9.0, signal[rise + (int) (0.05 / hz * RATE)], 0.02);
        double[] slow = play(new OscillatorVoice(fixed(cells(saw(0.0)), 0.03)), RATE, i -> 0);
        assertEquals(5.0 * 2 * 0.03 * 0.5, slow[RATE / 2], 0.01);
        OscillatorSamples.slowWien().notes().forEach(note -> assertTrue(note.frequencyHz() < 20));
        double[] wien = play(new OscillatorVoice(OscillatorSamples.slowWien()), 20 * RATE, i -> 0);
        assertEquals(OscillatorSamples.slowWien().notes().getFirst().frequencyHz(), frequencyHz(wien), 1.0e-3);
    }

    @Test
    void anUltrasonicNoteIsSilent() {
        for (double hz : new double[] {23_500, 30_000, 2.0e5, 1.0e30}) {
            for (double v : play(new OscillatorVoice(fixed(cells(saw(0.0)), hz)), 1000, i -> 0)) {
                assertEquals(0.0, v, 0.0);
            }
        }
    }

    // ---- Glissando et robustesse ---------------------------------------------------------------------------

    @Test
    void glidesWithoutClicks() {
        List<Oscillator.Note> notes = new ArrayList<>();
        for (int v = -9; v <= 6; v++) {
            notes.add(new Oscillator.Note(v, 261.63 * Math.pow(2, v), 5, 0));
        }
        // Sinus : tout saut d'un échantillon à l'autre viendrait d'un changement de table.
        OscillatorVoice sine = new OscillatorVoice(new Oscillator(notes, cells(SINE), 0));
        int samples = 20 * RATE;
        double[] signal = play(sine, samples, i -> -9 + 15.0 * i / samples);
        // Un sinus de pulsation w vérifie x(i+1) + x(i−1) = 2·cos(w)·x(i), au glissement de w près.
        double worst = 0.0;
        for (int i = 1; i < samples - 1; i++) {
            double w = 2 * Math.PI * 261.63 * Math.pow(2, -9 + 15.0 * i / samples) / RATE;
            worst = Math.max(worst, Math.abs(signal[i + 1] + signal[i - 1] - 2 * Math.cos(w) * signal[i]));
        }
        System.out.println("glissando d'un sinus, pire écart : " + worst + " V");
        assertTrue(worst < 0.005);
        // Scie : la forme varie continûment avec le rang de table, de la formule des LFO jusqu'au silence.
        WaveTables tables = new WaveTables(cells(saw(0.0)));
        double click = 0.0;
        for (double level = -1.0; level < 21.0; level += 1.0e-4) {
            for (double p : new double[] {0.1, 0.4993, 0.5, 0.77}) {
                double increment = 20.0 * Math.pow(2.0, level / 2.0) / RATE;
                click = Math.max(click, Math.abs(tables.sample(p, increment, level + 1.0e-4)
                        - tables.sample(p, increment, level)));
            }
        }
        System.out.println("pire variation pour 0,06 cent de glissement : " + click + " V");
        assertTrue(click < 0.05);
    }

    @Test
    void stabilityUnderAudioRateModulationAndBadInputs() {
        Oscillator module = OscillatorSamples.vco();
        OscillatorVoice voice = new OscillatorVoice(module);
        Random random = new Random(3);
        double[] wild = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1.0e308, -1.0e308, 12, -12};
        double[] signal = play(voice, 4 * RATE, i -> {
            int n = (int) i;
            return n % 7 == 0 ? wild[random.nextInt(wild.length)] : 5.0 * Math.sin(2 * Math.PI * 3111.0 * n / RATE);
        });
        for (double v : signal) {
            assertTrue(Double.isFinite(v) && Math.abs(v) <= ModuleVoice.RAIL_V);
        }
        // Une entrée non finie vaut 0 V.
        double[] zero = play(new OscillatorVoice(module), 1000, i -> 0);
        double[] nan = play(new OscillatorVoice(module), 1000, i -> Double.NaN);
        for (int i = 0; i < 1000; i++) {
            assertEquals(zero[i], nan[i], 0.0);
        }
    }

    /** Un item peut venir d'un client modifié : la sortie reste finie et bornée. */
    @Test
    void survivesAHostileModule() {
        double[] bad = {Double.NaN, Double.POSITIVE_INFINITY, -1.0e308, 1.0e308, 0.0, -1.0, 1.0e-300};
        // Un module refuse une fréquence nulle ou négative et des hauteurs qui ne montent pas : le reste passe.
        double[] pitches = {Double.NEGATIVE_INFINITY, -1.0e308, -100.0, -1.0, 0.0, 1.0e-300, Math.ulp(1.0), 1.0, 100.0,
                1.0e308, Double.POSITIVE_INFINITY};
        double[] frequencies = {Double.POSITIVE_INFINITY, 1.0e308, 1.0e-300, Double.MIN_VALUE, 1.0, 440.0, 1.0e6};
        Random random = new Random(7);
        for (int trial = 0; trial < 40; trial++) {
            List<Oscillator.Note> notes = new ArrayList<>();
            for (double pitchV : pitches) {
                if (random.nextBoolean()) {
                    notes.add(new Oscillator.Note(pitchV, frequencies[random.nextInt(frequencies.length)],
                            bad[random.nextInt(bad.length)], bad[random.nextInt(bad.length)]));
                }
            }
            if (trial % 8 == 0 || notes.isEmpty()) { // seule, une note peut avoir une hauteur NaN
                notes = List.of(new Oscillator.Note(Double.NaN, frequencies[random.nextInt(frequencies.length)],
                        bad[random.nextInt(bad.length)], bad[random.nextInt(bad.length)]));
            }
            List<Double> wave = new ArrayList<>();
            for (int i = 0; i < AudioModule.WAVE_SAMPLES; i++) {
                wave.add(bad[random.nextInt(bad.length)]);
            }
            for (double v : play(new OscillatorVoice(new Oscillator(notes, wave, 0)), 2000, i -> i % 5 - 2)) {
                assertTrue(Double.isFinite(v) && Math.abs(v) <= ModuleVoice.RAIL_V);
            }
        }
    }

    // ---- Coût -----------------------------------------------------------------------------------------

    @Test
    void isCheapToBuildAndToRun() {
        Oscillator module = OscillatorSamples.vco();
        OscillatorVoice voice = new OscillatorVoice(module);
        double[][] in = new double[1][ModuleVoice.MAX_BLOCK];
        double[] out = new double[ModuleVoice.MAX_BLOCK];
        double roundS = 10.0;
        int blocks = (int) (roundS * RATE / ModuleVoice.MAX_BLOCK);
        com.sun.management.ThreadMXBean bean =
                (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (double pitchV : new double[] {0.0, -5.0, -4.3}) {
            Arrays.fill(in[0], pitchV);
            double share = Double.POSITIVE_INFINITY;
            long allocated = 0;
            for (int round = 0; round < 8; round++) { // les premiers tours laissent la JVM compiler
                long start = VoiceProbe.cpuNs();
                long before = bean.getCurrentThreadAllocatedBytes();
                for (int b = 0; b < blocks; b++) {
                    voice.process(in, out, out.length);
                }
                allocated = bean.getCurrentThreadAllocatedBytes() - before;
                share = Math.min(share, 1.0e-9 * (VoiceProbe.cpuNs() - start) / roundS);
            }
            System.out.printf("à %.1f V : %.4f %% d'un cœur, %d octets alloués%n", pitchV, 100 * share, allocated);
            // Mesuré : 0,10 à 0,15 %. Un cœur partagé avec un autre programme compte double, même en temps de calcul.
            assertTrue(share < 0.005, share + " d'un cœur");
            assertTrue(allocated < 1000);
        }
        double buildMs = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 40; i++) {
            long start = VoiceProbe.cpuNs();
            new OscillatorVoice(module);
            buildMs = Math.min(buildMs, 1.0e-6 * (VoiceProbe.cpuNs() - start));
        }
        System.out.printf("construction : %.2f ms à chaud ; tables : %d ko%n", buildMs,
                new WaveTables(module.wave()).memoryBytes() / 1024);
        assertTrue(buildMs < 20, buildMs + " ms");
    }
}
