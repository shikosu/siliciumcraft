package eu.teovidal.siliciumcraft.sim.board;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.LongSupplier;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.EvolvingComponent;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.ReactiveComponent;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.Part;

/**
 * Carte analogique : le circuit du joueur, résolu avec un pas adaptatif.
 *
 * <ul>
 *   <li>Une broche de rang 0 convertit la redstone : V = niveau / 15 × VCC en entrée, niveau = arrondi
 *       de 15 × V / VCC en sortie. La redstone sert de convertisseur 4 bits.</li>
 *   <li>Une broche reliée à un bus vaut 0 V, VCC, ou VCC/2 si son niveau est indéterminé.</li>
 *   <li>Un composant hors de ses limites grille : il disparaît, et le circuit continue sans lui.</li>
 *   <li>Un circuit stable s'endort : il ne coûte presque plus rien.</li>
 * </ul>
 *
 * Le budget de {@link #tick} est en <b>microsecondes</b>. S'il ne suffit pas, la carte simule moins de
 * temps qu'un tick : elle est au ralenti, mais ses calculs restent justes.
 */
public final class AnalogBoard implements Board {

    /** Alimentation en dessous de laquelle les sorties valent 0, en volts. */
    private static final double OFF_V = 0.5;
    /** Niveaux logiques vus par un bus, en fraction de VCC : seuils habituels des entrées CMOS. */
    private static final double BUS_LOW = 0.3;
    private static final double BUS_HIGH = 0.7;
    /** Une sortie redstone change si V s'écarte de plus de 0,55 niveau : évite un clignotement. */
    private static final double REDSTONE_HYSTERESIS = 0.55;
    /** Rien ne bouge plus de 1 µV (ou 1 µA) en un tick : le circuit est stable. */
    private static final double QUIET_CHANGE = 1.0e-6;
    /** Reste de temps négligeable, en fraction d'un tick : arrondis de la somme des pas. */
    private static final double TIME_ROUNDING = 1.0e-9;
    private static final double PS_PER_S = 1.0e12;
    /** Après 1 s sans pouvoir calculer un seul pas, la carte est déclarée en panne. */
    private static final int MAX_STUCK_TICKS = 20;

    private record InputPin(int index, Node node, BoardFace face, int rank) {
    }

    private record OutputPin(Node node, BoardFace face, int rank) {
    }

    private final BoardCircuit circuit;
    private final LongSupplier nanoClock;
    private final AdaptiveSolver solver;
    private final AdaptiveSolver.StepResult result = new AdaptiveSolver.StepResult();
    private final StressMonitor stress;
    private final List<InputPin> inputPins = new ArrayList<>();
    private final List<OutputPin> outputPins = new ArrayList<>();
    /** Tension appliquée à chaque entrée ; NaN si personne ne la pilote. */
    private final double[] appliedV;

    private final BusWord[] received = new BusWord[BoardFace.values().length];
    private final BusWord[] driven = new BusWord[BoardFace.values().length];
    private final int[] redstoneIn = new int[BoardFace.values().length];
    private final int[] redstoneOut = new int[BoardFace.values().length];

    /** Composants grillés que le jeu n'a pas encore vus. */
    private final List<Part> newlyBurnt = new ArrayList<>();

    /** Changé par le joueur pendant qu'un autre fil calcule. */
    private volatile long slowdown = 1;
    private double vccV;
    private double suppliedV;
    private boolean asleep;
    private int stuckTicks;
    private double measuredJ;
    private double measuredS;
    private double lastPowerW;

    /** Carte neuve : condensateurs déchargés, bobines sans courant. */
    AnalogBoard(BoardCircuit circuit, List<BoardPort> ports, Pinout pinout, LongSupplier nanoClock) {
        this(circuit, ports, pinout, nanoClock, circuit.circuit().components());
    }

    /**
     * Reprend une carte sauvegardée.
     *
     * @throws IllegalArgumentException si l'état ne correspond pas à ce circuit
     */
    AnalogBoard(BoardCircuit circuit, List<BoardPort> ports, Pinout pinout, LongSupplier nanoClock,
                BoardState.Analog state) {
        this(circuit, ports, pinout, nanoClock, restore(circuit.circuit().components(), state));
        stress.restoreHeats(state.heats());
    }

    private AnalogBoard(BoardCircuit circuit, List<BoardPort> ports, Pinout pinout, LongSupplier nanoClock,
                        List<Component> components) {
        if (!pinout.fits(ports)) {
            throw new IllegalArgumentException("Ce brochage n'est pas celui de ce circuit");
        }
        this.circuit = circuit;
        this.nanoClock = nanoClock;
        this.solver = new AdaptiveSolver(circuit.circuit().nodeCount(), components, TICK_S);
        this.stress = new StressMonitor(circuit.ratings(), TICK_S);
        for (BoardPort port : ports) {
            PinSlot slot = pinout.slots().get(port.name());
            if (port.input()) {
                int index = circuit.inputs().get(port.name());
                Node node = ((Resistor) components.get(index)).a();
                inputPins.add(new InputPin(index, node, slot.face(), slot.firstRank()));
            } else {
                outputPins.add(new OutputPin(circuit.outputs().get(port.name()), slot.face(), slot.firstRank()));
            }
        }
        this.appliedV = new double[inputPins.size()];
        Arrays.fill(appliedV, Double.NaN);
        Arrays.fill(received, BusWord.NONE);
        Arrays.fill(driven, BusWord.NONE);
    }

