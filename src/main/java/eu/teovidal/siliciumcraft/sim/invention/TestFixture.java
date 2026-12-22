package eu.teovidal.siliciumcraft.sim.invention;

import java.util.ArrayList;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.analog.Bjt;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.Diode;
import eu.teovidal.siliciumcraft.sim.analog.Inductor;
import eu.teovidal.siliciumcraft.sim.analog.MnaSolver;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.TransientSolver;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;

/**
 * Support de test : entoure le circuit du joueur de tout ce dont il a besoin pour
 * fonctionner (alimentation, générateurs sur les entrées, charge en sortie), comme une
 * plaque d'essai autour d'une puce.
 *
 * <p>Nos modèles de transistors n'ont pas de capacité interne : un circuit commuterait en un
 * temps nul. Le support ajoute donc {@link InventionBench#INPUT_CAPACITANCE_F} sur chaque grille et chaque
 * base.
 */
final class TestFixture {

    /**
     * Charge posée sur la sortie pendant un essai.
     *
     * @param pull       résistance de tirage, ou {@code null} s'il n'y en a pas
     * @param loadA      courant prélevé sur la sortie (négatif : injecté), en ampères
     */
    record OutputLoad(Pull pull, double loadA) {
        static final OutputLoad NONE = new OutputLoad(null, 0.0);
    }

    /** Sens d'une résistance de tirage. */
    enum Pull { UP, DOWN }

    /** Tirage très faible : il ne déplace qu'une sortie déconnectée. */
    private static final double PULL_OHM = 1.0e6;

    private final GateUnderTest gate;
    private final LogicFamily family;
    private final List<Component> staticParts = new ArrayList<>();
    private final List<Capacitor> capacitors = new ArrayList<>();

    TestFixture(GateUnderTest gate, LogicFamily family) {
        this.gate = gate;
        this.family = family;
        for (Component component : gate.circuit().components()) {
            switch (component) {
                case Capacitor capacitor -> capacitors.add(capacitor);
                case Mosfet mosfet -> {
                    staticParts.add(mosfet);
                    addInputCapacitance(mosfet.gate());
                }
                case Bjt bjt -> {
                    staticParts.add(bjt);
                    addInputCapacitance(bjt.base());
                }
                case Resistor resistor -> staticParts.add(resistor);
                case Diode diode -> staticParts.add(diode);
                case VoltageSource source -> throw unsupported("une source de tension");
                case CurrentSource source -> throw unsupported("une source de courant");
                case Inductor inductor -> throw unsupported("une bobine");
            }
        }
        // Charge normalisée : la sortie pilote une entrée de la même porte.
        capacitors.add(new Capacitor(gate.output(), Node.GROUND, inputLoadF()));
    }

    private static RejectedException unsupported(String what) {
        return new RejectedException(InventionReport.Reason.UNSUPPORTED_COMPONENT,
                "Le circuit contient " + what + " : le banc fournit déjà l'alimentation et les"
                        + " signaux, et ne teste que résistances, condensateurs, diodes et transistors.");
    }

    private void addInputCapacitance(Node node) {
        if (!node.isGround()) {
            capacitors.add(new Capacitor(node, Node.GROUND, InventionBench.INPUT_CAPACITANCE_F));
        }
    }

    /** Capacité de l'entrée la plus chargée : 5 pF par grille ou base reliée, au moins 5 pF. */
    private double inputLoadF() {
        double largestF = InventionBench.INPUT_CAPACITANCE_F;
        for (Node input : gate.inputs()) {
            double sumF = 0.0;
            for (Capacitor capacitor : capacitors) {
                if (capacitor.a().equals(input)) {
                    sumF += capacitor.farads();
                }
            }
            largestF = Math.max(largestF, sumF);
        }
        return largestF;
    }

    /**
     * Point de repos du circuit pour une combinaison d'entrées. En continu, un condensateur
     * est un circuit ouvert : on l'enlève.
     *
     * @param lowV  tension d'une entrée à 0, en volts
     * @param highV tension d'une entrée à 1, en volts
     */
    Measurement measure(int row, double lowV, double highV, OutputLoad load) {
        Circuit circuit = new Circuit();
        Wiring wiring = wire(circuit, row, lowV, highV);
        if (load.pull() == Pull.UP) {
            circuit.add(new Resistor(gate.supply(), gate.output(), PULL_OHM));
        } else if (load.pull() == Pull.DOWN) {
            circuit.add(new Resistor(gate.output(), Node.GROUND, PULL_OHM));
        }
        circuit.add(new CurrentSource(gate.output(), Node.GROUND, load.loadA()));
        return new Measurement(MnaSolver.solveDc(circuit), wiring, gate.output());
    }

    /** Mesure aux niveaux nominaux (0 V et VCC), sans charge. */
    Measurement measure(int row) {
        return measure(row, 0.0, family.supplyV(), OutputLoad.NONE);
    }

    /**
     * Prépare un essai transitoire : le circuit est au repos avec les entrées {@code fromRow},
     * et elles passent à {@code toRow} à t = 0.
     */
    Transition transition(int fromRow, int toRow, double timeStepS) {
        Solution rest = measure(fromRow).solution();
        Circuit circuit = new Circuit();
        Wiring wiring = wire(circuit, toRow, 0.0, family.supplyV());
        for (Capacitor capacitor : capacitors) {
            circuit.add(new Capacitor(capacitor.a(), capacitor.b(), capacitor.farads(),
                    rest.voltage(capacitor.a()) - rest.voltage(capacitor.b())));
        }
        return new Transition(new TransientSolver(circuit, timeStepS), wiring, gate.output());
    }

    /** Recopie le circuit du joueur et branche l'alimentation et les générateurs d'entrée. */
    private Wiring wire(Circuit circuit, int row, double lowV, double highV) {
        while (circuit.nodeCount() < gate.circuit().nodeCount()) {
            circuit.addNode();
        }
        for (Component part : staticParts) {
            circuit.add(part);
        }
        VoltageSource supply =
                circuit.add(new VoltageSource(gate.supply(), Node.GROUND, family.supplyV()));
        List<VoltageSource> inputs = new ArrayList<>();
        for (int i = 0; i < gate.inputs().size(); i++) {
            boolean high = (row >> i & 1) != 0;
            inputs.add(circuit.add(
                    new VoltageSource(gate.inputs().get(i), Node.GROUND, high ? highV : lowV)));
        }
        return new Wiring(supply, inputs);
    }

    /** Les générateurs ajoutés par le support, pour relire leurs courants. */
    private record Wiring(VoltageSource supply, List<VoltageSource> inputs) {
    }

    /** Résultat d'un essai continu. */
    record Measurement(Solution solution, Wiring wiring, Node output) {

        double outputV() {
            return solution.voltage(output);
        }

        /** @return le courant fourni par l'alimentation, en ampères */
        double supplyA() {
            return -solution.current(wiring.supply()); // compté entrant par la borne +
        }

        /** @return le courant qui entre dans la porte par l'entrée {@code i}, en ampères */
        double inputA(int i) {
            return -solution.current(wiring.inputs().get(i));
        }
    }

    /** Essai transitoire en cours. */
    record Transition(TransientSolver solver, Wiring wiring, Node output) {

        Measurement step() {
            return new Measurement(solver.step(), wiring, output);
        }

        double timeS() {
            return solver.timeS();
        }
    }
}
