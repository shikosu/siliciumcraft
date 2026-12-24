package eu.teovidal.siliciumcraft.sim.invention;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import eu.teovidal.siliciumcraft.sim.analog.Bjt;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Circuit;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.Diode;
import eu.teovidal.siliciumcraft.sim.analog.Inductor;
import eu.teovidal.siliciumcraft.sim.analog.Jfet;
import eu.teovidal.siliciumcraft.sim.analog.MnaSolver;
import eu.teovidal.siliciumcraft.sim.analog.LinearRegulator;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.OpAmp;
import eu.teovidal.siliciumcraft.sim.analog.Ota;
import eu.teovidal.siliciumcraft.sim.analog.RailSource;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.Stress;
import eu.teovidal.siliciumcraft.sim.analog.Transformer;
import eu.teovidal.siliciumcraft.sim.analog.TransientSolver;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Zener;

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
    /**
     * Plafonds de pas, pour une réponse et pour tout l'essai. Une porte saine en demande quelques
     * centaines par réponse, car le pas s'allonge dès que tout se calme ; un oscillateur, des
     * milliards. Sans plafond, il occuperait le serveur sans fin.
     */
    static final int MAX_RESPONSE_STEPS = 10_000;
    static final int MAX_TOTAL_STEPS = 400_000;
    /** Résistance de fuite d'une jonction bloquée, en ohms : l'inverse du G_min des modèles, 1 nS. */
    private static final double LEAKAGE_OHM = 1.0e9;
    /** Nombre de constantes de temps après lequel une charge a disparu (sans unité). */
    private static final double DISCHARGED_TAUS = 10.0;
    /** La sortie est stabilisée quand elle reste à moins de 1 mV de sa valeur finale. */
    private static final double SETTLED_V = 1.0e-3;

    private final GateUnderTest gate;
    private final LogicFamily family;
    private final List<Component> staticParts = new ArrayList<>();
    /** Limites des {@link #staticParts}, dans le même ordre. */
    private final List<Ratings> staticRatings = new ArrayList<>();
    /** Repères des {@link #staticParts}, dans le même ordre. */
    private final List<String> staticRefs = new ArrayList<>();
    private final List<Capacitor> capacitors = new ArrayList<>();
    private int totalSteps;

    TestFixture(GateUnderTest gate, LogicFamily family) {
        this.gate = gate;
        this.family = family;
        List<Component> components = gate.circuit().components();
        for (int i = 0; i < components.size(); i++) {
            switch (components.get(i)) {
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
                case Zener zener -> staticParts.add(zener);
                case VoltageSource source -> throw unsupported(i);
                case CurrentSource source -> throw unsupported(i);
                case RailSource rail -> throw unsupported(i);
                case Inductor inductor -> throw unsupported(i);
                case Transformer transformer -> throw unsupported(i);
                // Ni relais, ni tubes, ni circuits intégrés : le banc n'invente que des portes à transistors. Ni
                // JFET : aucune famille logique n'en utilise, et la chaîne du silicium n'en grave pas.
                case Jfet jfet -> throw notATransistor(i);
                case LinearRegulator regulator -> throw notATransistor(i);
                case OpAmp amplifier -> throw notATransistor(i);
                case Ota amplifier -> throw notATransistor(i);
                case Relay relay -> throw notATransistor(i);
                case Triode triode -> throw notATransistor(i);
                case VacuumDiode diode -> throw notATransistor(i);
            }
            if (staticRatings.size() < staticParts.size()) {
                staticRatings.add(gate.ratings().get(i));
                staticRefs.add(gate.refs().get(i));
            }
        }
        // Charge normalisée : la sortie pilote une entrée de la même porte.
        capacitors.add(new Capacitor(gate.output(), Node.GROUND, inputLoadF()));
    }

    private RejectedException unsupported(int index) {
        return new RejectedException(InventionReport.Reason.UNSUPPORTED_COMPONENT, gate.refs().get(index));
    }

    private RejectedException notATransistor(int index) {
        return new RejectedException(InventionReport.Reason.TRANSISTORS_REQUIRED, gate.refs().get(index));
    }

    private void addInputCapacitance(Node node) {
        if (!node.isGround()) {
            capacitors.add(new Capacitor(node, Node.GROUND, InventionBench.INPUT_CAPACITANCE_F));
        }
    }

    /**
     * Capacité de l'entrée la plus chargée : 5 pF par grille ou base reliée, plus les condensateurs
     * du joueur vers un rail (masse ou VCC), et au moins 5 pF. Un condensateur vers un nœud interne,
     * comme celui qui accélère une base, n'est pas compté.
     */
    private double inputLoadF() {
        double largestF = InventionBench.INPUT_CAPACITANCE_F;
        for (Node input : gate.inputs()) {
            double sumF = 0.0;
            for (Capacitor capacitor : capacitors) {
                if (capacitor.a().equals(input) && isRail(capacitor.b())
                        || capacitor.b().equals(input) && isRail(capacitor.a())) {
                    sumF += capacitor.farads();
                }
            }
            largestF = Math.max(largestF, sumF);
        }
        return largestF;
    }

    private boolean isRail(Node node) {
        return node.isGround() || node.equals(gate.supply());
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

    /** Refuse un circuit dont un composant grillerait si cet état durait. */
    void requireSurvival(Measurement steady) {
        for (int i = 0; i < staticParts.size(); i++) {
            Stress stress = staticParts.get(i).stress(steady.solution());
            if (staticRatings.get(i).isDestroyedBy(stress)) {
                Ratings.Excess excess = staticRatings.get(i).worst(stress);
                String unit = excess.quantity().unit();
                throw new RejectedException(InventionReport.Reason.COMPONENT_BURNT,
                        Double.toString(excess.value()), Double.toString(excess.limit()), unit,
                        staticRefs.get(i));
            }
        }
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
     * @throws UnstableException si le circuit oscille
     */
    Response respond(Measurement before, int row, InputLevels levels, OutputLoad load, double durationS) {
        Circuit circuit = new Circuit();
        Wiring wiring = wire(circuit, row, levels, load);
        for (Capacitor capacitor : capacitors) {
            circuit.add(new Capacitor(capacitor.a(), capacitor.b(), capacitor.farads(),
                    before == null ? 0.0 : across(capacitor, before.solution())));
        }

        TransientSolver solver = new TransientSolver(circuit, FIRST_STEP_S);
        List<Sample> samples = new ArrayList<>();
        Solution previous = before == null ? null : before.solution();
        Measurement end = null;
        double stepS = FIRST_STEP_S;
        while (durationS - solver.timeS() > durationS * 1.0e-12) { // marge d'arrondi
            countStep(samples.size());
            double startS = solver.timeS();
            solver.setTimeStepS(Math.min(stepS, durationS - startS));
            Measurement now = new Measurement(solver.step(), wiring, gate.output());
            samples.add(new Sample(startS, solver.timeS(), now.outputV(), now.supplyA()));

            double changeV = largestChangeV(previous, now.solution());
            if (changeV > LARGE_CHANGE_V) {
                stepS *= STEP_DECREASE;
            } else if (changeV < SMALL_CHANGE_V) {
                stepS *= STEP_INCREASE;
            }
            stepS = Math.clamp(stepS, FIRST_STEP_S,
                    Math.max(FIRST_STEP_S, MAX_STEP_REL * solver.timeS()));
            previous = now.solution();
            end = now;
        }
        return summarize(samples, before, end);
    }

    /** Refuse un circuit qui n'en finit pas, et s'arrête si le serveur ferme. */
    private void countStep(int responseSteps) {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Essai interrompu");
        }
        if (responseSteps >= MAX_RESPONSE_STEPS) {
            throw new UnstableException();
        }
        if (++totalSteps > MAX_TOTAL_STEPS) {
            throw new RejectedException(InventionReport.Reason.TRIAL_TOO_LONG);
        }
    }

    /** @return le nombre de pas calculés depuis le début de l'essai (pour les tests) */
    int totalSteps() {
        return totalSteps;
    }

    /** @return la durée après laquelle toute charge isolée a fui, en secondes */
    double leakageS() {
        double totalF = capacitors.stream().mapToDouble(Capacitor::farads).sum();
        return Math.max(SETTLE_S, DISCHARGED_TAUS * LEAKAGE_OHM * totalF);
    }

    /** Réponse à un changement complet : on attend que tout soit stable. */
    Response settle(Measurement before, int row) {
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

    private Response summarize(List<Sample> samples, Measurement before, Measurement end) {
        double startV = before == null ? 0.0 : before.outputV();
        double endV = end.outputV();
        // Mi-course de cette sortie, et non VCC/2 : un 1 TTL peut valoir moins de 2,5 V.
        double halfV = (startV + endV) / 2.0;
        double crossingS = 0.0;
        double settledS = 0.0;
        double previousV = startV;
        for (Sample sample : samples) {
            double outputV = sample.outputV();
            if (previousV < halfV != outputV < halfV) {
                // Passage à 50 % entre deux pas : interpolation linéaire.
                double fraction = (halfV - previousV) / (outputV - previousV);
                crossingS = sample.startS() + fraction * (sample.endS() - sample.startS());
            }
            if (Math.abs(outputV - endV) > SETTLED_V) {
                settledS = sample.endS();
            }
            previousV = outputV;
        }

        // Énergie prise en plus de la consommation au repos : l'ancienne jusqu'à la bascule, la
        // nouvelle ensuite, comme les voit le simulateur logique, qui bascule après t_pd. On s'arrête
        // à la stabilisation : au-delà, on n'intégrerait que des arrondis.
        double restBeforeA = before == null ? 0.0 : before.supplyA();
        double energyJ = 0.0;
        for (Sample sample : samples) {
            if (sample.startS() <= settledS) {
                double beforeS = Math.clamp(crossingS - sample.startS(), 0.0, sample.endS() - sample.startS());
                double afterS = sample.endS() - sample.startS() - beforeS;
                energyJ += family.supplyV() * ((sample.supplyA() - restBeforeA) * beforeS
                        + (sample.supplyA() - end.supplyA()) * afterS);
            }
        }
        return new Response(end, crossingS, energyJ, capacitorLossJ(before, end));
    }

    /**
     * Énergie perdue à charger et décharger les condensateurs, quel que soit le chemin du courant :
     * la somme des ½·C·ΔV². Ceux qui relient une entrée à un rail sont payés par la porte qui pilote
     * cette entrée, dont ils sont la charge.
     */
    private double capacitorLossJ(Measurement before, Measurement end) {
        double lossJ = 0.0;
        for (Capacitor capacitor : capacitors) {
            boolean onInput = gate.inputs().contains(capacitor.a()) && isRail(capacitor.b())
                    || gate.inputs().contains(capacitor.b()) && isRail(capacitor.a());
            if (!onInput) {
                double changeV = across(capacitor, end.solution())
                        - (before == null ? 0.0 : across(capacitor, before.solution()));
                lossJ += 0.5 * capacitor.farads() * changeV * changeV;
            }
        }
        return lossJ;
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

    /** Un pas de temps, de {@code startS} à {@code endS}, et la sortie et l'alimentation à sa fin. */
    private record Sample(double startS, double endS, double outputV, double supplyA) {
    }

    /**
     * Réponse du circuit à un changement d'entrées.
     *
     * @param end       mesure à la fin de l'observation
     * @param crossingS dernier passage de la sortie à mi-course, en secondes (0 s'il n'y en a pas)
     * @param energyJ   énergie prise à l'alimentation en plus de la consommation au repos, en joules
     *                  (peut être négative)
     * @param lossJ     énergie perdue dans les condensateurs, en joules
     */
    record Response(Measurement end, double crossingS, double energyJ, double lossJ) {

        /**
         * Énergie moyenne d'une commutation. Le bilan de l'alimentation suppose que tout le circuit
         * bascule avec sa sortie : il est faux, et parfois négatif, si des étages internes consomment
         * au repos et commutent plus tôt. Les pertes des condensateurs servent donc de minimum. On ne
         * les compare qu'en moyenne : une montée prend C·V² à l'alimentation et une descente rien,
         * alors que chacune perd ½·C·V².
         */
        static double meanEnergyJ(List<Response> switchings) {
            double suppliedJ = switchings.stream().mapToDouble(Response::energyJ).average().orElse(0.0);
            double lostJ = switchings.stream().mapToDouble(Response::lossJ).average().orElse(0.0);
            return Math.max(suppliedJ, lostJ);
        }
    }
}
