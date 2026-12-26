package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.sim.logic.EventSimulator;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.Port;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.Wire;
import eu.teovidal.siliciumcraft.sim.logicsheet.CompiledLogic;

/**
 * Circuit logique branché au banc : ses entrées et ses sorties se manipulent par port entier, dans l'ordre
 * de l'énoncé.
 */
final class LogicRig {

    /** Valeur d'une sortie à X ou à Z : ce n'est jamais celle qu'on attend. */
    static final int UNDEFINED = -2;

    /** Entrées ou sorties, dans l'ordre de l'énoncé, sans l'horloge. */
    private final List<ChallengePort> inputs;
    private final List<ChallengePort> outputs;
    private final List<List<Wire>> outputWires = new ArrayList<>();
    private final EventSimulator simulator;
    private final int[] applied;
    private final long maxWork;
    /** Travail des simulateurs précédents du même essai. */
    private final long workBefore;

    /**
     * @param workBefore travail déjà fait par cet essai
     * @param maxWork    travail permis à l'essai entier, en événements et évaluations de portes
     */
    LogicRig(LogicSpec spec, Netlist netlist, long workBefore, long maxWork) {
        this.inputs = spec.ports().stream()
                .filter(port -> port.input() && !port.name().equals(LogicSpec.CLOCK)).toList();
        this.outputs = spec.ports().stream().filter(port -> !port.input()).toList();
        this.simulator = new EventSimulator(netlist);
        this.workBefore = workBefore;
        this.maxWork = maxWork;
        this.applied = new int[inputs.size()];
        Map<String, Wire> wires = netlist.outputs().stream().collect(Collectors.toMap(Port::name, Port::wire));
        for (ChallengePort port : outputs) {
            List<Wire> bits = new ArrayList<>();
            for (int bit = 0; bit < port.width(); bit++) {
                bits.add(wires.get(CompiledLogic.portName(port.name(), port.width(), bit)));
            }
            outputWires.add(bits);
        }
        for (int i = 0; i < inputs.size(); i++) {
            for (int bit = 0; bit < inputs.get(i).width(); bit++) {
                set(inputs.get(i), bit, false);
            }
        }
    }

    EventSimulator simulator() {
        return simulator;
    }

    long work() {
        return workBefore + simulator.workCount();
    }

    /** Applique une valeur à chaque entrée, à la date courante ; seuls les bits qui changent font un événement. */
    void apply(int[] values) {
        for (int i = 0; i < values.length; i++) {
            int changed = applied[i] ^ values[i];
            for (int bit = 0; changed != 0; bit++, changed >>>= 1) {
                if ((changed & 1) != 0) {
                    set(inputs.get(i), bit, (values[i] >>> bit & 1) != 0);
                }
            }
            applied[i] = values[i];
        }
    }

    private void set(ChallengePort port, int bit, boolean level) {
        simulator.setInput(CompiledLogic.portName(port.name(), port.width(), bit), Signal.of(level));
    }

    /** Laisse le circuit se stabiliser. */
    void settle() {
        if (simulator.runUntilStable(allowance()).late()) {
            throw overworked();
        }
    }

    void runUntil(long dateNow) {
        if (simulator.runUntil(dateNow, allowance()).late()) {
            throw overworked();
        }
    }

    private int allowance() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Essai interrompu");
        }
        return (int) Math.clamp(maxWork - work(), 1, Integer.MAX_VALUE);
    }

    private static ChallengeException overworked() {
        return new ChallengeException(ChallengeFailure.Rule.OVERWORKED, "");
    }

    /** Lit chaque sortie ; {@link #UNDEFINED} si un de ses bits ne vaut ni 0 ni 1. */
    void read(int[] values) {
        for (int i = 0; i < values.length; i++) {
            values[i] = value(outputWires.get(i));
        }
    }

    private int value(List<Wire> bits) {
        int value = 0;
        for (int bit = bits.size() - 1; bit >= 0; bit--) {
            Signal signal = simulator.signal(bits.get(bit));
            if (!signal.isDefined()) {
                return UNDEFINED;
            }
            value = value << 1 | (signal == Signal.HIGH ? 1 : 0);
        }
        return value;
    }

    int outputCount() {
        return outputs.size();
    }

    /**
     * @param given entrées dont dépendent les sorties
     * @return l'échec correspondant à l'état actuel des sorties
     */
    ChallengeException wrong(int cycle, int[] given, int[] expected) {
        List<String> obtained = new ArrayList<>();
        for (int i = 0; i < outputs.size(); i++) {
            obtained.add(outputs.get(i).write(outputWires.get(i).stream().map(simulator::signal).toList()));
        }
        return new ChallengeException(new ChallengeFailure.WrongOutput(cycle, write(inputs, given),
                write(outputs, expected), String.join(" ", obtained)));
    }

    private static String write(List<ChallengePort> ports, int[] values) {
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < ports.size(); i++) {
            texts.add(ports.get(i).write(values[i]));
        }
        return String.join(" ", texts);
    }
}
