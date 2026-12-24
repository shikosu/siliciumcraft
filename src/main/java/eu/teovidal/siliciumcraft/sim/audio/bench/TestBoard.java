package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.AudioParts;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Montage d'essai : la vraie carte du joueur sous ±12 V, telle que {@link CircuitExtractor#forBoard} la donne au
 * monde. Les jacks y apportent leur 1 kΩ en entrée et leur 100 kΩ en sortie ; les entrées logiques, les 50 Ω de
 * l'appareil qui les pilote.
 *
 * <pre>
 *   générateur ──[ 1 kΩ ]──► jack ──► circuit du joueur ──► jack ──[ 100 kΩ ]──┐
 *   bus 0 / 5 V ──[ 50 Ω ]──► étiquettes                                      masse
 * </pre>
 *
 * <p>Il compte aussi les pas de tout l'essai, pour que son coût reste borné.
 */
final class TestBoard {

    /**
     * Plafond de pas d'un essai, tous calculs confondus, pour un petit circuit : une dizaine de secondes de calcul.
     * Les modules courants en demandent de 1 500 à 45 000.
     */
    static final int MAX_STEPS = 400_000;
    /**
     * Un pas coûte plus cher sur un gros circuit (mesuré : de 10 µs à 8 nœuds à 90 µs à 43) : au-delà de ce nombre de
     * nœuds, le plafond baisse comme l'inverse du carré.
     */
    private static final int SMALL_CIRCUIT_NODES = 24;

    /** Entrée logique d'un convertisseur : son nom et le rang de sa résistance dans le circuit. */
    private record Bit(String name, int index) {
    }

    private final BoardCircuit circuit;
    /** Rang du générateur de chaque jack d'entrée. */
    private final Map<JackSignal, Integer> generators = new EnumMap<>(JackSignal.class);
    private final List<Bit> bits;
    private final JackSignal outputSignal;
    private final Node outputTip;
    private final Node outputSleeve;
    private final int maxSteps;
    private int steps;

    private TestBoard(BoardCircuit circuit) {
        this.circuit = circuit;
        List<Integer> outputs = new ArrayList<>();
        Map<JackSignal, String> refs = new EnumMap<>(JackSignal.class);
        List<Component> components = circuit.circuit().components();
        for (int i = 0; i < circuit.origins().size(); i++) {
            Part part = circuit.origins().get(i);
            boolean firstElement = i == 0 || circuit.origins().get(i - 1) != part;
            if (!part.kind().equals("jack") || !firstElement) {
                continue;
            }
            if (!AudioParts.isInput(part)) {
                outputs.add(i);
                continue;
            }
            JackSignal signal = AudioParts.signalOf(part);
            String other = refs.putIfAbsent(signal, part.ref());
            if (other != null) {
                throw new RejectedException(Reason.DUPLICATE_INPUT, signal.name(), other + ", " + part.ref());
            }
            generators.put(signal, i + 1); // la résistance de 1 kΩ, puis le générateur
        }
        if (outputs.size() != 1) {
            throw outputs.isEmpty() ? new RejectedException(Reason.NO_OUTPUT)
                    : new RejectedException(Reason.SEVERAL_OUTPUTS, String.join(", ",
                            outputs.stream().map(i -> circuit.origins().get(i).ref()).toList()));
        }
        // Charge de sortie : deux résistances en série, de la pointe au corps du jack.
        int load = outputs.getFirst();
        this.outputSignal = AudioParts.signalOf(circuit.origins().get(load));
        this.outputTip = ((Resistor) components.get(load)).a();
        this.outputSleeve = ((Resistor) components.get(load + 1)).b();
        this.bits = circuit.inputs().entrySet().stream()
                .map(input -> new Bit(input.getKey(), input.getValue()))
                .sorted(Comparator.comparing(Bit::name, TestBoard::compareNames)).toList();
        double size = Math.max(1.0, (double) circuit.circuit().nodeCount() / SMALL_CIRCUIT_NODES);
        this.maxSteps = (int) (MAX_STEPS / (size * size));
    }

