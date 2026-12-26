package eu.teovidal.siliciumcraft.sim.board;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.LongSupplier;

import eu.teovidal.siliciumcraft.sim.analog.AdaptiveSolver;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.EvolvingComponent;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.NonConvergenceException;
import eu.teovidal.siliciumcraft.sim.analog.ReactiveComponent;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.SingularMatrixException;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.StressMonitor;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.schematic.Ambient;
import eu.teovidal.siliciumcraft.sim.schematic.BoardCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SensorParts;

/**
 * Carte analogique : le circuit du joueur, résolu avec un pas adaptatif.
 *
 * <ul>
 *   <li>Une broche de rang 0 convertit la redstone : V = niveau / 15 × VCC en entrée, niveau = arrondi
 *       de 15 × V / VCC en sortie. La redstone sert de convertisseur 4 bits.</li>
 *   <li>Une broche reliée à un bus vaut 0 V, VCC, ou VCC/2 si son niveau est indéterminé.</li>
 *   <li>Sur une carte à tubes ou audio, ce « VCC » des broches est remplacé par 5 V
 *       ({@link BoardSupply#signalV}) : aucune haute tension n'en sort. Une carte à tubes chauffe les
 *       filaments, dont la puissance s'ajoute à la sienne.</li>
 *   <li>Une broche de sortie de 8 bits est un convertisseur : code = ⌊256 · V / VCC⌋, de 0 à 255, une
 *       conversion par tick (20 échantillons par seconde). La redstone, au rang 0, lit la tension.</li>
 *   <li>Un capteur est une résistance, remplacée quand l'{@link Ambient ambiance} la fait varier de plus de
 *       {@value #SENSOR_STEP_PERCENT} %.</li>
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

    /** Tension d'un condensateur à partir de laquelle une carte reprise est considérée chargée, en volts. */
    private static final double CHARGED_V = 1.0;

    /* Buzzer : il sonne à partir de 2 V, et son signal retombe sous 1 V entre deux périodes. */
    private static final double BUZZ_ON_V = 2.0;
    private static final double BUZZ_OFF_V = 1.0;
    /** Ton d'un buzzer sous une tension continue, en hertz. */
    private static final double BUZZ_STEADY_HZ = 400.0;
    /** Fréquence du son « bit » du bloc musical à sa hauteur 1, en hertz. */
    private static final double BUZZ_REFERENCE_HZ = 370.0;
    /** Bornes de hauteur d'un son Minecraft. */
    private static final float MIN_PITCH = 0.5f;
    private static final float MAX_PITCH = 2.0f;
    /** Deux fronts plus rapprochés sont un rebond de contact, pas une période, en secondes. */
    private static final double MIN_PERIOD_S = 5.0e-4;
    /** Sans front depuis ce temps, la tension est considérée continue, en secondes simulées. */
    private static final double PERIOD_HOLD_S = 0.1;

    /** Variation de la résistance d'un capteur qui mérite un nouveau calcul, en pourcent : moins d'un code. */
    private static final int SENSOR_STEP_PERCENT = 1;
    private static final double SENSOR_STEP = SENSOR_STEP_PERCENT / 100.0;
    /** Nombre de codes d'un convertisseur 8 bits. */
    private static final int ADC_CODES = 1 << ComponentCatalog.ADC_BITS;
    /**
     * Marge ajoutée avant l'arrondi, en LSB. L'isolement d'un nœud à la masse (1 GΩ) tire une tension à peine sous
     * sa valeur : sans elle, un pont de deux résistances égales donnerait 127 au lieu de 128.
     */
    private static final double ADC_MARGIN_LSB = 0.01;

    private record InputPin(int index, Node node, BoardFace face, int rank) {
    }

    private record OutputPin(Node node, BoardFace face, int rank, int width) {
    }

    /** Ce qu'il faut retenir d'un buzzer pour mesurer la fréquence de son signal. */
    private static final class Buzzer {
        private final int index;
        private boolean high;
        private double edgeS = Double.NEGATIVE_INFINITY;
        private double periodS = Double.NaN;

        private Buzzer(int index) {
            this.index = index;
        }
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

    // ---- Sons ----
    private final int[] relays;
    /** Sens de chaque relais au dernier pas : il change, le contact claque. */
    private final boolean[] pulled;
    private final List<Buzzer> buzzers = new ArrayList<>();
    private final Set<BoardSound> sounds = new LinkedHashSet<>();

    /** Indices des capteurs dans le circuit. */
    private final int[] sensors;
    /** Ambiance à appliquer au prochain calcul ; {@code null} : les réglages d'aperçu des composants. */
    private Ambient ambient;
    private boolean ambientPending;

    /** Changé par le joueur pendant qu'un autre fil calcule. */
    private volatile long slowdown = 1;
    private double vccV;
    private double suppliedV;
    /** Carte reprise avec des condensateurs chargés : sa première mise sous tension n'est pas progressive. */
    private boolean charged;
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
        charged = solver.components().stream()
                .anyMatch(c -> c instanceof Capacitor capacitor && Math.abs(capacitor.voltageV()) > CHARGED_V);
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
                outputPins.add(new OutputPin(circuit.outputs().get(port.name()), slot.face(), slot.firstRank(),
                        port.width()));
            }
        }
        this.appliedV = new double[inputPins.size()];
        Arrays.fill(appliedV, Double.NaN);
        Arrays.fill(received, BusWord.NONE);
        Arrays.fill(driven, BusWord.NONE);
        solver.setHeaterVoltage(circuit.supply().heaterV(0.0)); // rien ne chauffe avant VCC

        this.relays = java.util.stream.IntStream.range(0, components.size())
                .filter(i -> i < circuit.origins().size() && components.get(i) instanceof Relay).toArray();
        this.sensors = java.util.stream.IntStream.range(0, circuit.origins().size())
                .filter(i -> SensorParts.isSensor(circuit.origins().get(i).kind())
                        && components.get(i) instanceof Resistor).toArray();
        this.pulled = new boolean[relays.length];
        for (int k = 0; k < relays.length; k++) {
            pulled[k] = ((Relay) components.get(relays[k])).pulled();
        }
        for (int i = 0; i < circuit.origins().size(); i++) {
            if (circuit.origins().get(i).kind().equals("buzzer")) {
                buzzers.add(new Buzzer(i));
            }
        }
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
    public boolean sensesLight() {
        return senses(SensorParts.LDR);
    }

    @Override
    public boolean sensesTemperature() {
        return senses(SensorParts.THERMISTOR);
    }

    private boolean senses(String kindId) {
        for (int index : sensors) {
            if (circuit.origins().get(index).kind().equals(kindId)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void setAmbient(Ambient newAmbient) {
        ambientPending |= sensors.length > 0 && !newAmbient.equals(ambient);
        ambient = newAmbient;
    }

    /**
     * Remplace les capteurs dont la résistance a assez changé ; une carte endormie ne se réveille que pour
     * cela. La comparaison porte sur la résistance en place : une dérive lente finit par compter.
     */
    private void applySensors() {
        if (!ambientPending) {
            return;
        }
        ambientPending = false;
        for (int index : sensors) {
            // Un capteur grillé n'est plus une résistance.
            if (solver.components().get(index) instanceof Resistor resistor) {
                double ohm = SensorParts.ohm(circuit.origins().get(index), ambient).orElseThrow();
                if (Math.abs(ohm - resistor.ohms()) > SENSOR_STEP * resistor.ohms()) {
                    solver.replace(index, new Resistor(resistor.a(), resistor.b(), ohm));
                    asleep = false;
                }
            }
        }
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
        double highV = circuit.supply().signalV(vccV);
        return switch (received[face].signal(pin.rank())) {
            case LOW -> 0.0;
            case HIGH -> highV;
            case X -> highV / 2.0;
            // Sur une broche bidirectionnelle, la carte pilote déjà ce conducteur elle-même.
            case Z -> pin.rank() == 0 && redstoneIn[face] != NO_REDSTONE && driven[face].signal(0) == Signal.Z
                    ? highV * redstoneIn[face] / MAX_REDSTONE : Double.NaN;
        };
    }

    private void applyInputs() {
        applySensors();
        if (vccV != suppliedV) {
            double fromV = charged ? vccV : suppliedV;
            suppliedV = vccV;
            charged = false;
            asleep = false; // même sans symbole VCC : les seuils de sortie en dépendent
            for (BoardCircuit.Rail rail : circuit.rails()) {
                solver.replace(rail.index(), circuit.supply().railSource(rail.node(), rail.negative(), fromV, vccV,
                        solver.timeS()));
            }
            solver.setHeaterVoltage(circuit.supply().heaterV(vccV));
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
            buzz(true);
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
            listen();
            if (removeBurnt()) {
                largestChange = Double.POSITIVE_INFINITY;
            }
        }
        asleep = !late && factor == 1 && largestChange < QUIET_CHANGE;
        if (result.solution() != null) {
            publish();
            buzz(false);
        }
        int spentUs = (int) Math.min(Integer.MAX_VALUE, (nanoClock.getAsLong() - startNs) / 1_000L + 1);
        return new BoardStep(Math.round(doneS * PS_PER_S), spentUs, late, largestChange > 0.0, null);
    }

    /** Ajoute l'énergie et l'échauffement d'une durée passée dans l'état de cette solution. */
    private void accumulate(Solution solution, double durationS) {
        stress.record(solver.components(), solution, durationS);
        for (BoardCircuit.Rail rail : circuit.rails()) {
            measuredJ += BoardSupply.railPowerW(solver.components().get(rail.index()), solution) * durationS;
        }
        for (int i = 0; i < appliedV.length; i++) {
            if (!Double.isNaN(appliedV[i])) {
                measuredJ += BoardCircuit.driverPowerW(appliedV[i], solution.voltage(inputPins.get(i).node()))
                        * durationS;
            }
        }
        measuredJ += heaterPowerW() * durationS;
        measuredS += durationS;
    }

    /** @return la puissance prise par les filaments, en watts : elle suit le carré de leur tension */
    private double heaterPowerW() {
        double ratio = circuit.supply().heaterV(vccV) / Triode.HEATER_NOMINAL_V;
        if (ratio == 0.0) {
            return 0.0;
        }
        int tubes = 0;
        for (Component component : solver.components()) {
            if (component instanceof Triode || component instanceof VacuumDiode) {
                tubes++;
            }
        }
        return tubes * BoardSupply.HEATER_W * ratio * ratio;
    }

    // ---- Sons -----------------------------------------------------------------------

    /** Après chaque pas : contacts qui claquent et fronts aux bornes des buzzers. */
    private void listen() {
        for (int k = 0; k < relays.length; k++) {
            // Un relais grillé n'est plus là.
            if (solver.components().get(relays[k]) instanceof Relay relay && relay.pulled() != pulled[k]) {
                pulled[k] = relay.pulled();
                sounds.add(new BoardSound(circuit.origins().get(relays[k]), BoardSound.Kind.CLICK, 1.0f));
            }
        }
        for (Buzzer buzzer : buzzers) {
            if (solver.components().get(buzzer.index) instanceof Resistor coil) {
                double volts = result.solution().voltage(coil.a()) - result.solution().voltage(coil.b());
                if (!buzzer.high && volts >= BUZZ_ON_V) {
                    buzzer.high = true;
                    double since = solver.timeS() - buzzer.edgeS;
                    if (since >= MIN_PERIOD_S) {
                        buzzer.periodS = since <= PERIOD_HOLD_S ? since : Double.NaN;
                        buzzer.edgeS = solver.timeS();
                    }
                } else if (buzzer.high && volts < BUZZ_OFF_V) {
                    buzzer.high = false;
                }
            }
        }
    }

    /**
     * Ajoute le son de chaque buzzer qui sonne à la fin de ce tick.
     *
     * @param still la carte dort : ses tensions sont continues
     */
    private void buzz(boolean still) {
        for (Buzzer buzzer : buzzers) {
            if (!(solver.components().get(buzzer.index) instanceof Resistor coil)) {
                continue;
            }
            boolean pulsed = !still && solver.timeS() - buzzer.edgeS <= PERIOD_HOLD_S
                    && !Double.isNaN(buzzer.periodS);
            double volts = result.solution().voltage(coil.a()) - result.solution().voltage(coil.b());
            if (pulsed || Math.abs(volts) >= BUZZ_ON_V) {
                double hertz = pulsed ? 1.0 / buzzer.periodS : BUZZ_STEADY_HZ;
                sounds.add(new BoardSound(circuit.origins().get(buzzer.index), BoardSound.Kind.BUZZ,
                        Math.clamp((float) (hertz / BUZZ_REFERENCE_HZ), MIN_PITCH, MAX_PITCH)));
            }
        }
    }

    /**
     * @return la chauffe du tube le plus froid, de 0 à 1 ({@link Triode#warmth}) ; vide s'il n'y a pas
     *         de tube
     */
    public OptionalDouble warmth() {
        return solver.components().stream()
                .flatMapToDouble(component -> switch (component) {
                    case Triode triode -> java.util.stream.DoubleStream.of(Triode.warmth(triode.heat()));
                    case VacuumDiode diode -> java.util.stream.DoubleStream.of(Triode.warmth(diode.heat()));
                    default -> java.util.stream.DoubleStream.empty();
                })
                .min();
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
        double highV = circuit.supply().signalV(vccV);
        Arrays.fill(driven, BusWord.NONE);
        int[] levels = new int[redstoneOut.length];
        for (OutputPin pin : outputPins) {
            int face = pin.face().ordinal();
            if (vccV < OFF_V) {
                continue;
            }
            double ratio = result.solution().voltage(pin.node()) / highV;
            if (pin.width() == 1) {
                driven[face] = driven[face].drive(pin.rank(), ratio <= BUS_LOW ? Signal.LOW
                        : ratio >= BUS_HIGH ? Signal.HIGH : Signal.X);
            } else {
                int code = adcCode(ratio);
                for (int bit = 0; bit < pin.width(); bit++) {
                    driven[face] = driven[face].drive(pin.rank() + bit,
                            (code >>> bit & 1) != 0 ? Signal.HIGH : Signal.LOW);
                }
            }
            if (pin.rank() == 0) {
                double level = Math.clamp(ratio * MAX_REDSTONE, 0.0, MAX_REDSTONE);
                levels[face] = Math.abs(level - redstoneOut[face]) <= REDSTONE_HYSTERESIS
                        ? redstoneOut[face] : (int) Math.round(level);
            }
        }
        System.arraycopy(levels, 0, redstoneOut, 0, levels.length);
    }

    /**
     * @param ratio tension mesurée divisée par la référence (la tension logique de la carte)
     * @return ⌊256 · ratio⌋, borné de 0 à 255, à {@link #ADC_MARGIN_LSB} près
     */
    private static int adcCode(double ratio) {
        return (int) Math.clamp(Math.floor(ADC_CODES * ratio + ADC_MARGIN_LSB), 0.0, ADC_CODES - 1.0);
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
     * Sons à jouer depuis le dernier appel, sans doublon. Un relais claque quand son armature change de
     * sens ; un buzzer alimenté sonne à la fréquence de son signal.
     *
     * @return les sons, dans l'ordre où ils se sont produits
     */
    public List<BoardSound> takeSounds() {
        List<BoardSound> heard = List.copyOf(sounds);
        sounds.clear();
        return heard;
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
