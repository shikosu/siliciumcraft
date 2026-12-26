package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.CompiledLogicBoard;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.logic.DesignWarning;
import eu.teovidal.siliciumcraft.sim.logic.EventSimulator;
import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.NetlistChecker;
import eu.teovidal.siliciumcraft.sim.logic.Port;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.TimingAnalyzer;
import eu.teovidal.siliciumcraft.sim.logic.TimingReport;
import eu.teovidal.siliciumcraft.sim.logic.Wire;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.PartPath;

/**
 * Banc des défis logiques.
 *
 * <h2>Règles imposées au circuit</h2>
 * <ul>
 *   <li>Les ports de l'énoncé, au nom et à la largeur près ; des sorties en plus sont permises.</li>
 *   <li>Aucune boucle sans bascule. Un circuit combinatoire n'a aucune mémoire ; un circuit séquentiel
 *       n'a que des bascules D, toutes sur {@code CLK}, sans porte sur l'horloge.</li>
 *   <li>Une sortie dont l'énoncé fixe la valeur est fausse si elle est à X ou à Z.</li>
 * </ul>
 *
 * <p>Tout est mesuré en transistors discrets : une gravure fine ne doit pas compter pour du talent.
 *
 * <p>Un essai peut durer quelques secondes : à appeler sur un fil à part, qu'on peut interrompre.
 */
final class LogicBench {

    /** Portes d'un plan présenté : cinq fois l'UAL de référence. */
    static final int MAX_GATES = 4_096;
    /** Travail permis, en événements et évaluations de portes : environ 4 s à 18 ns l'unité. */
    static final long MAX_WORK = 200_000_000L;

    /** Graine de la mesure d'énergie : la même pour tous, sinon les énergies ne se compareraient pas. */
    private static final long ENERGY_SEED = 0x5EED_0001L;
    /** Opérations de la mesure d'énergie. */
    private static final int ENERGY_OPERATIONS = 1_024;
    private static final double S_PER_PS = 1.0e-12;
    /** Marge de la période d'horloge sur la plus courte possible : 1 %, et au moins 10 ps. */
    private static final int PERIOD_MARGIN_DIVIDER = 100;
    private static final long MIN_PERIOD_MARGIN_PS = 10;
    /** Écart entre un front et le changement des entrées, et entre la lecture des sorties et le front. */
    private static final long HOLD_PS = 1;

    private final LogicSpec spec;
    private final LogicDesign design;
    private final long seed;
    private final long maxWork;
    private long work;

    private LogicBench(LogicSpec spec, LogicDesign design, long seed, long maxWork) {
        this.spec = spec;
        LogicDesign discrete = design.placedOnly().withoutSilicon();
        this.design = discrete.withSheet(discrete.sheet().withClocksAsInputs());
        this.seed = seed;
        this.maxWork = maxWork;
    }

    /**
     * @param seed graine des essais aléatoires, choisie par le serveur
     * @throws ChallengeException                                            si le circuit rate le défi
     * @throws eu.teovidal.siliciumcraft.sim.schematic.ErcException si le plan est incorrect
     */
    static ChallengeVerdict.Passed run(LogicSpec spec, LogicDesign design, long seed, long maxWork) {
        return new LogicBench(spec, design, seed, maxWork).run();
    }

