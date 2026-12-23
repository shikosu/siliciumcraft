package eu.teovidal.siliciumcraft.sim.board;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.sim.logic.EventSimulator;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.Port;
import eu.teovidal.siliciumcraft.sim.logic.RunResult;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.SimulatorState;
import eu.teovidal.siliciumcraft.sim.logic.Wire;
import eu.teovidal.siliciumcraft.sim.logicsheet.CompiledLogic;

/**
 * Carte logique : le moteur événementiel, entouré de ses broches et de son alimentation.
 *
 * <table>
 *   <caption>Effet de la tension VCC</caption>
 *   <tr><td>≥ 4,5 V</td><td>fonctionnement normal</td></tr>
 *   <tr><td>3 à 4,5 V</td><td>les entrées sont mal lues (X) : la carte devient erratique</td></tr>
 *   <tr><td>&lt; 3 V</td><td>arrêt ; après 1 s, les bascules perdent leur contenu</td></tr>
 * </table>
 */
public final class LogicBoard implements Board {

    /** Alimentation minimale garantie, en volts : 5 V − 10 %, comme la série 74. */
    static final double NORMAL_V = 4.5;
    /** Tension d'arrêt, en volts (choix de jeu : les CMOS 4000 sont garantis à partir de 3 V). */
    static final double OFF_V = 3.0;
    /** Les condensateurs de la carte gardent les bascules alimentées pendant 1 s, en ticks. */
    static final int HOLD_TICKS = 20;
    /** Seuil de lecture de la redstone : au-dessus de VCC/2, donc 7,5 sur 15. */
    static final int REDSTONE_THRESHOLD = 8;
    /** La date du simulateur déborderait après 106 jours : on repart de 0 chaque jour simulé. */
    static final long REBASE_PS = 86_400_000_000_000_000L;

    private static final double S_PER_PS = 1.0e-12;

    /** Bit d'un port d'entrée. */
    private static final class InputPin {
        final String netlistPort;
        final BoardFace face;
        final int rank;
        /** Dernier niveau donné au simulateur ; {@code null} avant le premier. */
        Signal applied;

        InputPin(String netlistPort, BoardFace face, int rank) {
            this.netlistPort = netlistPort;
            this.face = face;
            this.rank = rank;
        }
    }

    /** Bit d'un port de sortie. */
    private record OutputPin(Wire wire, BoardFace face, int rank) {
    }

    private final Netlist netlist;
    private final double staticPowerW;
    private final List<InputPin> inputPins = new ArrayList<>();
    private final List<OutputPin> outputPins = new ArrayList<>();
    private final BusWord[] received = filled();
    private final BusWord[] driven = filled();
    private final int[] redstoneIn = new int[BoardFace.values().length];

    private EventSimulator simulator;
    private long slowdown = 1;
    private double vccV;
    /** Ticks passés sans alimentation, plafonnés à {@link #HOLD_TICKS}. */
    private int offTicks;
    /** Durée simulée depuis la dernière mesure de puissance. */
    private long measuredPs;

    /** Carte neuve : toutes les bascules sont à X. */
    public LogicBoard(CompiledLogicBoard board, Pinout pinout) {
        this(board, pinout, new EventSimulator(board.netlist()));
    }

    /**
     * Reprend une carte sauvegardée.
     *
     * @throws IllegalArgumentException si l'état ne correspond pas à ce circuit
     */
    public LogicBoard(CompiledLogicBoard board, Pinout pinout, SimulatorState state) {
        this(board, pinout, new EventSimulator(board.netlist(), state));
        publish(); // les voisins retrouvent les mêmes sorties dès le chargement
    }

