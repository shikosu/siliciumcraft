package eu.teovidal.siliciumcraft.sim.audio;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.schematic.AudioParts;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Ce qu'on écoute dans un circuit : une somme de mesures, et la valeur qui donne le son le plus fort possible.
 *
 * @param taps      mesures à additionner
 * @param fullScale valeur crête de la pleine échelle, dans l'unité {@code unit}
 * @param unit      « V » ou « A »
 */
public record ListenedSignal(List<Tap> taps, double fullScale, String unit) {

    /** Niveau audio du synthé : ±5 V (décision D125). Vaut pour un jack et pour une sonde. */
    public static final double LINE_FULL_SCALE_V = 5.0;
    /** Haut-parleur : 4 V crête font 1 W dans 8 Ω, sa limite. */
    public static final double SPEAKER_FULL_SCALE_V = 4.0;
    /**
     * Ampèremètre : 5 mA, le courant que ces mêmes 5 V font passer dans 1 kΩ, la résistance courante d'un
     * montage de synthé (choix de jeu).
     */
    public static final double CURRENT_FULL_SCALE_A = 5.0e-3;

    /** Une mesure faite à chaque pas du solveur. */
    public sealed interface Tap {

        /** @return la valeur mesurée, en volts ou en ampères */
        double read(Solution solution);

        /** Tension entre deux nœuds. */
        record Voltage(Node plus, Node minus) implements Tap {
            @Override
            public double read(Solution solution) {
                return solution.voltage(plus) - solution.voltage(minus);
            }
        }

        /** Courant d'un ampèremètre. */
        record Current(VoltageSource ammeter) implements Tap {
            @Override
            public double read(Solution solution) {
                return solution.current(ammeter);
            }
        }
    }

    public ListenedSignal {
        taps = List.copyOf(taps);
        if (!(fullScale > 0.0)) {
            throw new IllegalArgumentException("Pleine échelle invalide : " + fullScale);
        }
    }

    /**
     * Choisit le signal : tous les haut-parleurs ensemble, sinon le premier jack de sortie, sinon la sonde.
     *
     * @param circuit circuit extrait par {@code CircuitExtractor.forPreview}
     * @param probe   voie choisie à l'oscilloscope, s'il y en a une
     * @return vide s'il n'y a rien à écouter
     */
    public static Optional<ListenedSignal> choose(ExtractedCircuit circuit, Optional<GridPoint> probe) {
        List<Tap> speakers = circuit.origins().stream().filter(part -> part.kind().equals("speaker"))
                .map(part -> across(circuit, part)).toList();
        if (!speakers.isEmpty()) {
            return Optional.of(new ListenedSignal(speakers, SPEAKER_FULL_SCALE_V, "V"));
        }
        Optional<Part> jack = circuit.origins().stream()
                .filter(part -> part.kind().equals("jack") && !AudioParts.isInput(part)).findFirst();
        if (jack.isPresent()) {
            return Optional.of(new ListenedSignal(List.of(across(circuit, jack.get())), LINE_FULL_SCALE_V, "V"));
        }
        // Même règle que l'oscilloscope : au centre d'un ampèremètre, la sonde mesure son courant.
        return probe.flatMap(at -> circuit.ammeterAt(at)
                .map(ammeter -> new ListenedSignal(List.of(new Tap.Current(ammeter)), CURRENT_FULL_SCALE_A, "A"))
                .or(() -> circuit.nodeAt(at).map(node -> new ListenedSignal(
                        List.of(new Tap.Voltage(node, Node.GROUND)), LINE_FULL_SCALE_V, "V"))));
    }

    /** @return la tension entre les deux broches d'un composant, la première comptée positive */
    private static Tap across(ExtractedCircuit circuit, Part part) {
        List<Pin> pins = ComponentCatalog.find(part.kind()).orElseThrow().pins();
        return new Tap.Voltage(circuit.nodeAt(part.positionOf(pins.get(0))).orElseThrow(),
                circuit.nodeAt(part.positionOf(pins.get(1))).orElseThrow());
    }

    /** @return la valeur du signal, dans l'unité {@link #unit} */
    double read(Solution solution) {
        double sum = 0.0;
        for (Tap tap : taps) {
            sum += tap.read(solution);
        }
        return sum;
    }
}
