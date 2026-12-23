package eu.teovidal.siliciumcraft.sim.schematic;

import static eu.teovidal.siliciumcraft.sim.sheet.Stroke.line;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import eu.teovidal.siliciumcraft.sim.analog.Bjt;
import eu.teovidal.siliciumcraft.sim.analog.BjtModel;
import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.CurrentSource;
import eu.teovidal.siliciumcraft.sim.analog.Diode;
import eu.teovidal.siliciumcraft.sim.analog.Inductor;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.MosfetModel;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.SimModel;
import eu.teovidal.siliciumcraft.sim.sheet.Stroke;

/**
 * Liste des composants de l'éditeur électronique, dans l'ordre de la palette.
 *
 * <p>Les transistors et la diode ont un modèle figé : le joueur choisit son composant, pas les
 * constantes physiques du silicium.
 */
public final class ComponentCatalog {

    /** Diode 1N4148 : I_S et n du modèle « standard.dio » livré avec LTspice. */
    private static final double DIODE_SATURATION_A = 2.52e-9;
    private static final double DIODE_EMISSION = 1.752;

    /** MOSFET de jeu : V_th = 1 V, donc utilisables sous 5 V. Le canal P conduit deux fois moins. */
    private static final MosfetModel NMOS =
            new MosfetModel(MosfetModel.Channel.N, 1.0, 2.0e-3, 0.02);
    private static final MosfetModel PMOS =
            new MosfetModel(MosfetModel.Channel.P, 1.0, 1.0e-3, 0.02);

    /** Petits transistors bipolaires de jeu : I_S = 1e-14 A, gain direct 100, gain inverse 2. */
    private static final BjtModel NPN = new BjtModel(BjtModel.Polarity.NPN, 1.0e-14, 100.0, 2.0);
    private static final BjtModel PNP = new BjtModel(BjtModel.Polarity.PNP, 1.0e-14, 100.0, 2.0);

    /** Interrupteur : 10 mΩ fermé, 1 GΩ ouvert. */
    private static final double SWITCH_CLOSED_OHM = 1.0e-2;
    private static final double SWITCH_OPEN_OHM = 1.0e9;

    /*
     * Limites. Une ligne sans fiche technique est un choix de jeu. La chaleur monte plus vite que
     * dans la réalité pour un petit boîtier (environ une minute) : on n'attend pas aussi longtemps.
     */
    private static final double UNLIMITED = Double.POSITIVE_INFINITY;
    /** Boîtier de quelques millimètres : constante de temps thermique, en secondes (choix de jeu). */
    private static final double SMALL_CASE_S = 5.0;
    /**
     * Résistance à couche carbone 1/4 W, 250 V (Yageo CFR-25). Elle doit tenir 5 s sous 2,5 fois sa
     * tension nominale, donc 6,25 fois sa puissance : 6,25 × (1 − exp(−5/τ)) < 2 impose τ > 13 s.
     */
    private static final Ratings RESISTOR_RATINGS =
            new Ratings(0.25, UNLIMITED, 250.0, UNLIMITED, 14.0);
    /**
     * Résistance série d'un condensateur (ESR) ou du fil d'une bobine, en ohms : ordre de grandeur d'un
     * condensateur céramique. Négligeable devant les résistances d'un montage.
     */
    private static final double REACTIVE_SERIES_OHM = 1.0e-2;
    /** Condensateur céramique courant : 50 V. */
    private static final Ratings CAPACITOR_RATINGS =
            new Ratings(UNLIMITED, UNLIMITED, 50.0, UNLIMITED, SMALL_CASE_S);
    /** Bobine : 1 A, au-delà son fil chauffe. */
    private static final Ratings INDUCTOR_RATINGS =
            new Ratings(UNLIMITED, 1.0, UNLIMITED, UNLIMITED, SMALL_CASE_S);
    /** Petit interrupteur à levier : 3 A, 250 V. */
    private static final Ratings SWITCH_RATINGS =
            new Ratings(UNLIMITED, 3.0, 250.0, UNLIMITED, SMALL_CASE_S);
    /** 1N4148 (Vishay, rév. 1.6, « Absolute maximum ratings ») : 500 mW, 300 mA, V_RRM = 100 V. */
    private static final Ratings DIODE_RATINGS =
            new Ratings(0.5, 0.3, 100.0, UNLIMITED, SMALL_CASE_S);
    /** 2N7000 (onsemi, « Maximum ratings ») : 350 mW, 200 mA, V_DSS = 60 V, V_GS = ±20 V. */
    private static final Ratings MOSFET_RATINGS = new Ratings(0.35, 0.2, 60.0, 20.0, SMALL_CASE_S);
    /** 2N3904 (onsemi, « Maximum ratings ») : 625 mW, 200 mA, V_CEO = 40 V, V_EBO = 6 V. */
    private static final Ratings BJT_RATINGS = new Ratings(0.625, 0.2, 40.0, 6.0, SMALL_CASE_S);

