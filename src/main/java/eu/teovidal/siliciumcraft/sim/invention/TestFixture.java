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

    /** Tensions appliquées aux entrées à 0 et à 1, en volts. */
    record InputLevels(double lowV, double highV) {
    }

    /** Sens d'une résistance de tirage. */
    enum Pull { UP, DOWN }

    /** Tirage très faible : il ne déplace qu'une sortie déconnectée. */
    private static final double PULL_OHM = 1.0e6;

    /** Durée d'observation après un changement d'entrées, en secondes : tout doit être stable. */
    static final double SETTLE_S = 1.0;
    /** Premier pas d'un essai transitoire, en secondes, court devant toute commutation. */
    private static final double FIRST_STEP_S = 1.0e-12;
    /** Le pas est réduit si une tension change plus que la 1re valeur, allongé sous la 2de (V). */
    private static final double LARGE_CHANGE_V = 0.2;
    private static final double SMALL_CHANGE_V = 0.05;
    private static final double STEP_DECREASE = 0.5;
    private static final double STEP_INCREASE = 1.5;
    /** Un pas ne dépasse jamais cette fraction (sans unité) du temps déjà écoulé. */
    private static final double MAX_STEP_REL = 0.25;
    /** La sortie est stabilisée quand elle reste à moins de 1 mV de sa valeur finale. */
    private static final double SETTLED_V = 1.0e-3;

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

    /** Entrées à 0 V et à VCC. */
    InputLevels nominalLevels() {
        return new InputLevels(0.0, family.supplyV());
    }

    /**
     * Point de repos du circuit pour une combinaison d'entrées. En continu, un condensateur
     * est un circuit ouvert : on l'enlève.
     */
    Measurement measure(int row, InputLevels levels, OutputLoad load) {
        Circuit circuit = new Circuit();
        Wiring wiring = wire(circuit, row, levels, load);
        return new Measurement(MnaSolver.solveDc(circuit), wiring, gate.output());
    }

    /** Mesure aux niveaux nominaux, sans charge. */
    Measurement measure(int row) {
        return measure(row, nominalLevels(), OutputLoad.NONE);
    }

    /**
     * Applique les entrées {@code row} à t = 0 et observe la suite. Le pas de temps s'adapte :
     * fin pendant les commutations, il s'allonge quand plus rien ne bouge. Une seule méthode
     * convient donc à une porte CMOS (nanosecondes) et à un montage chargé de gros condensateurs.
     *
     * @param before    état juste avant le changement ; {@code null} : condensateurs vides
     * @param durationS durée d'observation, en secondes
     */
    Response respond(Solution before, int row, InputLevels levels, OutputLoad load, double durationS) {
        Circuit circuit = new Circuit();
        Wiring wiring = wire(circuit, row, levels, load);
        for (Capacitor capacitor : capacitors) {
            circuit.add(new Capacitor(capacitor.a(), capacitor.b(), capacitor.farads(),
                    before == null ? 0.0 : across(capacitor, before)));
        }

        TransientSolver solver = new TransientSolver(circuit, FIRST_STEP_S);
        List<Sample> samples = new ArrayList<>();
        Solution previous = before;
        double stepS = FIRST_STEP_S;
        while (durationS - solver.timeS() > durationS * 1.0e-12) { // marge d'arrondi
            double startS = solver.timeS();
            solver.setTimeStepS(Math.min(stepS, durationS - startS));
            Measurement now = new Measurement(solver.step(), wiring, gate.output());
            samples.add(new Sample(startS, solver.timeS(), now));

            double changeV = largestChangeV(previous, now.solution());
            if (changeV > LARGE_CHANGE_V) {
                stepS *= STEP_DECREASE;
            } else if (changeV < SMALL_CHANGE_V) {
                stepS *= STEP_INCREASE;
            }
            stepS = Math.clamp(stepS, FIRST_STEP_S,
                    Math.max(FIRST_STEP_S, MAX_STEP_REL * solver.timeS()));
            previous = now.solution();
        }
        double startV = before == null ? 0.0 : before.voltage(gate.output());
        return summarize(samples, startV);
    }

    /** Réponse à un changement complet : on attend que tout soit stable. */
    Response settle(Solution before, int row) {
        return respond(before, row, nominalLevels(), OutputLoad.NONE, SETTLE_S);
    }

    private static double across(Capacitor capacitor, Solution solution) {
        return solution.voltage(capacitor.a()) - solution.voltage(capacitor.b());
    }

    /** Plus grande variation de tension d'un condensateur : ce sont eux qui portent l'état. */
    private double largestChangeV(Solution previous, Solution now) {
        double largestV = 0.0;
        for (Capacitor capacitor : capacitors) {
            double beforeV = previous == null ? 0.0 : across(capacitor, previous);
            largestV = Math.max(largestV, Math.abs(across(capacitor, now) - beforeV));
        }
        return largestV;
    }

    private Response summarize(List<Sample> samples, double startV) {
        Measurement end = samples.getLast().measurement();
        double halfV = family.supplyV() / 2.0;
        double crossingS = 0.0;
        double settledS = 0.0;
        double previousV = startV;
        for (Sample sample : samples) {
            double outputV = sample.measurement().outputV();
            if (previousV < halfV != outputV < halfV) {
                // Passage à 50 % entre deux pas : interpolation linéaire.
                double fraction = (halfV - previousV) / (outputV - previousV);
                crossingS = sample.startS() + fraction * (sample.endS() - sample.startS());
            }
            if (Math.abs(outputV - end.outputV()) > SETTLED_V) {
                settledS = sample.endS();
            }
            previousV = outputV;
        }

        // Énergie prise en plus de la consommation au repos, jusqu'à la stabilisation. Au-delà, on
        // n'intégrerait que des arrondis, et pendant une seconde entière.
        double energyJ = 0.0;
        for (Sample sample : samples) {
            if (sample.startS() <= settledS) {
                energyJ += family.supplyV() * (sample.measurement().supplyA() - end.supplyA())
                        * (sample.endS() - sample.startS());
            }
        }
        return new Response(end, crossingS, energyJ);
    }

    /** Recopie le circuit du joueur, puis branche l'alimentation, les entrées et la charge. */
    private Wiring wire(Circuit circuit, int row, InputLevels levels, OutputLoad load) {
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
                    new VoltageSource(gate.inputs().get(i), Node.GROUND,
                            high ? levels.highV() : levels.lowV())));
        }
        if (load.pull() == Pull.UP) {
            circuit.add(new Resistor(gate.supply(), gate.output(), PULL_OHM));
        } else if (load.pull() == Pull.DOWN) {
            circuit.add(new Resistor(gate.output(), Node.GROUND, PULL_OHM));
        }
        circuit.add(new CurrentSource(gate.output(), Node.GROUND, load.loadA()));
        return new Wiring(supply, inputs);
    }

    /** Les générateurs ajoutés par le support, pour relire leurs courants. */
    private record Wiring(VoltageSource supply, List<VoltageSource> inputs) {
    }

    /** Tensions et courants à un instant. */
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

    /** Un pas de temps, de {@code startS} à {@code endS}, et la mesure à sa fin. */
    private record Sample(double startS, double endS, Measurement measurement) {
    }

    /**
     * Réponse du circuit à un changement d'entrées.
     *
     * @param end       mesure à la fin de l'observation
     * @param crossingS dernier passage de la sortie à 50 % de VCC, en secondes (0 s'il n'y en a pas)
     * @param energyJ   énergie prise à l'alimentation en plus de la consommation au repos, en joules
     */
    record Response(Measurement end, double crossingS, double energyJ) {
    }
}
