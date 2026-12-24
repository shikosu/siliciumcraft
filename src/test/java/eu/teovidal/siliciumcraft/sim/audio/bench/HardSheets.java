package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule.Envelope;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Montages choisis pour mettre le moteur rapide en défaut, et leur calcul exact : distorsion placée avant un filtre qui
 * décale beaucoup la phase, modules inverseurs, enveloppes au maintien faible ou nul.
 */
public final class HardSheets {

    private static final double REST_TOLERANCE_V = 1.0e-6;
    private static final double MAX_REST_S = 1.0e3;
    /** Exigence du calcul exact, plus serrée que celle du banc, sans unité. */
    private static final double TOLERANCE_SCALE = 0.2;

    private HardSheets() {
    }

    // ---- Calcul exact ---------------------------------------------------------------------------------------

    /**
     * Une partie d'un essai : ce que reçoivent les jacks d'entrée, dont l'horloge repart de 0 à chaque partie.
     *
     * @param inputs entrées changées ; les autres gardent leur forme d'onde
     */
    public record Phase(double durationS, Map<JackSignal, Waveform> inputs) {
    }

    /**
     * @param before   entrées au repos, avant la première partie
     * @param maxStepS pas le plus long, en secondes
     * @param rateHz   cadence des échantillons rendus ; le premier est à 1 / rateHz
     * @return la sortie, en volts
     */
    public static double[] solve(AudioSheet sheet, Map<JackSignal, Waveform> before, List<Phase> phases,
            double maxStepS, double rateHz) {
        TestBoard board = TestBoard.mount(sheet.design());
        List<Component> components = new ArrayList<>(board.powerUp());
        before.forEach((signal, wave) -> board.setInput(components, signal, wave));
        Trial rest = new Trial(board, components, 0.0, 1.0);
        rest.settle(REST_TOLERANCE_V, MAX_REST_S);
        Trial.State state = rest.state();
        double[] samples = new double[(int) Math.round(rateHz * phases.stream().mapToDouble(Phase::durationS).sum())];
        int done = 0;
        for (Phase phase : phases) {
            List<Component> next = new ArrayList<>(state.components());
            phase.inputs().forEach((signal, wave) -> board.setInput(next, signal, wave));
            Trial trial = new Trial(board, next, state.outputV(), TOLERANCE_SCALE);
            while (phase.durationS() - trial.timeS() > Trial.JUMP_S) {
                trial.step(Math.min(maxStepS, phase.durationS() - trial.timeS()));
            }
            int count = Math.min(samples.length - done, (int) Math.round(phase.durationS() * rateHz));
            for (int i = 0; i < count; i++) {
                samples[done + i] = trial.output().valueAt((i + 1) / rateHz);
            }
            done += count;
            state = trial.state();
        }
        return samples;
    }

    /** @return la réponse du circuit à un sinus, commande constante */
    public static double[] sine(AudioSheet sheet, JackSignal command, double commandV, double levelV, double hz,
            double durationS, double rateHz) {
        Map<JackSignal, Waveform> before = command == null ? Map.of()
                : Map.of(command, new Waveform.Constant(commandV));
        Phase phase = new Phase(durationS, Map.of(JackSignal.AUDIO, new Waveform.Sine(0.0, levelV, hz)));
        return solve(sheet, before, List.of(phase), Math.min(1.0 / rateHz, 0.01 / hz), rateHz);
    }

    /** @return la réponse du circuit à une porte de 5 V ouverte puis fermée */
    public static double[] note(AudioSheet sheet, double openS, double closedS, double rateHz) {
        Map<JackSignal, Waveform> closed = Map.of(JackSignal.GATE, new Waveform.Constant(0.0));
        Map<JackSignal, Waveform> open = Map.of(JackSignal.GATE, new Waveform.Constant(5.0));
        return solve(sheet, closed, List.of(new Phase(openS, open), new Phase(closedS, closed)), 1.0e-3, rateHz);
    }

    // ---- Filtres et amplis ----------------------------------------------------------------------------------