    private ChallengeVerdict.Passed run() {
        checkPorts();
        PartsList parts = PartsList.of(design);
        if (parts.discreteGates() > MAX_GATES) {
            throw new ChallengeException(ChallengeFailure.Rule.TOO_MANY_GATES,
                    parts.discreteGates() + " > " + MAX_GATES);
        }
        Netlist netlist = CompiledLogicBoard.compileDie(design).netlist();
        checkStructure(netlist);
        TimingReport timing = TimingAnalyzer.analyze(netlist);

        Map<Metric, Double> values = new EnumMap<>(Metric.class);
        values.put(Metric.PARTS, (double) parts.total());
        switch (spec.behaviour()) {
            case LogicSpec.Combinational combinational -> {
                checkEveryInput(netlist, combinational.function());
                double delayS = timing.minPeriodPs() * S_PER_PS;
                values.put(Metric.DELAY, delayS);
                values.put(Metric.ENERGY, operationEnergyJ(netlist, combinational.function())
                        + netlist.staticPowerW() * delayS);
            }
            case LogicSpec.Sequential sequential -> {
                long periodPs = timing.minPeriodPs()
                        + Math.max(MIN_PERIOD_MARGIN_PS, timing.minPeriodPs() / PERIOD_MARGIN_DIVIDER);
                play(netlist, sequential.judge().apply(seed), sequential.cycles(), periodPs);
                values.put(Metric.FREQUENCY, timing.maxFrequencyHz());
                values.put(Metric.ENERGY, play(netlist, sequential.judge().apply(ENERGY_SEED),
                        ENERGY_OPERATIONS, periodPs) + netlist.staticPowerW() * timing.minPeriodPs() * S_PER_PS);
            }
        }
        return new ChallengeVerdict.Passed(new Measures(values), CircuitSignature.of(netlist, spec.ports()));
    }

    // ---- Règles ---------------------------------------------------------------------

    private void checkPorts() {
        List<BoardPort> found = new ArrayList<>(BoardPort.of(design));
        List<String> missing = new ArrayList<>();
        for (ChallengePort port : spec.ports()) {
            if (!found.removeIf(port::matches)) {
                missing.add(port.label());
            }
        }
        if (!missing.isEmpty()) {
            throw new ChallengeException(ChallengeFailure.Rule.MISSING_PORTS, String.join(", ", missing));
        }
        List<String> extra = found.stream().filter(BoardPort::input).map(BoardPort::name).toList();
        if (!extra.isEmpty()) {
            throw new ChallengeException(ChallengeFailure.Rule.EXTRA_INPUTS, String.join(", ", extra));
        }
    }

    private void checkStructure(Netlist netlist) {
        if (spec.behaviour() instanceof LogicSpec.Combinational) {
            netlist.gates().stream().filter(gate -> gate.type().isMemory()).findFirst().ifPresent(gate -> {
                throw broken(ChallengeFailure.Rule.HAS_MEMORY, gate.name());
            });
        } else {
            checkClock(netlist);
        }
        for (DesignWarning warning : NetlistChecker.check(netlist)) {
            if (warning instanceof DesignWarning.CombinationalLoop loop) {
                throw broken(ChallengeFailure.Rule.LOOP, loop.gates().getFirst().name());
            }
        }
    }

    /** Une horloge passée par une porte arriverait en retard à certaines bascules : l'analyse des retards l'ignore. */
    private static void checkClock(Netlist netlist) {
        Wire clock = netlist.inputs().stream().filter(port -> port.name().equals(LogicSpec.CLOCK))
                .map(Port::wire).findFirst().orElseThrow();
        for (Gate gate : netlist.gates()) {
            if (gate.type().isMemory() && gate.type() != GateType.D_FLIP_FLOP) {
                throw broken(ChallengeFailure.Rule.LATCH, gate.name());
            }
            for (int pin = 0; pin < gate.inputs().size(); pin++) {
                boolean clockPin = gate.type() == GateType.D_FLIP_FLOP && pin == 1;
                if (gate.inputs().get(pin).equals(clock) != clockPin) {
                    throw broken(ChallengeFailure.Rule.CLOCK, gate.name());
                }
            }
            if (gate.output().equals(clock)) {
                throw broken(ChallengeFailure.Rule.CLOCK, gate.name());
            }
        }
    }

    private static ChallengeException broken(ChallengeFailure.Rule rule, String flatName) {
        return new ChallengeException(rule, PartPath.readable(flatName));
    }

    // ---- Circuit combinatoire ----------------------------------------------------------