    private LogicBoard(CompiledLogicBoard board, Pinout pinout, EventSimulator simulator) {
        if (!pinout.fits(board.ports())) {
            throw new IllegalArgumentException("Ce brochage n'est pas celui de ce circuit");
        }
        this.netlist = board.netlist();
        this.staticPowerW = netlist.staticPowerW();
        this.simulator = simulator;
        Map<String, Wire> outputs = netlist.outputs().stream()
                .collect(Collectors.toMap(Port::name, Port::wire));
        List<String> inputs = netlist.inputs().stream().map(Port::name).toList();
        for (BoardPort port : board.ports()) {
            PinSlot slot = pinout.slots().get(port.name());
            for (int bit = 0; bit < port.width(); bit++) {
                String name = CompiledLogic.portName(port.name(), port.width(), bit);
                int rank = slot.firstRank() + bit;
                if (port.input()) {
                    inputPins.add(new InputPin(inputs.contains(name) ? name
                            : CompiledLogic.clockPortName(port.name()), slot.face(), rank));
                } else {
                    outputPins.add(new OutputPin(outputs.get(name), slot.face(), rank));
                }
            }
        }
    }

    private static BusWord[] filled() {
        BusWord[] words = new BusWord[BoardFace.values().length];
        Arrays.fill(words, BusWord.NONE);
        return words;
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

    /** Seul un vrai 1 donne du signal : 0, X et Z donnent 0. */
    @Override
    public int redstone(BoardFace face) {
        return driven[face.ordinal()].signal(0) == Signal.HIGH ? MAX_REDSTONE : 0;
    }

    // ---- Fonctionnement ---------------------------------------------------------------

    @Override
    public BoardStep tick(int budget) {
        if (vccV < OFF_V) {
            return powerOff();
        }
        offTicks = 0;
        if (simulator.timePs() >= REBASE_PS) {
            // L'énergie déjà comptée serait perdue : la mesure repart donc de zéro elle aussi.
            simulator = new EventSimulator(netlist, simulator.save());
            measuredPs = 0;
        }
        boolean readable = vccV >= NORMAL_V;
        for (InputPin pin : inputPins) {
            Signal level = readable ? read(pin) : Signal.X;
            if (level != pin.applied) {
                simulator.setInput(pin.netlistPort, level);
                pin.applied = level;
            }
        }
        long startPs = simulator.timePs();
        RunResult result = simulator.runUntil(startPs + TICK_PS / slowdown, budget);
        long simulatedPs = result.timePs() - startPs;
        measuredPs += simulatedPs;
        publish();
        return new BoardStep(simulatedPs, result.processedEvents(), result.late(),
                result.processedEvents() > 0, null);
    }

    /** Sans bus sur cette face, un conducteur de rang 0 lit la redstone, qui vaut au moins 0. */
    private Signal read(InputPin pin) {
        int face = pin.face.ordinal();
        Signal level = received[face].merge(driven[face]).signal(pin.rank);
        return level == Signal.Z && pin.rank == 0 && redstoneIn[face] != NO_REDSTONE
                ? Signal.of(redstoneIn[face] >= REDSTONE_THRESHOLD) : level;
    }

    private BoardStep powerOff() {
        Arrays.fill(driven, BusWord.NONE);
        if (offTicks < HOLD_TICKS && ++offTicks == HOLD_TICKS) {
            simulator = new EventSimulator(netlist);
            inputPins.forEach(pin -> pin.applied = null);
            measuredPs = 0;
            return BoardStep.ERASED;
        }
        return BoardStep.IDLE;
    }

    private void publish() {
        Arrays.fill(driven, BusWord.NONE);
        for (OutputPin pin : outputPins) {
            int face = pin.face().ordinal();
            driven[face] = driven[face].drive(pin.rank(), simulator.signal(pin.wire()));
        }
    }

    @Override
    public double takePowerW() {
        double switchingW = measuredPs == 0 ? 0.0
                : simulator.switchingEnergyJ() / (measuredPs * S_PER_PS);
        simulator.resetStatistics();
        measuredPs = 0;
        return vccV < OFF_V ? 0.0 : staticPowerW + switchingW;
    }

    @Override
    public BoardState.Logic save() {
        return new BoardState.Logic(simulator.save());
    }
}