    private static List<Component> restore(List<Component> components, BoardState.Analog state) {
        List<Double> values = state.values();
        List<Double> memory = state.memory();
        List<Component> restored = new ArrayList<>(components);
        int used = 0;
        int usedMemory = 0;
        for (int i = 0; i < restored.size(); i++) {
            if (restored.get(i) instanceof ReactiveComponent reactive) {
                if (used == values.size()) {
                    throw new IllegalArgumentException("État trop court : " + values.size() + " valeurs");
                }
                restored.set(i, reactive.withState(values.get(used++)));
            }
            // Sans mémoire enregistrée, les composants gardent leur état initial.
            if (!memory.isEmpty() && restored.get(i) instanceof EvolvingComponent evolving) {
                int end = usedMemory + evolving.memory().size();
                if (end > memory.size()) {
                    throw new IllegalArgumentException("Mémoire trop courte : " + memory.size() + " valeurs");
                }
                restored.set(i, evolving.withMemory(memory.subList(usedMemory, end)));
                usedMemory = end;
            }
        }
        if (used != values.size() || usedMemory != memory.size()) {
            throw new IllegalArgumentException("État trop long : " + values.size() + " et " + memory.size()
                    + " valeurs pour " + used + " et " + usedMemory);
        }
        return restored;
    }

    // ---- Broches --------------------------------------------------------------------

    @Override
    public void setVcc(double volts) {
        vccV = volts;
    }

    @Override
    public void setSlowdown(long factor) {
        slowdown = Math.clamp(factor, 1, MAX_SLOWDOWN);
    }

    @Override
    public void setBus(BoardFace face, BusWord word) {
        received[face.ordinal()] = word;
    }

    @Override
    public void setRedstone(BoardFace face, int level) {
        redstoneIn[face.ordinal()] = level;
    }

    @Override
    public BusWord bus(BoardFace face) {
        return driven[face.ordinal()];
    }

    @Override
    public int redstone(BoardFace face) {
        return redstoneOut[face.ordinal()];
    }

    /** @return la tension à appliquer, en volts ; NaN si la broche est en l'air */
    private double read(InputPin pin) {
        int face = pin.face().ordinal();
        return switch (received[face].signal(pin.rank())) {
            case LOW -> 0.0;
            case HIGH -> vccV;
            case X -> vccV / 2.0;
            // Sur une broche bidirectionnelle, la carte pilote déjà ce conducteur elle-même.
            case Z -> pin.rank() == 0 && redstoneIn[face] != NO_REDSTONE && driven[face].signal(0) == Signal.Z
                    ? vccV * redstoneIn[face] / MAX_REDSTONE : Double.NaN;
        };
    }

    private void applyInputs() {
        if (vccV != suppliedV) {
            suppliedV = vccV;
            asleep = false; // même sans symbole VCC : les seuils de sortie en dépendent
            if (circuit.supplyIndex().isPresent()) {
                solver.replace(circuit.supplyIndex().getAsInt(),
                        new VoltageSource(supply().plus(), Node.GROUND, vccV));
            }
        }
        for (int i = 0; i < appliedV.length; i++) {
            InputPin pin = inputPins.get(i);
            double volts = read(pin);
            if (Double.compare(volts, appliedV[i]) != 0) { // compare : NaN est égal à NaN
                appliedV[i] = volts;
                boolean floating = Double.isNaN(volts);
                solver.replace(pin.index(), floating ? BoardCircuit.floating(pin.node())
                        : BoardCircuit.driving(pin.node()));
                solver.replace(pin.index() + 1, BoardCircuit.drive(pin.node(), floating ? 0.0 : volts));
                asleep = false;
            }
        }
    }

    private VoltageSource supply() {
        return (VoltageSource) solver.components().get(circuit.supplyIndex().getAsInt());
    }

    // ---- Fonctionnement ---------------------------------------------------------------