    /** Interrupteur : 1 = fermé, 0 = ouvert. */
    public static final ParamSpec CLOSED = ParamSpec.toggle("closed", false);
    /** Broche d'entrée : niveau logique appliqué dans l'aperçu. */
    public static final ParamSpec LEVEL = ParamSpec.toggle("level", false);
    /** Broche d'entrée : période du signal carré dans l'aperçu ; 0 = niveau fixe. */
    public static final ParamSpec CLOCK_PERIOD = new ParamSpec("period", "s", 0.0, 0.0, 100.0);

    private static final ParamSpec OHMS = new ParamSpec("ohms", "Ω", 1.0e3, 1.0e-3, 1.0e9);
    private static final ParamSpec FARADS = new ParamSpec("farads", "F", 1.0e-6, 1.0e-12, 1.0);
    private static final ParamSpec HENRYS = new ParamSpec("henrys", "H", 1.0e-3, 1.0e-9, 1.0e3);
    private static final ParamSpec VOLTS = new ParamSpec("volts", "V", 5.0, -1.0e3, 1.0e3);
    private static final ParamSpec AMPS = new ParamSpec("amps", "A", 1.0e-3, -100.0, 100.0);
    private static final ParamSpec OFFSET = new ParamSpec("offset", "V", 0.0, -1.0e3, 1.0e3);
    private static final ParamSpec AMPLITUDE = new ParamSpec("amplitude", "V", 5.0, 0.0, 1.0e3);
    private static final ParamSpec FREQUENCY = new ParamSpec("frequency", "Hz", 1.0e3, 1.0e-2, 1.0e9);
    private static final ParamSpec LOW = new ParamSpec("low", "V", 0.0, -1.0e3, 1.0e3);
    private static final ParamSpec HIGH = new ParamSpec("high", "V", 5.0, -1.0e3, 1.0e3);
    private static final ParamSpec DELAY = new ParamSpec("delay", "s", 0.0, 0.0, 100.0);
    private static final ParamSpec RISE = new ParamSpec("rise", "s", 1.0e-6, 1.0e-12, 100.0);
    private static final ParamSpec FALL = new ParamSpec("fall", "s", 1.0e-6, 1.0e-12, 100.0);
    private static final ParamSpec WIDTH = new ParamSpec("width", "s", 5.0e-4, 0.0, 100.0);
    private static final ParamSpec PERIOD = new ParamSpec("period", "s", 1.0e-3, 1.0e-12, 100.0);

    private static final Map<String, ComponentKind> KINDS = new LinkedHashMap<>();

