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
    /**
     * Puissance d'un oscillateur à quartz, en watts. Valeur de jeu : 2 mA sous 5 V, l'ordre de grandeur
     * d'un oscillateur Pierce à inverseur CMOS.
     */
    static final double QUARTZ_POWER_W = 0.01;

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

    /** Oscillateur à quartz ; il démarre à 0. */
    private static final class Oscillator {
        final String netlistPort;
        final long halfPeriodPs;
        boolean high;
        long nextEdgePs;

        Oscillator(CompiledLogicBoard.Quartz quartz) {
            this.netlistPort = quartz.port();
            this.halfPeriodPs = quartz.halfPeriodPs();
        }
    }

    private final Netlist netlist;
    private final double staticPowerW;
    private final List<Oscillator> oscillators;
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
        startOscillators();
    }

    /**
     * Reprend une carte sauvegardée.
     *
     * @throws IllegalArgumentException si l'état ne correspond pas à ce circuit
     */
    public LogicBoard(CompiledLogicBoard board, Pinout pinout, BoardState.Logic state) {
        this(board, pinout, new EventSimulator(board.netlist(), state.simulator()));
        if (state.quartz().size() != oscillators.size()) {
            throw new IllegalArgumentException("Cet état n'a pas les mêmes quartz que ce circuit");
        }
        for (int i = 0; i < oscillators.size(); i++) {
            Oscillator oscillator = oscillators.get(i);
            BoardState.Phase phase = state.quartz().get(i);
            if (phase.delayPs() < 0 || phase.delayPs() > oscillator.halfPeriodPs) {
                throw new IllegalArgumentException("Phase de quartz impossible : " + phase.delayPs() + " ps");
            }
            oscillator.high = phase.high();
            oscillator.nextEdgePs = simulator.timePs() + phase.delayPs();
        }
        publish(); // les voisins retrouvent les mêmes sorties dès le chargement
    }

    private LogicBoard(CompiledLogicBoard board, Pinout pinout, EventSimulator simulator) {
        if (!pinout.fits(board.ports())) {
            throw new IllegalArgumentException("Ce brochage n'est pas celui de ce circuit");
        }
        this.netlist = board.netlist();
        this.oscillators = board.quartz().stream().map(Oscillator::new).toList();
        this.staticPowerW = netlist.staticPowerW() + oscillators.size() * QUARTZ_POWER_W;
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
            long elapsedPs = simulator.timePs();
            simulator = new EventSimulator(netlist, simulator.save());
            oscillators.forEach(oscillator -> oscillator.nextEdgePs -= elapsedPs - simulator.timePs());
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
        RunResult result = run(startPs + TICK_PS / slowdown, budget);
        long simulatedPs = result.timePs() - startPs;
        measuredPs += simulatedPs;
        publish();
        return new BoardStep(simulatedPs, result.processedEvents(), result.late(),
                result.processedEvents() > 0, null);
    }

    /** Remet les quartz à 0, au début d'une demi-période. */
    private void startOscillators() {
        for (Oscillator oscillator : oscillators) {
            oscillator.high = false;
            oscillator.nextEdgePs = simulator.timePs() + oscillator.halfPeriodPs;
            simulator.setInput(oscillator.netlistPort, Signal.LOW);
        }
    }

    /**
     * Avance jusqu'à {@code targetPs} en produisant les fronts des quartz. Un front est un événement comme
     * un autre : un quartz trop rapide épuise le budget, et la carte prend du retard.
     */
    private RunResult run(long targetPs, int budget) {
        int spent = 0;
        while (spent < budget) {
            long edgePs = oscillators.stream().mapToLong(oscillator -> oscillator.nextEdgePs).min()
                    .orElse(Long.MAX_VALUE);
            RunResult result = simulator.runUntil(Math.min(edgePs, targetPs), budget - spent);
            spent += result.processedEvents();
            if (result.late() || edgePs > targetPs) {
                return new RunResult(result.timePs(), spent, result.late());
            }
            for (Oscillator oscillator : oscillators) {
                if (oscillator.nextEdgePs == edgePs) {
                    oscillator.high = !oscillator.high;
                    oscillator.nextEdgePs += oscillator.halfPeriodPs;
                    simulator.setInput(oscillator.netlistPort, Signal.of(oscillator.high));
                }
            }
        }
        return new RunResult(simulator.timePs(), spent, true);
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
            startOscillators();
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
        return new BoardState.Logic(simulator.save(), oscillators.stream().map(oscillator ->
                new BoardState.Phase(oscillator.high, oscillator.nextEdgePs - simulator.timePs())).toList());
    }
}