    /**
     * @throws RejectedException si les jacks ne conviennent pas
     * @throws eu.teovidal.siliciumcraft.sim.schematic.ErcException si le schéma ne peut pas devenir une carte
     */
    static TestBoard mount(SchematicDesign design) {
        return new TestBoard(CircuitExtractor.forBoard(design));
    }

    /** « D2 » avant « D10 » : à préfixe égal, les nombres se comparent par leur valeur. */
    private static int compareNames(String a, String b) {
        int digitsA = trailingDigits(a);
        int digitsB = trailingDigits(b);
        String prefixA = a.substring(0, a.length() - digitsA);
        if (digitsA > 0 && digitsB > 0 && prefixA.equals(b.substring(0, b.length() - digitsB))) {
            int byValue = Long.compare(Long.parseLong(a.substring(prefixA.length())),
                    Long.parseLong(b.substring(prefixA.length())));
            return byValue != 0 ? byValue : a.compareTo(b);
        }
        return a.compareTo(b);
    }

    /** Un nom de broche a 8 caractères au plus : le nombre tient dans un {@code long}. */
    private static int trailingDigits(String name) {
        int digits = 0;
        while (digits < name.length() && Character.isDigit(name.charAt(name.length() - 1 - digits))) {
            digits++;
        }
        return digits;
    }

    // ---- Bornes ------------------------------------------------------------------------------------

    boolean hasInput(JackSignal signal) {
        return generators.containsKey(signal);
    }

    /** @return les signaux des jacks d'entrée */
    List<JackSignal> inputs() {
        return List.copyOf(generators.keySet());
    }

    JackSignal outputSignal() {
        return outputSignal;
    }

    int bitCount() {
        return bits.size();
    }

    String bitName(int bit) {
        return bits.get(bit).name();
    }

    BoardCircuit circuit() {
        return circuit;
    }

    Node outputTip() {
        return outputTip;
    }

    Node outputSleeve() {
        return outputSleeve;
    }

    int nodeCount() {
        return circuit.circuit().nodeCount();
    }

    // ---- Réglages d'une liste de composants --------------------------------------------------------

    /**
     * @return la carte à l'instant de la mise sous tension : rails à ±12 V, entrées à 0 V, condensateurs presque
     *         vides. Le millivolt que l'extracteur y laisse fait démarrer les oscillateurs symétriques
     */
    List<Component> powerUp() {
        List<Component> components = new ArrayList<>(circuit.circuit().components());
        BoardSupply supply = circuit.supply();
        for (BoardCircuit.Rail rail : circuit.rails()) {
            components.set(rail.index(), supply.railSource(rail.node(), rail.negative(), 0.0, supply.nominalV(), 0.0));
        }
        for (int bit = 0; bit < bits.size(); bit++) {
            setBit(components, bit, false);
        }
        return components;
    }

    /** Applique un signal à un jack d'entrée. */
    void setInput(List<Component> components, JackSignal signal, Waveform waveform) {
        int index = generators.get(signal);
        VoltageSource generator = (VoltageSource) components.get(index);
        components.set(index, new VoltageSource(generator.plus(), generator.minus(), waveform));
    }

    void setBit(List<Component> components, int bit, boolean high) {
        int index = bits.get(bit).index();
        Node node = ((Resistor) components.get(index)).a();
        components.set(index, BoardCircuit.driving(node));
        components.set(index + 1, BoardCircuit.drive(node, high ? circuit.supply().signalV(circuit.supply().nominalV())
                : 0.0));
    }

    // ---- Budget ----------------------------------------------------------------------------------------

    /** Compte un pas de calcul ; s'arrête aussi si le serveur ferme. */
    void countStep() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Essai interrompu");
        }
        if (++steps > maxSteps) {
            throw new RejectedException(Reason.TRIAL_TOO_LONG);
        }
    }

    int steps() {
        return steps;
    }

    /** @return le repère du composant que Newton n'arrive pas à calculer ; vide pour un rail */
    Optional<String> culprit(NonConvergenceException failure) {
        int index = failure.componentIndex();
        return index >= 0 && index < circuit.origins().size() ? Optional.of(circuit.origins().get(index).ref())
                : Optional.empty();
    }
}