    static {
        // ---- Broches de la porte et alimentation ----
        add(new ComponentKind("ground", "GND", Role.GROUND, List.of(new Pin("GND", 0, 0)), List.of(),
                fixed(line(0, 0, 0, 0.6), line(-0.8, 0.6, 0.8, 0.6), line(-0.5, 0.9, 0.5, 0.9),
                        line(-0.2, 1.2, 0.2, 1.2)), SimModel.NONE, Ratings.NONE));
        add(new ComponentKind("supply", "VCC", Role.SUPPLY, List.of(new Pin("VCC", 0, 0)), List.of(),
                fixed(line(0, 0, 0, -0.6), line(-0.6, -0.6, 0.6, -0.6),
                        new Stroke.Text(0, -1.1, "VCC")), SimModel.NONE, Ratings.NONE));
        add(new ComponentKind("input", "", Role.INPUT, List.of(new Pin("IN", 0, 0)),
                List.of(LEVEL, CLOCK_PERIOD),
                part -> List.of(line(0, 0, -0.6, -0.6, -2.2, -0.6, -2.2, 0.6, -0.6, 0.6, 0, 0),
                        new Stroke.Text(-1.3, 0, part.ref())), SimModel.NONE, Ratings.NONE));
        add(new ComponentKind("output", "", Role.OUTPUT, List.of(new Pin("OUT", 0, 0)), List.of(),
                part -> List.of(line(0, 0, 0.6, -0.6, 2.2, -0.6, 2.2, 0.6, 0.6, 0.6, 0, 0),
                        new Stroke.Text(1.3, 0, part.ref())), SimModel.NONE, Ratings.NONE));

        // ---- Composants passifs ----
        add(twoPins("resistor", "R", List.of(OHMS),
                fixed(line(-2, 0, -1.2, 0), line(-1.2, -0.4, 1.2, -0.4, 1.2, 0.4, -1.2, 0.4, -1.2, -0.4),
                        line(1.2, 0, 2, 0)),
                (part, pins) -> List.of(new Resistor(pins.get(0), pins.get(1), part.value(OHMS))),
                RESISTOR_RATINGS));
        add(twoPins("capacitor", "C", List.of(FARADS),
                fixed(line(-2, 0, -0.25, 0), line(-0.25, -0.8, -0.25, 0.8),
                        line(0.25, -0.8, 0.25, 0.8), line(0.25, 0, 2, 0)),
                (part, pins) -> List.of(new Capacitor(pins.get(0), pins.get(1), part.value(FARADS), 0.0,
                        REACTIVE_SERIES_OHM)),
                CAPACITOR_RATINGS));
        add(twoPins("inductor", "L", List.of(HENRYS),
                fixed(line(-2, 0, -1.2, 0), halfTurn(-0.9), halfTurn(-0.3), halfTurn(0.3),
                        halfTurn(0.9), line(1.2, 0, 2, 0)),
                (part, pins) -> List.of(new Inductor(pins.get(0), pins.get(1), part.value(HENRYS), 0.0,
                        REACTIVE_SERIES_OHM)),
                INDUCTOR_RATINGS));
        add(twoPins("switch", "S", List.of(CLOSED),
                part -> List.of(line(-2, 0, -0.8, 0), new Stroke.Circle(-0.8, 0, 0.12),
                        part.value(CLOSED) >= 0.5 ? line(-0.8, 0, 0.8, 0) : line(-0.8, 0, 0.7, -0.8),
                        new Stroke.Circle(0.8, 0, 0.12), line(0.8, 0, 2, 0)),
                (part, pins) -> List.of(new Resistor(pins.get(0), pins.get(1),
                        part.value(CLOSED) >= 0.5 ? SWITCH_CLOSED_OHM : SWITCH_OPEN_OHM)),
                SWITCH_RATINGS));

        // ---- Semi-conducteurs ----
        add(twoPins("diode", "D", List.of(),
                fixed(line(-2, 0, -0.6, 0), line(-0.6, -0.7, 0.6, 0, -0.6, 0.7, -0.6, -0.7),
                        line(0.6, -0.7, 0.6, 0.7), line(0.6, 0, 2, 0)),
                (part, pins) -> List.of(new Diode(pins.get(0), pins.get(1),
                        DIODE_SATURATION_A, DIODE_EMISSION)),
                DIODE_RATINGS));
        // Canal N : drain en haut. Canal P : source en haut, du côté de VCC, comme on le dessine.
        add(new ComponentKind("nmos", "M", Role.CIRCUIT,
                List.of(new Pin("G", -2, 0), new Pin("D", 1, -2), new Pin("S", 1, 2)), List.of(),
                fixed(line(-2, 0, -0.5, 0), line(-0.5, -0.9, -0.5, 0.9), line(-0.1, -1.1, -0.1, 1.1),
                        line(-0.1, -0.8, 1, -0.8, 1, -2), line(-0.1, 0.8, 1, 0.8, 1, 2),
                        line(0.35, 0.5, 0.8, 0.8, 0.35, 1.1)),
                (part, pins) -> List.of(new Mosfet(pins.get(0), pins.get(1), pins.get(2), NMOS)),
                MOSFET_RATINGS));
        add(new ComponentKind("pmos", "M", Role.CIRCUIT,
                List.of(new Pin("G", -2, 0), new Pin("D", 1, 2), new Pin("S", 1, -2)), List.of(),
                fixed(line(-2, 0, -1, 0), new Stroke.Circle(-0.75, 0, 0.25),
                        line(-0.5, -0.9, -0.5, 0.9), line(-0.1, -1.1, -0.1, 1.1),
                        line(-0.1, -0.8, 1, -0.8, 1, -2), line(-0.1, 0.8, 1, 0.8, 1, 2),
                        line(0.6, -1.1, 0.15, -0.8, 0.6, -0.5)),
                (part, pins) -> List.of(new Mosfet(pins.get(0), pins.get(1), pins.get(2), PMOS)),
                MOSFET_RATINGS));
        add(new ComponentKind("npn", "Q", Role.CIRCUIT,
                List.of(new Pin("B", -2, 0), new Pin("C", 1, -2), new Pin("E", 1, 2)), List.of(),
                fixed(line(-2, 0, -0.3, 0), line(-0.3, -1, -0.3, 1), line(-0.3, -0.4, 1, -1.2, 1, -2),
                        line(-0.3, 0.4, 1, 1.2, 1, 2), line(0.35, 1.15, 0.8, 1.08, 0.65, 0.65)),
                (part, pins) -> List.of(new Bjt(pins.get(0), pins.get(1), pins.get(2), NPN)),
                BJT_RATINGS));
        add(new ComponentKind("pnp", "Q", Role.CIRCUIT,
                List.of(new Pin("B", -2, 0), new Pin("C", 1, 2), new Pin("E", 1, -2)), List.of(),
                fixed(line(-2, 0, -0.3, 0), line(-0.3, -1, -0.3, 1), line(-0.3, -0.4, 1, -1.2, 1, -2),
                        line(-0.3, 0.4, 1, 1.2, 1, 2), line(0.2, -0.3, 0.05, -0.62, 0.5, -0.65)),
                (part, pins) -> List.of(new Bjt(pins.get(0), pins.get(1), pins.get(2), PNP)),
                BJT_RATINGS));

        // ---- Générateurs et mesure ----
        add(source("dc_source", List.of(VOLTS), List.of(),
                part -> new Waveform.Constant(part.value(VOLTS))));
        add(source("sine_source", List.of(OFFSET, AMPLITUDE, FREQUENCY),
                List.of(line(-0.6, 0, -0.45, -0.3, -0.3, -0.4, -0.15, -0.3, 0, 0,
                        0.15, 0.3, 0.3, 0.4, 0.45, 0.3, 0.6, 0)),
                part -> new Waveform.Sine(part.value(OFFSET), part.value(AMPLITUDE),
                        part.value(FREQUENCY))));
        add(source("pulse_source", List.of(LOW, HIGH, DELAY, RISE, FALL, WIDTH, PERIOD),
                List.of(line(-0.6, 0.3, -0.25, 0.3, -0.25, -0.3, 0.25, -0.3, 0.25, 0.3, 0.6, 0.3)),
                part -> new Waveform.Pulse(part.value(LOW), part.value(HIGH), part.value(DELAY),
                        part.value(RISE), part.value(FALL), part.value(WIDTH), part.value(PERIOD))));
        // Le courant sort par la broche du haut, dans le sens de la flèche.
        add(new ComponentKind("current_source", "I", Role.GENERATOR,
                List.of(new Pin("OUT", 0, -2), new Pin("IN", 0, 2)), List.of(AMPS),
                fixed(new Stroke.Circle(0, 0, 1), line(0, -2, 0, -1), line(0, 1, 0, 2),
                        line(0, 0.6, 0, -0.6), line(-0.3, -0.2, 0, -0.6, 0.3, -0.2)),
                (part, pins) -> List.of(
                        new CurrentSource(pins.get(1), pins.get(0), part.value(AMPS))), Ratings.NONE));
        // Source de 0 V : le courant compté positif entre par la broche « + ».
        add(new ComponentKind("ammeter", "A", Role.AMMETER,
                List.of(new Pin("+", -2, 0), new Pin("-", 2, 0)), List.of(),
                fixed(line(-2, 0, -0.8, 0), new Stroke.Circle(0, 0, 0.8), new Stroke.Text(0, 0, "A"),
                        line(0.8, 0, 2, 0)),
                (part, pins) -> List.of(new VoltageSource(pins.get(0), pins.get(1), 0.0)), Ratings.NONE));
    }