    /**
     * Essaie toutes les combinaisons, en code de Gray : d'un essai au suivant un seul bit change, et la
     * simulation ne recalcule que ce qui en dépend.
     */
    private void checkEveryInput(Netlist netlist, LogicSpec.Function function) {
        LogicRig rig = new LogicRig(spec, netlist, work, maxWork);
        int bits = inputBits();
        int[] outputs = new int[rig.outputCount()];
        for (int i = 0; i < 1 << bits; i++) {
            int[] inputs = unpack(i ^ i >>> 1);
            int[] expected = function.apply(inputs);
            if (expected == null) {
                continue;
            }
            rig.apply(inputs);
            rig.settle();
            rig.read(outputs);
            if (differs(expected, outputs)) {
                throw rig.wrong(ChallengeFailure.WrongOutput.NO_CYCLE, inputs, expected);
            }
        }
        work = rig.work();
    }

    /** @return énergie moyenne de commutation d'une opération, sur une suite de calculs sans rapport entre eux */
    private double operationEnergyJ(Netlist netlist, LogicSpec.Function function) {
        LogicRig rig = new LogicRig(spec, netlist, work, maxWork);
        SplittableRandom random = new SplittableRandom(ENERGY_SEED);
        int done = -1; // le premier calcul part d'un circuit à X : il ne compte pas
        while (done < ENERGY_OPERATIONS) {
            int[] inputs = unpack(random.nextInt(1 << inputBits()));
            if (function.apply(inputs) == null) {
                continue;
            }
            rig.apply(inputs);
            rig.settle();
            if (++done == 0) {
                rig.simulator().resetStatistics();
            }
        }
        work = rig.work();
        return rig.simulator().switchingEnergyJ() / ENERGY_OPERATIONS;
    }

    private int inputBits() {
        return spec.ports().stream().filter(ChallengePort::input).mapToInt(ChallengePort::width).sum();
    }

    /** Répartit les bits d'un nombre entre les entrées, la première prenant ceux de poids faible. */
    private int[] unpack(int packed) {
        List<ChallengePort> inputs = spec.ports().stream().filter(ChallengePort::input).toList();
        int[] values = new int[inputs.size()];
        for (int i = 0; i < values.length; i++) {
            int width = inputs.get(i).width();
            values[i] = packed & (1 << width) - 1;
            packed >>>= width;
        }
        return values;
    }

    private static boolean differs(int[] expected, int[] outputs) {
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] != ChallengePort.FREE && expected[i] != outputs[i]) {
                return true;
            }
        }
        return false;
    }

    // ---- Circuit séquentiel --------------------------------------------------------------

    /**
     * Joue un essai à la fréquence maximale :
     * <pre>
     *   CLK      ──┐____┌────┐____┌──
     *   entrées    ═════╳═════════╳══   changent juste après le front
     *   lecture         ▲         ▲     juste avant le front suivant
     * </pre>
     *
     * @return l'énergie de commutation moyenne d'un cycle, en joules
     */
    private double play(Netlist netlist, LogicSpec.Judge judge, int cycles, long periodPs) {
        LogicRig rig = new LogicRig(spec, netlist, work, maxWork);
        EventSimulator simulator = rig.simulator();
        int[] outputs = new int[rig.outputCount()];
        simulator.setInput(LogicSpec.CLOCK, Signal.LOW);
        int[] atEdge = judge.nextInputs();
        rig.apply(atEdge);
        for (int cycle = 0; cycle < cycles; cycle++) {
            long edgePs = (cycle + 1) * periodPs;
            rig.runUntil(edgePs);
            simulator.setInput(LogicSpec.CLOCK, Signal.HIGH);
            rig.runUntil(edgePs + HOLD_PS);
            int[] next = judge.nextInputs();
            rig.apply(next);
            rig.runUntil(edgePs + periodPs / 2);
            simulator.setInput(LogicSpec.CLOCK, Signal.LOW);
            rig.runUntil(edgePs + periodPs - HOLD_PS);
            rig.read(outputs);
            Optional<int[]> expected = judge.judge(atEdge, outputs);
            if (expected.isPresent()) {
                throw rig.wrong(cycle, atEdge, expected.get());
            }
            if (cycle == 0) {
                simulator.resetStatistics(); // la sortie de l'état inconnu ne compte pas
            }
            atEdge = next;
        }
        work = rig.work();
        return simulator.switchingEnergyJ() / (cycles - 1);
    }
}