    private static AudioSheet diodes(AudioSheet sheet, String... nets) {
        for (int i = 0; i + 1 < nets.length; i++) {
            sheet.add("diode", "D" + nets[i] + nets[i + 1], Map.of(), nets[i], nets[i + 1]);
        }
        return sheet;
    }

    /** Écrêtage à ±1,2 V par deux paires de diodes, puis passe-haut de Sallen et Key. */
    public static AudioSheet clippedHighPass(double cutoffHz, double q) {
        double farads = 1.0e-8;
        double unitOhm = 1.0 / (2.0 * Math.PI * cutoffHz * farads);
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN").resistor("R4", 1.0e4, "IN", "D")
                .resistor("R5", 1.0e4, "D", "0");
        diodes(sheet, "D", "E1", "0", "E2", "D");
        Modules.opAmp(sheet, "U1", "D", "BUF", "BUF");
        sheet.capacitor("C1", farads, "BUF", "N").capacitor("C2", farads, "N", "P")
                .resistor("R1", unitOhm / (2.0 * q), "N", "OUT").resistor("R2", 2.0 * q * unitOhm, "P", "0");
        return Modules.out(Modules.opAmp(sheet, "U2", "P", "OUT", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    /**
     * Écrêtage à diodes, puis passe-bas inverseur de gain −1, à 3,4 kHz.
     *
     * @param oneSided vrai pour n'écrêter que les tensions positives : la distorsion a alors des rangs pairs
     */
    public static AudioSheet clippedInverter(boolean oneSided) {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN").resistor("R4", 1.0e4, "IN", "D");
        diodes(sheet, "D", "E1", "0");
        if (!oneSided) {
            diodes(sheet, "0", "E2", "D");
        }
        Modules.opAmp(sheet, "U1", "D", "BUF", "BUF");
        sheet.resistor("R1", 4.7e4, "BUF", "N").resistor("R2", 4.7e4, "N", "OUT").capacitor("C1", 1.0e-9, "N", "OUT");
        return Modules.out(Modules.opAmp(sheet, "U2", "0", "N", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    /** Le montage précédent, écrêté d'un seul côté, devant le VCA à OTA : un ampli commandé qui inverse. */
    public static AudioSheet invertingAmplifier() {
        AudioSheet whole = new AudioSheet();
        String[] between = new String[1];
        whole.append(clippedInverter(true), "A", (ref, values, net) -> {
            if (ref.equals("JA")) {
                whole.add("jack", ref, values, net, "0");
            } else {
                between[0] = net;
            }
        });
        whole.append(MeasuredFilters.otaVca(), "B", (ref, values, net) -> {
            if (ref.equals("JA")) {
                whole.resistor("W1", Modules.JACK_OHM, between[0], net);
            } else {
                whole.add("jack", ref, values, net, "0");
            }
        });
        return whole;
    }

    /**
     * VCF à variable d'état de docs/16, lu à la sortie de son premier intégrateur : un passe-bande.
     *
     * @param inputOhm résistance d'entrée : plus elle est grande, moins le premier OTA déforme
     */
    public static AudioSheet stateVariableBandPass(double inputOhm) {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN");
        Modules.in(sheet, "JP", JackSignal.PITCH, "CV").resistor("R1", 1.1e4, "CV", "B1").resistor("R2", 220, "B1", "0")
                .resistor("R3", 5.84e5, "K1", "VEE").capacitor("C9", 1.0e-9, "DRV", "K1")
                .resistor("R5", 4.7e3, "DRV", "E").add("pnp", "Q1", Map.of(), "B1", "K1", "E");
        diodes(sheet, "0", "E");
        Modules.opAmp(sheet, "U9", "0", "K1", "DRV");
        for (String side : List.of("1", "2")) {
            sheet.add("pnp", "QS" + side, Map.of(), "0", "Y" + side, "E").resistor("RL" + side, 1.0e4, "Y" + side,
                    "I" + side);
        }
        sheet.resistor("R10", inputOhm, "IN", "P1").resistor("R11", 220, "P1", "0").resistor("R12", 5.6e4, "OUT", "M1")
                .resistor("R20", 2.7e5, "V1", "M1").resistor("R13", 220, "M1", "0").capacitor("C1", 4.7e-10, "A", "0")
                .resistor("R14", 5.6e4, "V1", "P2").resistor("R15", 220, "P2", "0").resistor("R17", 220, "M2", "0")
                .capacitor("C2", 4.7e-10, "B", "0")
                .add("ota", "U1", Map.of(), "P1", "M1", "I1", "A", "VCC", "VEE")
                .add("ota", "U2", Map.of(), "P2", "M2", "I2", "B", "VCC", "VEE");
        Modules.opAmp(sheet, "U3", "A", "V1", "V1");
        Modules.opAmp(sheet, "U4", "B", "OUT", "OUT");
        return Modules.out(sheet, "JO", JackSignal.AUDIO, "V1");
    }

    // ---- Enveloppes -------------------------------------------------------------------------------------------

    public static Envelope envelope(AudioSheet sheet) {
        return Reports.accepted(Envelope.class, sheet);
    }

    /** Porte, diode idéale (AOP et diode), 4,7 kΩ : tout ce qui suit est isolé de la porte quand elle se ferme. */
    private static AudioSheet isolatedGate() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G");
        Modules.opAmp(sheet, "U2", "G", "X", "DRV");
        return diodes(sheet, "DRV", "X").resistor("R1", 4.7e3, "X", "B");
    }

    private static AudioSheet follower(AudioSheet sheet) {
        return Modules.out(Modules.opAmp(sheet, "U1", "C", "OUT", "OUT"), "JO", JackSignal.CONTROL, "OUT");
    }

    /** ADSR de docs/16. Le maintien vaut hold / (hold + decay) du sommet environ. */
    public static AudioSheet adsr(double decayOhm, double holdOhm) {
        return follower(isolatedGate().resistor("R2", decayOhm, "B", "C").capacitor("C2", 1.0e-5, "B", "C")
                .resistor("R3", holdOhm, "C", "0").capacitor("C1", 1.0e-6, "C", "0"));
    }

    /** Attaque-déclin dont le déclin dépend de la porte : τ = 154 ms porte ouverte, 10 ms porte fermée. */
    public static AudioSheet gatedDecay() {
        return follower(isolatedGate().resistor("R9", 1.0e6, "X", "0").capacitor("C2", 1.0e-5, "B", "C")
                .resistor("R3", 1.0e4, "C", "0").capacitor("C1", 1.0e-6, "C", "0"));
    }

    /** Diviseur compensé : le front passe par le condensateur, puis la tension retombe de moitié. Le maintien est bas. */
    public static AudioSheet compensatedDivider() {
        return follower(Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").resistor("R1", 1.0e5, "G", "C")
                .capacitor("C1", 1.0e-6, "G", "C").resistor("R2", 1.0e5, "C", "0"));
    }

    /** La porte charge aussi 10 µF : en se fermant, elle tire la sortie vers le bas. Deux condensateurs qui comptent. */
    public static AudioSheet gateCoupledDecay() {
        return follower(Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").resistor("R1", 4.7e3, "G", "C")
                .resistor("R4", 4.7e3, "C", "0").resistor("R2", 1.0e4, "C", "M").capacitor("C2", 1.0e-5, "G", "M")
                .resistor("R3", 1.0e5, "M", "0").capacitor("C1", 1.0e-6, "C", "0"));
    }

    /** Percussion : le front de la porte charge 1 µF à travers une diode idéale, puis 330 kΩ le vide. */
    public static AudioSheet triggeredDecay() {
        AudioSheet sheet = Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G").capacitor("C2", 1.0e-6, "G", "A")
                .resistor("R2", 1.0e5, "A", "0");
        Modules.opAmp(sheet, "U2", "A", "X", "DRV");
        return follower(diodes(sheet, "DRV", "X").resistor("R1", 1.0e3, "X", "C").capacitor("C1", 1.0e-6, "C", "0")
                .resistor("R3", 3.3e5, "C", "0"));
    }
}