    @Override
    public BoardStep tick(int budget) {
        long startNs = nanoClock.getAsLong();
        applyInputs();
        long factor = slowdown; // lu une seule fois : le joueur peut le changer pendant le calcul
        double wantedS = TICK_S / factor;
        if (asleep) {
            // Les tensions ne bougent plus, mais un composant peut encore chauffer.
            accumulate(result.solution(), wantedS);
            boolean changed = stress.isOverheating() | removeBurnt();
            return new BoardStep(Math.round(wantedS * PS_PER_S), 1, false, changed, null);
        }
        double doneS = 0.0;
        double largestChange = 0.0;
        boolean late = false;
        while (wantedS - doneS > wantedS * TIME_ROUNDING) {
            if (doneS > 0.0 && nanoClock.getAsLong() - startNs >= budget * 1_000L) {
                late = true;
                break;
            }
            double stepS;
            try {
                stepS = solver.step(wantedS - doneS, result);
            } catch (NonConvergenceException | SingularMatrixException stuck) {
                if (doneS == 0.0 && ++stuckTicks >= MAX_STUCK_TICKS) {
                    throw new ErcException(circuit.explain(stuck));
                }
                late = true; // l'état n'a pas changé : on réessaiera, les entrées auront peut-être bougé
                break;
            }
            stuckTicks = 0;
            doneS += stepS;
            largestChange = Math.max(largestChange, solver.lastChange());
            accumulate(result.middle(), stepS * AdaptiveSolver.StepResult.MIDDLE_WEIGHT);
            accumulate(result.solution(), stepS * AdaptiveSolver.StepResult.END_WEIGHT);
            if (removeBurnt()) {
                largestChange = Double.POSITIVE_INFINITY;
            }
        }
        asleep = !late && factor == 1 && largestChange < QUIET_CHANGE;
        if (result.solution() != null) {
            publish();
        }
        int spentUs = (int) Math.min(Integer.MAX_VALUE, (nanoClock.getAsLong() - startNs) / 1_000L + 1);
        return new BoardStep(Math.round(doneS * PS_PER_S), spentUs, late, largestChange > 0.0, null);
    }

    /** Ajoute l'énergie et l'échauffement d'une durée passée dans l'état de cette solution. */
    private void accumulate(Solution solution, double durationS) {
        stress.record(solver.components(), solution, durationS);
        if (circuit.supplyIndex().isPresent()) {
            // Le courant d'une source est compté entrant par sa borne + : négatif quand elle débite.
            measuredJ -= vccV * solution.current(supply()) * durationS;
        }
        measuredS += durationS;
    }

    /** Un composant détruit laisse un trou : le circuit continue sans lui. */
    private boolean removeBurnt() {
        boolean found = false;
        OptionalInt destroyed;
        while ((destroyed = stress.destroyed()).isPresent()) {
            Part part = circuit.origins().get(destroyed.getAsInt());
            for (int i = 0; i < circuit.origins().size(); i++) {
                if (circuit.origins().get(i).equals(part)) { // un transistor porte aussi sa capacité d'entrée
                    solver.replace(i, new CurrentSource(Node.GROUND, Node.GROUND, 0.0));
                    stress.disconnect(i);
                }
            }
            newlyBurnt.add(part);
            asleep = false;
            found = true;
        }
        return found;
    }

    private void publish() {
        Arrays.fill(driven, BusWord.NONE);
        int[] levels = new int[redstoneOut.length];
        for (OutputPin pin : outputPins) {
            int face = pin.face().ordinal();
            if (vccV < OFF_V) {
                continue;
            }
            double ratio = result.solution().voltage(pin.node()) / vccV;
            driven[face] = driven[face].drive(pin.rank(), ratio <= BUS_LOW ? Signal.LOW
                    : ratio >= BUS_HIGH ? Signal.HIGH : Signal.X);
            if (pin.rank() == 0) {
                double level = Math.clamp(ratio * MAX_REDSTONE, 0.0, MAX_REDSTONE);
                levels[face] = Math.abs(level - redstoneOut[face]) <= REDSTONE_HYSTERESIS
                        ? redstoneOut[face] : (int) Math.round(level);
            }
        }
        System.arraycopy(levels, 0, redstoneOut, 0, levels.length);
    }

    @Override
    public double takePowerW() {
        if (measuredS > 0.0) {
            lastPowerW = Math.max(0.0, measuredJ / measuredS);
            measuredJ = 0.0;
            measuredS = 0.0;
        }
        return lastPowerW;
    }

    @Override
    public List<Part> takeBurnt() {
        List<Part> parts = List.copyOf(newlyBurnt);
        newlyBurnt.clear();
        return parts;
    }

    /**
     * Sons à jouer depuis le dernier appel. Aucun composant n'en produit pour l'instant.
     *
     * @return les sons, dans l'ordre où ils se sont produits
     */
    public List<BoardSound> takeSounds() {
        return List.of();
    }

    /** L'état ne compte que les composants encore présents, comme le plan après {@link #takeBurnt}. */
    @Override
    public BoardState.Analog save() {
        List<Double> values = new ArrayList<>();
        List<Double> memory = new ArrayList<>();
        for (Component component : solver.components()) {
            if (component instanceof ReactiveComponent reactive) {
                values.add(reactive.state());
            }
            if (component instanceof EvolvingComponent evolving) {
                memory.addAll(evolving.memory());
            }
        }
        return new BoardState.Analog(values, stress.heats(), memory);
    }
}