    private ComponentCatalog() {
    }

    /** @return tous les types, dans l'ordre de la palette */
    public static List<ComponentKind> all() {
        return List.copyOf(KINDS.values());
    }

    public static Optional<ComponentKind> find(String id) {
        return Optional.ofNullable(KINDS.get(id));
    }

    // ---- Aides à la construction -------------------------------------------

    private static void add(ComponentKind kind) {
        if (KINDS.put(kind.id(), kind) != null) {
            throw new IllegalStateException("Type de composant en double : " + kind.id());
        }
    }

    /** Dessin qui ne dépend pas des paramètres. */
    private static Function<Part, List<Stroke>> fixed(Stroke... strokes) {
        List<Stroke> symbol = List.of(strokes);
        return part -> symbol;
    }

    /** Composant à deux broches, horizontal : la broche 1 est à gauche. */
    private static ComponentKind twoPins(String id, String refPrefix, List<ParamSpec> params,
                                         Function<Part, List<Stroke>> symbol,
                                         SimModel model, Ratings ratings) {
        return new ComponentKind(id, refPrefix, Role.CIRCUIT,
                List.of(new Pin("1", -2, 0), new Pin("2", 2, 0)), params, symbol, model, ratings);
    }

    /** Source de tension verticale : cercle, signe +, et un dessin de sa forme d'onde. */
    private static ComponentKind source(String id, List<ParamSpec> params, List<Stroke> shape,
                                        Function<Part, Waveform> waveform) {
        List<Stroke> symbol = new ArrayList<>(List.of(new Stroke.Circle(0, 0, 1),
                line(0, -2, 0, -1), line(0, 1, 0, 2),
                line(0.6, -1.5, 1.1, -1.5), line(0.85, -1.75, 0.85, -1.25)));
        symbol.addAll(shape);
        List<Stroke> strokes = List.copyOf(symbol);
        return new ComponentKind(id, "V", Role.GENERATOR,
                List.of(new Pin("+", 0, -2), new Pin("-", 0, 2)), params, part -> strokes,
                (part, pins) -> List.of(
                        new VoltageSource(pins.get(0), pins.get(1), waveform.apply(part))),
                Ratings.NONE);
    }

    /** Demi-spire d'une bobine, centrée en {@code (centerX, 0)}, au-dessus de l'axe. */
    private static Stroke halfTurn(double centerX) {
        double radius = 0.3;
        int sides = 6;
        List<Stroke.Vertex> vertices = new ArrayList<>();
        for (int i = 0; i <= sides; i++) {
            double angle = Math.PI * i / sides;
            vertices.add(new Stroke.Vertex(centerX - radius * Math.cos(angle),
                    -radius * Math.sin(angle)));
        }
        return new Stroke.Polyline(vertices);
    }
}
