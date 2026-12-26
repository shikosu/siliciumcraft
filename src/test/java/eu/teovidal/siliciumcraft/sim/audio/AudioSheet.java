package eu.teovidal.siliciumcraft.sim.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/**
 * Schéma audio décrit par ses équipotentielles : une étiquette est posée sur chaque broche. « 0 » est la masse,
 * « VCC » et « VEE » les rails, tout autre nom une étiquette de sortie.
 */
public final class AudioSheet {

    /**
     * Fréquence de {@link #oscillator} dans LTspice 26.1, mesurée sur 60 périodes : {@code tr10-listening-oscillator.asc}
     * (UniversalOpAmp2 réglé comme un TL072). La formule 1 / (2·R·C·ln 3), pour un AOP sans retard, donne 455,1 Hz.
     */
    static final double OSCILLATOR_HZ = 451.6;

    private final List<Part> parts = new ArrayList<>();
    /** Colonne, puis ligne quand la feuille est pleine en largeur. */
    private int column;
    private int row;

    public AudioSheet add(String kind, String ref, Map<String, Double> values, String... nets) {
        Part part = new Part(kind, column, row, Orientation.R0, ref, values);
        column += 12;
        if (column > 480) {
            column = 0;
            row += 12;
        }
        parts.add(part);
        List<Pin> pins = ComponentCatalog.find(kind).orElseThrow().pins();
        assertEquals(pins.size(), nets.length, ref);
        for (int i = 0; i < nets.length; i++) {
            GridPoint at = part.positionOf(pins.get(i));
            String label = switch (nets[i]) {
                case "0" -> "ground";
                case "VCC" -> "supply";
                case "VEE" -> "supply_negative";
                default -> "output";
            };
            parts.add(new Part(label, at.x(), at.y(), Orientation.R0, label.equals("output") ? nets[i] : "", Map.of()));
        }
        return this;
    }

    /** Ce qu'on met à la place d'un jack d'un module qu'on assemble. */
    public interface JackRule {

        /** @param net équipotentielle du circuit à la pointe du jack */
        void place(String ref, Map<String, Double> values, String net);
    }

    /**
     * Recopie un autre schéma dans celui-ci : repères et équipotentielles reçoivent un préfixe, la masse et les rails
     * restent communs, et les jacks sont laissés au choix de l'appelant.
     */
    public AudioSheet append(AudioSheet module, String prefix, JackRule jacks) {
        int next = 0;
        while (next < module.parts.size()) {
            Part part = module.parts.get(next++);
            List<String> nets = new ArrayList<>();
            for (int i = ComponentCatalog.find(part.kind()).orElseThrow().pins().size(); i > 0; i--) {
                Part label = module.parts.get(next++);
                nets.add(switch (label.kind()) {
                    case "ground" -> "0";
                    case "supply" -> "VCC";
                    case "supply_negative" -> "VEE";
                    default -> prefix + label.ref();
                });
            }
            if (part.kind().equals("jack")) {
                jacks.place(part.ref(), part.values(), nets.getFirst());
            } else {
                add(part.kind(), prefix + part.ref(), part.values(), nets.toArray(String[]::new));
            }
        }
        return this;
    }

    public AudioSheet resistor(String ref, double ohms, String a, String b) {
        return add("resistor", ref, Map.of("ohms", ohms), a, b);
    }

    public AudioSheet capacitor(String ref, double farads, String a, String b) {
        return add("capacitor", ref, Map.of("farads", farads), a, b);
    }

    /** Oscillateur à relaxation : un seul AOP entre ±12 V, créneaux sur « OSC ». */
    public AudioSheet oscillator() {
        return add("op_amp_audio", "U1", Map.of(), "P", "N", "OSC", "VCC", "VEE")
                .resistor("R1", 1.0e5, "OSC", "P").resistor("R2", 1.0e5, "P", "0")
                .resistor("R3", 1.0e4, "OSC", "N").capacitor("C1", 1.0e-7, "N", "0");
    }

    /** Filtre passe-bas Sallen-Key à gain unité, 1,6 kHz, de « OSC » vers « OUT ». */
    public AudioSheet sallenKey() {
        return resistor("R10", 1.0e4, "OSC", "A").resistor("R11", 1.0e4, "A", "B")
                .capacitor("C10", 1.0e-8, "A", "OUT").capacitor("C11", 1.0e-8, "B", "0")
                .add("op_amp_audio", "U10", Map.of(), "B", "OUT", "OUT", "VCC", "VEE");
    }

    /** @return la position d'un composant, où poser une sonde */
    GridPoint at(String ref) {
        Part part = parts.stream().filter(one -> one.ref().equals(ref)).findFirst().orElseThrow();
        return new GridPoint(part.x(), part.y());
    }

    ExtractedCircuit circuit() {
        return CircuitExtractor.forPreview(design());
    }

    /** @return le schéma, accepté par le validateur */
    public SchematicDesign design() {
        List<Part> named = new ArrayList<>();
        for (Part part : parts) { // les étiquettes de masse et de rail ont chacune leur repère
            named.add(part.ref().isEmpty() ? part.withRef("P" + named.size()) : part);
        }
        SchematicDesign design = new SchematicDesign("test", "AUDIO", named, List.of(), List.of());
        assertEquals(List.of(), DesignValidator.validate(design));
        return design;
    }

    /** @return le calcul de ce schéma, sans limite de temps */
    SoundCalculation calculation(double durationS) {
        ExtractedCircuit circuit = circuit();
        return new SoundCalculation(circuit, ListenedSignal.choose(circuit, Optional.empty()).orElseThrow(), durationS,
                1.0e6, SoundCalculation.MAX_STEPS, System::nanoTime);
    }

    /**
     * @param from nombre d'échantillons ignorés à chaque bout : le démarrage et les fondus
     * @return la fréquence d'un signal alternatif, en hertz : passages par zéro en montant, interpolés
     */
    static double frequencyHz(double[] signal, int from) {
        double first = Double.NaN;
        double last = Double.NaN;
        int periods = -1;
        for (int i = from + 1; i < signal.length - from; i++) {
            if (signal[i - 1] < 0.0 && signal[i] >= 0.0) {
                last = i - signal[i] / (signal[i] - signal[i - 1]);
                if (periods++ < 0) {
                    first = last;
                }
            }
        }
        return periods * Resampler.RATE_HZ / (last - first);
    }

    static double[] toDouble(short[] samples) {
        double[] values = new double[samples.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = samples[i];
        }
        return values;
    }

    /** @return l'amplitude d'un sinus de fréquence connue, par corrélation sur la partie donnée du signal */
    static double amplitude(double[] signal, double frequencyHz, int from, int to) {
        double cosine = 0.0;
        double sine = 0.0;
        for (int i = from; i < to; i++) {
            double angle = 2.0 * Math.PI * frequencyHz * i / Resampler.RATE_HZ;
            cosine += signal[i] * Math.cos(angle);
            sine += signal[i] * Math.sin(angle);
        }
        return 2.0 * Math.hypot(cosine, sine) / (to - from);
    }

    static double peak(double[] signal, int from, int to) {
        double peak = 0.0;
        for (int i = from; i < to; i++) {
            peak = Math.max(peak, Math.abs(signal[i]));
        }
        return peak;
    }
}
