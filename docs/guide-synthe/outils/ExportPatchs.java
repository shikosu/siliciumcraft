import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioBench;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.engine.ModuleVoice;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.audio.rack.ModuleWorkshop;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackPlayer;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackState;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Les branchements (« patchs ») du guide : chacun passe par les règles du vrai rack ({@link RackState#edit}) et par son
 * vrai moteur de son, et on mesure ce qui sort.
 */
final class ExportPatchs {

    private static final int RATE = ModuleVoice.RATE_HZ;

    /** @param notes [début, fin, demi-ton] en secondes, au clavier ; @param bus [début, code, porte] */
    private record Patch(String id, Map<Integer, String> slots, List<RackEdit> edits, double[][] notes, double[][] bus,
                         double lengthS) {
    }

    private final Map<String, RackModule> modules = new LinkedHashMap<>();

    private RackModule module(String name) {
        return modules.computeIfAbsent(name, key -> {
            SchematicDesign design = switch (key) {
                case "lfo" -> ExportGuide.with(ModuleExample.RELAXATION.design(), Map.of("R3", 1.0e5, "C1", 1.0e-6));
                case "lfo-doux" -> ExportGuide.with(ModuleExample.RELAXATION.design(),
                        Map.of("R3", 1.0e5, "C1", 1.0e-6, "R5", 1.0e3));
                case "ar-nappe" -> ExportGuide.with(ModuleExample.ATTACK_RELEASE.design(), Map.of("R1", 1.0e5));
                case "ar-court" -> ExportGuide.with(ModuleExample.ATTACK_RELEASE.design(),
                        Map.of("R1", 1.0e3, "R2", 1.0e5));
                case "vco-lent" -> ExportGuide.with(ModuleExample.VCO.design(), Map.of("C1", 1.0e-6));
                case "lfo-rythme" -> ExportGuide.with(ModuleExample.RELAXATION.design(),
                        Map.of("R3", 1.0e5, "C1", 2.2e-6));
                case "tambour", "grosse_caisse" -> ExportGuide.DRUMS.get(key);
                default -> ModuleExample.valueOf(key.toUpperCase(java.util.Locale.ROOT)).design();
            };
            if (!(AudioBench.test(design) instanceof AudioReport.Accepted accepted)) {
                throw new IllegalStateException(key + " refusé : " + AudioBench.test(design));
            }
            return new RackModule(accepted.module(), design);
        });
    }

    private static RackEdit cord(int from, int to, JackSignal input) {
        return new RackEdit.Plug(from - 1, to - 1, input);
    }

    private static RackEdit cord(RackSource from, int to, JackSignal input) {
        return new RackEdit.Plug(from.origin(), to - 1, input);
    }

    private static RackEdit knob(int slot, JackSignal input, double volts) {
        return new RackEdit.SetLevel(slot - 1, input, volts);
    }

    private static RackEdit out(int slot) {
        return new RackEdit.PlugOutput(slot - 1);
    }

    private static List<Patch> patches() {
        JackSignal audio = JackSignal.AUDIO;
        JackSignal pitch = JackSignal.PITCH;
        JackSignal control = JackSignal.CONTROL;
        JackSignal gate = JackSignal.GATE;
        RackSource keys = RackSource.KEYBOARD_PITCH;
        RackSource held = RackSource.KEYBOARD_GATE;
        double[][] none = {};
        List<Patch> all = new ArrayList<>();
        all.add(new Patch("premier", Map.of(1, "relaxation"), List.of(out(1)), none, none, 1.0));
        all.add(new Patch("vco-seul", Map.of(1, "vco"), List.of(out(1)), none, none, 1.0));
        all.add(new Patch("voix", Map.of(1, "vco", 2, "vcf", 3, "vca", 4, "adsr"), List.of(
                cord(keys, 1, pitch), cord(1, 2, audio), knob(2, pitch, 2.0), cord(2, 3, audio), cord(held, 4, gate),
                cord(4, 3, control), out(3)), new double[][] {{0.1, 0.6, 0}, {1.1, 1.6, 7}}, none, 2.2));
        all.add(new Patch("basse", Map.of(1, "vco", 2, "vcf_resonant", 3, "vca", 4, "adsr"), List.of(
                cord(keys, 1, pitch), cord(1, 2, audio), cord(4, 2, pitch), cord(2, 3, audio), cord(held, 4, gate),
                cord(4, 3, control), out(3)), new double[][] {{0.1, 0.5, -24}, {0.8, 1.2, -17}}, none, 1.6));
        all.add(new Patch("nappe", Map.of(1, "vco", 2, "vcf", 3, "vca", 4, "ar-nappe"), List.of(
                cord(keys, 1, pitch), cord(1, 2, audio), cord(4, 2, pitch), cord(2, 3, audio), cord(held, 4, gate),
                cord(4, 3, control), out(3)), new double[][] {{0.1, 1.1, 0}}, none, 3.0));
        all.add(new Patch("percussion", Map.of(1, "vco", 2, "vcf", 3, "vca", 4, "ar-court"), List.of(
                cord(4, 1, pitch), knob(2, pitch, 3.0), cord(1, 2, audio), cord(2, 3, audio), cord(held, 4, gate),
                cord(4, 3, control), out(3)), new double[][] {{0.1, 0.13, 0}, {0.8, 0.83, 0}}, none, 1.5));
        all.add(new Patch("tremolo", Map.of(1, "vco", 3, "vca", 5, "lfo"), List.of(
                cord(keys, 1, pitch), cord(1, 3, audio), cord(5, 3, control), out(3)), new double[][] {{0.0, 1.5, 0}},
                none, 1.5));
        all.add(new Patch("tremolo-doux", Map.of(1, "vco", 3, "vca", 5, "vco-lent"), List.of(
                cord(keys, 1, pitch), cord(1, 3, audio), knob(5, pitch, 2.0), cord(5, 3, control), out(3)),
                new double[][] {{0.0, 1.5, 0}}, none, 1.5));
        all.add(new Patch("suivi", Map.of(1, "vco", 2, "vcf_resonant", 3, "vca", 4, "adsr"), List.of(
                cord(keys, 1, pitch), cord(keys, 2, pitch), cord(1, 2, audio), cord(2, 3, audio), cord(held, 4, gate),
                cord(4, 3, control), out(3)), new double[][] {{0.1, 0.5, 0}, {0.9, 1.3, 12}, {1.7, 2.1, 24}}, none, 2.4));
        all.add(new Patch("sirene", Map.of(1, "vco", 5, "lfo-doux"), List.of(cord(5, 1, pitch), out(1)), none, none, 1.5));
        all.add(new Patch("balayage", Map.of(1, "vco", 2, "vcf_resonant", 5, "vco-lent"), List.of(
                knob(1, pitch, -1.0), cord(1, 2, audio), cord(5, 2, pitch), knob(5, pitch, 0.0), out(2)), none, none, 3.0));
        int[] melody = {0, 4, 5, 7, 15, 11, 10, 8};
        double[][] steps = new double[2 * melody.length][];
        for (int i = 0; i < melody.length; i++) { // pas de 250 ms : porte haute, puis basse
            steps[2 * i] = new double[] {0.1 + 0.25 * i, 4 * melody[i], 1};
            steps[2 * i + 1] = new double[] {0.225 + 0.25 * i, 4 * melody[i], 0};
        }
        all.add(new Patch("sequenceur", Map.of(1, "vco", 2, "vcf", 3, "vca", 4, "adsr", 5, "converter"), List.of(
                cord(5, 1, pitch), new RackEdit.TapConverter(4, 0), new RackEdit.TapGate(0, 8), cord(1, 2, audio),
                knob(2, pitch, 2.0), cord(2, 3, audio), cord(RackSource.GATE_A, 4, gate), cord(4, 3, control), out(3)),
                none, steps, 2.3));
        all.add(new Patch("tambour", Map.of(1, "tambour"), List.of(cord(held, 1, gate), out(1)),
                new double[][] {{0.1, 0.2, 0}, {0.6, 1.1, 0}, {1.35, 1.4, 0}}, none, 2.0));
        all.add(new Patch("boite-a-rythmes", Map.of(1, "grosse_caisse", 2, "lfo-rythme", 3, "vco-lent"), List.of(
                cord(2, 1, gate), cord(3, 1, control), knob(3, pitch, -1.0), knob(1, pitch, 0.0), out(1)), none, none, 4.0));
        all.add(new Patch("caisse-sequencee", Map.of(1, "grosse_caisse"), List.of(new RackEdit.TapGate(0, 8),
                cord(RackSource.GATE_A, 1, gate), knob(1, control, 5.0), out(1)), none, steps, 2.3));
        return all;
    }

    static void write(Path out) throws IOException {
        ExportPatchs export = new ExportPatchs();
        Map<String, Object> all = new LinkedHashMap<>();
        for (Patch patch : patches()) {
            all.put(patch.id(), export.play(patch));
        }
        ExportGuide.write(out.resolve("patchs.json"), all);
    }

    private Map<String, Object> play(Patch patch) {
        RackState state = RackState.empty();
        for (Map.Entry<Integer, String> slot : patch.slots().entrySet()) {
            state = state.withModule(slot.getKey() - 1, Optional.of(module(slot.getValue())));
        }
        for (RackEdit edit : patch.edits()) {
            RackState before = state;
            state = before.edit(edit).orElseThrow(() -> new IllegalStateException(patch.id() + " refuse " + edit));
        }
        state = state.edit(new RackEdit.SetVolume(1.0)).orElseThrow();
        double[] volts = render(state, patch);

        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> slots = new LinkedHashMap<>();
        for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
            RackModule module = state.modules().get(slot).orElse(null);
            if (module != null) {
                slots.put(Integer.toString(slot + 1), Map.of("nom", patch.slots().get(slot + 1),
                        "entrees", module.inputs().stream().map(Enum::name).toList(), "sortie", module.output().name()));
            }
        }
        result.put("modules", slots);
        result.put("cordons", state.settings().cables().stream().map(cable -> List.of(
                RackSource.of(cable.from()).map(Enum::name).orElse(Integer.toString(cable.from() + 1)),
                Integer.toString(cable.to() + 1), cable.input().name())).toList());
        result.put("boutons", state.settings().levels().stream().map(level -> List.of(Integer.toString(level.slot() + 1),
                level.input().name(), level.volts())).toList());
        result.put("sortie", state.settings().outputSlot() + 1);
        result.put("puissance_w", state.powerW());
        double peak = 0.0;
        List<Object> track = new ArrayList<>();
        int step = RATE / 20;
        for (int from = 0; from + step <= volts.length; from += step) { // 50 ms : crête et hauteur
            double loud = 0.0;
            for (int i = from; i < from + step; i++) {
                loud = Math.max(loud, Math.abs(volts[i]));
            }
            peak = Math.max(peak, loud);
            track.add(List.of((double) from / RATE, loud, frequency(volts, from, step)));
        }
        List<Object> contour = new ArrayList<>();
        int fine = RATE / 50;
        for (int from = 0; from + fine <= volts.length; from += fine) { // 20 ms : crête seule, pour les courbes
            double loud = 0.0;
            for (int i = from; i < from + fine; i++) {
                loud = Math.max(loud, Math.abs(volts[i]));
            }
            contour.add(List.of((double) from / RATE, loud));
        }
        result.put("crete_v", peak);
        result.put("contour", contour);
        result.put("suivi", track);
        return result;
    }

    private static double[] render(RackState state, Patch patch) {
        short[] block = new short[RackPlayer.BLOCK];
        int blocks = (int) (patch.lengthS() * RATE / block.length);
        double[] volts = new double[blocks * block.length];
        try (ModuleWorkshop workshop = new ModuleWorkshop(); RackPlayer player = new RackPlayer(workshop)) {
            player.update(state, true);
            while (player.status().slots().stream().anyMatch(slot -> slot.measuring())) {
                Thread.sleep(5);
            }
            for (int b = 0; b < RATE / 10 / block.length; b++) { // le fondu d'entrée
                player.render(block, block.length);
            }
            RackSignals.Key key = RackSignals.Key.INITIAL;
            BusWord word = BusWord.NONE;
            for (int b = 0; b < blocks; b++) {
                double t = (double) b * block.length / RATE;
                RackSignals.Key now = new RackSignals.Key(key.semitone(), false);
                for (double[] note : patch.notes()) {
                    if (t >= note[0] && t < note[1]) {
                        now = new RackSignals.Key((int) note[2], true);
                    }
                }
                if (!now.equals(key)) {
                    key = now;
                    player.play(key);
                }
                BusWord next = word;
                for (double[] move : patch.bus()) {
                    if (t >= move[0]) {
                        int high = (int) move[1] | (int) move[2] << 8;
                        next = new BusWord(0xFFFF & ~high, high, 0);
                    }
                }
                if (!next.equals(word)) {
                    word = next;
                    player.begin(new RackSignals(word, key)); // valeur immédiate : ni paquet ni retard ici
                }
                player.render(block, block.length);
                for (int i = 0; i < block.length; i++) {
                    volts[b * block.length + i] = block[i] * 10.0 / Short.MAX_VALUE;
                }
            }
            player.failure().ifPresent(failure -> {
                throw failure;
            });
        } catch (InterruptedException interrupted) {
            throw new IllegalStateException(interrupted);
        }
        return volts;
    }

    /** Hauteur par passages montants à zéro, avec une hystérésis ; 0 si le son est trop faible ou trop court. */
    private static double frequency(double[] volts, int from, int count) {
        double loud = 0.0;
        for (int i = from; i < from + count; i++) {
            loud = Math.max(loud, Math.abs(volts[i]));
        }
        if (loud < 0.05) {
            return 0.0;
        }
        double first = -1.0;
        double last = -1.0;
        int crossings = 0;
        boolean armed = false;
        for (int i = from + 1; i < from + count; i++) {
            armed |= volts[i] < -0.2 * loud;
            if (armed && volts[i - 1] < 0.0 && volts[i] >= 0.0) {
                double at = i - 1 + volts[i - 1] / (volts[i - 1] - volts[i]);
                if (first < 0.0) {
                    first = at;
                } else {
                    crossings++;
                }
                last = at;
                armed = false;
            }
        }
        return crossings == 0 ? 0.0 : crossings * RATE / (last - first);
    }
}
