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
import eu.teovidal.siliciumcraft.sim.analog.Jfet;
import eu.teovidal.siliciumcraft.sim.analog.JfetModel;
import eu.teovidal.siliciumcraft.sim.analog.LinearRegulator;
import eu.teovidal.siliciumcraft.sim.analog.Mosfet;
import eu.teovidal.siliciumcraft.sim.analog.MosfetModel;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.OpAmp;
import eu.teovidal.siliciumcraft.sim.analog.OpAmpModel;
import eu.teovidal.siliciumcraft.sim.analog.Ota;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Relay;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.Transformer;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VacuumDiode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.analog.Zener;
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

    /*
     * LED rouge Vishay TLUR5400 (doc. 83055, rév. 2.3, figure 5) : une jonction en série avec 10 Ω
     * donne 1,68 V à 1 mA, 1,85 V à 10 mA et 1,97 V à 20 mA.
     */
    private static final double LED_SATURATION_A = 1.33e-24;
    private static final double LED_EMISSION = 1.344;
    private static final double LED_SERIES_OHM = 10.0;

    /** Résistance d'un buzzer, en ohms : environ 12 mA sous 12 V. */
    public static final double BUZZER_OHM = 1.0e3;
    /** Résistance minimale de chaque côté du curseur d'un potentiomètre, en ohms. */
    private static final double POTENTIOMETER_END_OHM = 1.0;

    /* Capacités entre électrodes d'une ECC83, en farads (grille-cathode, grille-anode, anode-cathode). */
    private static final double TRIODE_GRID_CATHODE_F = 2.3e-12;
    private static final double TRIODE_GRID_PLATE_F = 2.4e-12;
    private static final double TRIODE_PLATE_CATHODE_F = 0.9e-12;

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
    /** 2N5457 (onsemi, rév. 6, p. 1, « Maximum ratings ») : 310 mW, 10 mA de grille, 25 V entre deux broches. */
    private static final Ratings JFET_N_RATINGS = new Ratings(0.31, 10.0e-3, 25.0, 25.0, SMALL_CASE_S);
    /**
     * 2N5460 (onsemi, rév. 5, p. 1, « Maximum ratings ») : 350 mW, 10 mA de grille, 40 V sur la grille. La fiche ne
     * donne pas de V_DS maximale : on reprend ces 40 V.
     */
    private static final Ratings JFET_P_RATINGS = new Ratings(0.35, 10.0e-3, 40.0, 40.0, SMALL_CASE_S);
    /** 2N3904 (onsemi, « Maximum ratings ») : 625 mW, 200 mA, V_CEO = 40 V, V_EBO = 6 V. */
    private static final Ratings BJT_RATINGS = new Ratings(0.625, 0.2, 40.0, 6.0, SMALL_CASE_S);

    /** Gros boîtier (ampoule de verre, transformateur) : constante de temps thermique, en secondes. */
    private static final double LARGE_CASE_S = 10.0;
    /**
     * Relais Omron G5V-1 : bobine détruite à 200 % de U_n, soit quatre fois ses 0,15 W ; contacts
     * 1 A, et 400 V entre contacts ouverts (rigidité diélectrique).
     */
    private static final Ratings RELAY_RATINGS = new Ratings(0.3, 1.0, 400.0, UNLIMITED, SMALL_CASE_S);
    /**
     * Transformateur de 5 VA : 0,8 W de pertes à pleine charge, grillé à 2 W. Isolement 1 500 V (choix
     * de jeu).
     */
    private static final Ratings TRANSFORMER_RATINGS =
            new Ratings(1.0, UNLIMITED, 1500.0, UNLIMITED, LARGE_CASE_S);
    /** Une plaque de 6X4 (GE ET-T865A) : 45 mA continus, 1 250 V inverses en crête. */
    private static final Ratings VACUUM_DIODE_RATINGS =
            new Ratings(UNLIMITED, 45.0e-3, 1250.0, UNLIMITED, LARGE_CASE_S);
    /** ECC83 (une triode) : 1 W d'anode, 8 mA de cathode, 300 V d'anode, grille jusqu'à −50 V. */
    private static final Ratings TRIODE_RATINGS = new Ratings(1.0, 8.0e-3, 300.0, 50.0, LARGE_CASE_S);
    /** Zener Vishay BZX55 (doc. 85604) : 500 mW. */
    private static final Ratings ZENER_RATINGS =
            new Ratings(0.5, UNLIMITED, UNLIMITED, UNLIMITED, SMALL_CASE_S);
    /** LED TLUR5400 (doc. 83055) : 60 mW, 20 mA, 6 V en inverse. */
    private static final Ratings LED_RATINGS = new Ratings(0.06, 0.02, 6.0, UNLIMITED, SMALL_CASE_S);
    /**
     * Potentiomètre Bourns 3296 : 0,5 W pour toute la piste, 300 V. Le courant du curseur, 100 mA, est
     * un choix de jeu.
     */
    private static final double POTENTIOMETER_W = 0.5;
    private static final double WIPER_A = 0.1;
    private static final Ratings POTENTIOMETER_RATINGS =
            new Ratings(POTENTIOMETER_W, WIPER_A, 300.0, UNLIMITED, SMALL_CASE_S);
    /** Condensateur haute tension : 450 V. */
    private static final Ratings CAPACITOR_HV_RATINGS =
            new Ratings(UNLIMITED, UNLIMITED, 450.0, UNLIMITED, SMALL_CASE_S);
    /** Petit buzzer : 30 V, 0,25 W (choix de jeu). */
    private static final Ratings BUZZER_RATINGS =
            new Ratings(0.25, UNLIMITED, 30.0, UNLIMITED, SMALL_CASE_S);

    /** Interrupteur : 1 = fermé, 0 = ouvert. */
    public static final ParamSpec CLOSED = ParamSpec.toggle("closed", false);
    /** Broche d'entrée : niveau logique appliqué dans l'aperçu. */
    public static final ParamSpec LEVEL = ParamSpec.toggle("level", false);
    /** Broche d'entrée : période du signal carré dans l'aperçu ; 0 = niveau fixe. */
    public static final ParamSpec CLOCK_PERIOD = new ParamSpec("period", "s", 0.0, 0.0, 100.0);

    private static final ParamSpec OHMS = new ParamSpec("ohms", "Ω", 1.0e3, 1.0e-3, 1.0e9);
    /**
     * Au-delà de 10 µF, un condensateur est polarisé : l'éditeur ne laisse plus saisir davantage ici. Les plans
     * plus anciens gardent leur valeur (décision D123).
     */
    private static final double UNPOLARIZED_MAX_F = 1.0e-5;
    private static final ParamSpec FARADS =
            new ParamSpec("farads", "F", 1.0e-6, 1.0e-12, 1.0, UNPOLARIZED_MAX_F);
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

    /** µA7805 (TI SLVS056P, §7.1) : 35 V à l'entrée. Sa protection thermique remplace toute limite de puissance. */
    private static final Ratings REGULATOR_RATINGS =
            new Ratings(UNLIMITED, UNLIMITED, 35.0, UNLIMITED, SMALL_CASE_S);
    /**
     * LM321, un amplificateur de LM358 (TI SLOS068AB) : 40 V d'alimentation, 32 V sur les entrées (§5.1), et
     * (150 − 25)/80,9 = 1,5 W en boîtier DIP (§5.4). Une entrée sous V− ne doit pas fournir plus de 50 mA.
     */
    private static final Ratings OP_AMP_RATINGS = new Ratings(1.5, 50.0e-3, 40.0, 32.0, SMALL_CASE_S);

    /**
     * Position de l'armature d'un relais, de 0 à 1, pour le dessin seulement : ce n'est pas un réglage.
     * L'éditeur la pose sur une copie du composant affiché ; un schéma qui la contient est refusé.
     */
    public static final ParamSpec ARMATURE = new ParamSpec("armature", "", 0.0, 0.0, 1.0);

    // Bobines du catalogue Omron G5V-1 : 3 à 24 V. Au-delà, sa propre surtension (10·U_n) le détruirait.
    private static final ParamSpec COIL_VOLTS =
            new ParamSpec("coil_volts", "V", Relay.DEFAULT_COIL_V, Relay.MIN_COIL_V, 24.0);
    private static final ParamSpec PRIMARY_VOLTS = new ParamSpec("primary_volts", "V", 12.0, 3.0, 250.0);
    private static final ParamSpec SECONDARY_VOLTS =
            new ParamSpec("secondary_volts", "V", 250.0, 3.0, 250.0);
    private static final ParamSpec ZENER_VOLTS =
            new ParamSpec("zener_volts", "V", 5.1, Zener.MIN_ZENER_V, Zener.MAX_ZENER_V);
    private static final ParamSpec TRACK_OHMS = new ParamSpec("ohms", "Ω", 1.0e4, 10.0, 1.0e7);
    /** Curseur d'un potentiomètre, de 0 à 1 : le joueur le tourne aussi sur la façade d'un rack. */
    public static final ParamSpec POSITION = new ParamSpec("position", "", 0.5, 0.0, 1.0);
    private static final ParamSpec FARADS_HV =
            new ParamSpec("farads", "F", 1.0e-5, 1.0e-10, 1.0e-3, UNPOLARIZED_MAX_F);

    /** Broche de sortie numérisée : 0 = un conducteur (seuils logiques), 1 = convertisseur 8 bits. */
    public static final ParamSpec ADC = ParamSpec.toggle("adc8", false);
    /** Largeur d'une sortie numérisée, en bits. */
    public static final int ADC_BITS = 8;

    /** LED : la jonction, puis sa résistance interne, de part et d'autre d'un nœud propre au modèle. */
    private static final SimModel LED = new SimModel() {
        @Override
        public int internalNodes() {
            return 1;
        }

        @Override
        public List<eu.teovidal.siliciumcraft.sim.analog.Component> build(Part part, List<Node> nodes) {
            Node junction = nodes.get(2);
            return List.of(new Diode(nodes.get(0), junction, LED_SATURATION_A, LED_EMISSION),
                    new Resistor(junction, nodes.get(1), LED_SERIES_OHM));
        }
    };

    /**
     * TL071, un amplificateur de TL072 (TI SLOS080W) : 42 V d'alimentation et sur les entrées (§5.1), et
     * (150 − 25)/85 = 1,5 W en boîtier DIP (§5.5). Ses sorties supportent le court-circuit.
     */
    private static final Ratings AUDIO_OP_AMP_RATINGS =
            new Ratings(1.5, UNLIMITED, 42.0, 42.0, SMALL_CASE_S);

    /**
     * LM13700 (TI SNOSBW2F, §6.1, p. 4) : 570 mW, 2 mA de commande I_ABC, 36 V d'alimentation, ±5 V entre les
     * entrées. Sa sortie supporte le court-circuit.
     */
    private static final Ratings OTA_RATINGS = new Ratings(0.57, 2.0e-3, 36.0, 5.0, SMALL_CASE_S);

    /** AOP : l'amplificateur et son condensateur de compensation, sur un nœud propre au modèle. */
    private static SimModel opAmp(OpAmpModel values) {
        return new SimModel() {
            @Override
            public int internalNodes() {
                return 1;
            }

            @Override
            public List<eu.teovidal.siliciumcraft.sim.analog.Component> build(Part part, List<Node> nodes) {
                Node negative = nodes.get(4);
                Node compensation = nodes.get(5);
                return List.of(
                        new OpAmp(nodes.get(0), nodes.get(1), nodes.get(2), nodes.get(3), negative, compensation,
                                values),
                        new Capacitor(compensation, negative, OpAmp.COMPENSATION_F, 0.0, REACTIVE_SERIES_OHM));
            }
        };
    }

    /** Dessin d'un AOP : triangle, « − » en haut, « + » en bas, avec un nom ou non au centre. */
    private static Function<Part, List<Stroke>> opAmpSymbol(Stroke... marks) {
        List<Stroke> symbol = new ArrayList<>(List.of(line(-1.3, -1.7, 1.5, 0, -1.3, 1.7, -1.3, -1.7),
                line(-2, 1, -1.3, 1), line(-2, -1, -1.3, -1), line(1.5, 0, 2, 0), line(0, -2, 0, -0.91),
                line(0, 2, 0, 0.91), line(-1.05, -1, -0.55, -1), line(-1.05, 1, -0.55, 1),
                line(-0.8, 0.75, -0.8, 1.25)));
        symbol.addAll(List.of(marks));
        return fixed(symbol.toArray(Stroke[]::new));
    }

    private static List<Pin> opAmpPins() {
        return List.of(new Pin("+", -2, 1), new Pin("-", -2, -1), new Pin("OUT", 2, 0), new Pin("V+", 0, -2),
                new Pin("V-", 0, 2));
    }

    /**
     * Potentiomètre : deux résistances. Chacune peut brûler, et le courant admis est celui qui dissipe
     * la puissance nominale dans la piste <b>entière</b>.
     */
    private static final SimModel POTENTIOMETER = new SimModel() {
        @Override
        public List<eu.teovidal.siliciumcraft.sim.analog.Component> build(Part part, List<Node> pins) {
            double trackOhm = part.value(TRACK_OHMS);
            double position = part.value(POSITION);
            return List.of(
                    new Resistor(pins.get(0), pins.get(2),
                            Math.max(POTENTIOMETER_END_OHM, trackOhm * position)),
                    new Resistor(pins.get(2), pins.get(1),
                            Math.max(POTENTIOMETER_END_OHM, trackOhm * (1.0 - position))));
        }

        @Override
        public Ratings limitsOf(int element, Part part, Ratings kindLimits) {
            double trackA = Math.sqrt(POTENTIOMETER_W / part.value(TRACK_OHMS));
            return new Ratings(kindLimits.powerW(), Math.min(WIPER_A, trackA), kindLimits.voltageV(),
                    kindLimits.controlV(), kindLimits.thermalTimeS());
        }
    };

    private static final Map<String, ComponentKind> KINDS = new LinkedHashMap<>();

    /* Cathodes des tubes, à part pour pouvoir les colorer. */
    private static final List<Stroke> TRIODE_CATHODE =
            List.of(line(-0.7, 1, -0.7, 0.7, 0.7, 0.7, 0.7, 1), line(0, 0.7, 0, 2));
    private static final List<Stroke> VACUUM_DIODE_CATHODE =
            List.of(line(-0.7, 0.85, -0.7, 0.55, 0.7, 0.55, 0.7, 0.85), line(0, 0.55, 0, 2));

    static {
        // ---- Broches de la porte et alimentation ----
        add(new ComponentKind("ground", "GND", Role.GROUND, List.of(new Pin("GND", 0, 0)), List.of(),
                fixed(line(0, 0, 0, 0.6), line(-0.8, 0.6, 0.8, 0.6), line(-0.5, 0.9, 0.5, 0.9),
                        line(-0.2, 1.2, 0.2, 1.2)), SimModel.NONE, Ratings.NONE));
        add(new ComponentKind("supply", "VCC", Role.SUPPLY, List.of(new Pin("VCC", 0, 0)), List.of(),
                fixed(line(0, 0, 0, -0.6), line(-0.6, -0.6, 0.6, -0.6),
                        new Stroke.Text(0, -1.1, "VCC")), SimModel.NONE, Ratings.NONE));
        add(new ComponentKind("supply_negative", "VEE", Role.SUPPLY_NEGATIVE, List.of(new Pin("VEE", 0, 0)),
                List.of(), fixed(line(0, 0, 0, 0.6), line(-0.6, 0.6, 0.6, 0.6), new Stroke.Text(0, 1.1, "VEE")),
                SimModel.NONE, Ratings.NONE));
        add(new ComponentKind("input", "", Role.INPUT, List.of(new Pin("IN", 0, 0)),
                List.of(LEVEL, CLOCK_PERIOD),
                part -> List.of(line(0, 0, -0.6, -0.6, -2.2, -0.6, -2.2, 0.6, -0.6, 0.6, 0, 0),
                        new Stroke.Text(-1.3, 0, part.ref())), SimModel.NONE, Ratings.NONE));
        add(new ComponentKind("output", "", Role.OUTPUT, List.of(new Pin("OUT", 0, 0)), List.of(ADC),
                ComponentCatalog::outputSymbol, SimModel.NONE, Ratings.NONE));

        // ---- Composants passifs ----
        add(twoPins("resistor", "R", List.of(OHMS),
                fixed(line(-2, 0, -1.2, 0), line(-1.2, -0.4, 1.2, -0.4, 1.2, 0.4, -1.2, 0.4, -1.2, -0.4),
                        line(1.2, 0, 2, 0)),
                (part, pins) -> List.of(new Resistor(pins.get(0), pins.get(1), part.value(OHMS))),
                RESISTOR_RATINGS));
        // Le curseur « W » : à 0, il est du côté de la broche 1.
        add(new ComponentKind("potentiometer", "RV", Role.CIRCUIT,
                List.of(new Pin("1", -2, 0), new Pin("2", 2, 0), new Pin("W", 0, -2)),
                List.of(TRACK_OHMS, POSITION), ComponentCatalog::potentiometerSymbol, POTENTIOMETER,
                POTENTIOMETER_RATINGS));
        add(twoPins("capacitor", "C", List.of(FARADS),
                fixed(line(-2, 0, -0.25, 0), line(-0.25, -0.8, -0.25, 0.8),
                        line(0.25, -0.8, 0.25, 0.8), line(0.25, 0, 2, 0)),
                (part, pins) -> List.of(new Capacitor(pins.get(0), pins.get(1), part.value(FARADS), 0.0,
                        REACTIVE_SERIES_OHM)),
                CAPACITOR_RATINGS));
        // Armatures creuses et mention « HV » : on ne le confond pas avec le condensateur de 50 V.
        add(twoPins("capacitor_hv", "C", List.of(FARADS_HV),
                fixed(line(-2, 0, -0.5, 0), line(-0.5, -0.8, -0.2, -0.8, -0.2, 0.8, -0.5, 0.8, -0.5, -0.8),
                        line(0.2, -0.8, 0.5, -0.8, 0.5, 0.8, 0.2, 0.8, 0.2, -0.8), line(0.5, 0, 2, 0),
                        new Stroke.Text(0, 1.6, "HV")),
                (part, pins) -> List.of(new Capacitor(pins.get(0), pins.get(1), part.value(FARADS_HV), 0.0,
                        REACTIVE_SERIES_OHM)),
                CAPACITOR_HV_RATINGS));
        // Armature positive creuse et marquée « + », armature négative pleine.
        add(new ComponentKind("capacitor_polarized", "C", Role.CIRCUIT,
                List.of(new Pin("+", -2, 0), new Pin("-", 2, 0)),
                List.of(AudioParts.FARADS, AudioParts.RATED_VOLTS),
                fixed(line(-2, 0, -0.5, 0), line(-0.5, -0.8, -0.2, -0.8, -0.2, 0.8, -0.5, 0.8, -0.5, -0.8),
                        line(0.2, -0.8, 0.2, 0.8), line(0.3, -0.8, 0.3, 0.8), line(0.4, -0.8, 0.4, 0.8),
                        line(0.5, -0.8, 0.5, 0.8), line(0.5, 0, 2, 0),
                        line(-1.4, -0.7, -0.8, -0.7), line(-1.1, -1, -1.1, -0.4)),
                AudioParts.POLARIZED_CAPACITOR, Ratings.NONE));
        add(twoPins("inductor", "L", List.of(HENRYS),
                fixed(line(-2, 0, -1.2, 0), halfTurn(-0.9), halfTurn(-0.3), halfTurn(0.3),
                        halfTurn(0.9), line(1.2, 0, 2, 0)),
                (part, pins) -> List.of(new Inductor(pins.get(0), pins.get(1), part.value(HENRYS), 0.0,
                        REACTIVE_SERIES_OHM)),
                INDUCTOR_RATINGS));
        // Primaire à gauche, secondaire à droite ; le point marque les bornes en phase.
        add(new ComponentKind("transformer", "T", Role.CIRCUIT,
                List.of(new Pin("P1", -2, -2), new Pin("P2", -2, 2), new Pin("S1", 2, -2),
                        new Pin("S2", 2, 2)),
                List.of(PRIMARY_VOLTS, SECONDARY_VOLTS),
                fixed(line(-2, -2, -0.8, -2, -0.8, -1.2), winding(-0.8, -0.8, 1), winding(-0.8, 0, 1),
                        winding(-0.8, 0.8, 1), line(-0.8, 1.2, -0.8, 2, -2, 2),
                        line(2, -2, 0.8, -2, 0.8, -1.2), winding(0.8, -0.8, -1), winding(0.8, 0, -1),
                        winding(0.8, 0.8, -1), line(0.8, 1.2, 0.8, 2, 2, 2),
                        line(-0.15, -1.3, -0.15, 1.3), line(0.15, -1.3, 0.15, 1.3),
                        new Stroke.Circle(-1.3, -1.4, 0.12), new Stroke.Circle(1.3, -1.4, 0.12)),
                (part, pins) -> List.of(new Transformer(pins.get(0), pins.get(1), pins.get(2), pins.get(3),
                        part.value(PRIMARY_VOLTS), part.value(SECONDARY_VOLTS))),
                TRANSFORMER_RATINGS));
        add(twoPins("switch", "S", List.of(CLOSED),
                part -> List.of(line(-2, 0, -0.8, 0), new Stroke.Circle(-0.8, 0, 0.12),
                        part.value(CLOSED) >= 0.5 ? line(-0.8, 0, 0.8, 0) : line(-0.8, 0, 0.7, -0.8),
                        new Stroke.Circle(0.8, 0, 0.12), line(0.8, 0, 2, 0)),
                (part, pins) -> List.of(new Resistor(pins.get(0), pins.get(1),
                        part.value(CLOSED) >= 0.5 ? SWITCH_CLOSED_OHM : SWITCH_OPEN_OHM)),
                SWITCH_RATINGS));
        // Bobine à gauche, contact inverseur à droite.
        add(new ComponentKind("relay", "K", Role.CIRCUIT,
                List.of(new Pin("A1", -2, -2), new Pin("A2", -2, 2), new Pin("COM", 2, 2),
                        new Pin("NC", 1, -2), new Pin("NO", 3, -2)),
                List.of(COIL_VOLTS), ComponentCatalog::relaySymbol,
                (part, pins) -> List.of(new Relay(pins.get(0), pins.get(1), pins.get(2), pins.get(3),
                        pins.get(4), part.value(COIL_VOLTS))),
                RELAY_RATINGS));
        // Demi-disque sur sa base, symbole normalisé du ronfleur.
        add(twoPins("buzzer", "BZ", List.of(),
                fixed(line(-2, 0, -0.6, 0, -0.6, 0.2), line(2, 0, 0.6, 0, 0.6, 0.2),
                        line(-1, 0.2, 1, 0.2), arc(0, 0.2, 1.0, Math.PI, 2.0 * Math.PI)),
                (part, pins) -> List.of(new Resistor(pins.get(0), pins.get(1), BUZZER_OHM)),
                BUZZER_RATINGS));

        add(new ComponentKind("speaker", "LS", Role.CIRCUIT, List.of(new Pin("+", -2, -1), new Pin("-", -2, 1)),
                List.of(),
                fixed(line(-2, -1, -0.6, -1), line(-2, 1, -0.6, 1),
                        line(-0.6, -1.2, 0.1, -1.2, 0.1, 1.2, -0.6, 1.2, -0.6, -1.2),
                        line(0.1, -1.2, 1.3, -2, 1.3, 2, 0.1, 1.2)),
                AudioParts.SPEAKER, AudioParts.SPEAKER_RATINGS));
        add(new ComponentKind("jack", "J", Role.CIRCUIT, List.of(new Pin("T", -2, -1), new Pin("S", -2, 1)),
                List.of(AudioParts.JACK_INPUT, AudioParts.JACK_SIGNAL, AudioParts.OFFSET, AudioParts.AMPLITUDE,
                        AudioParts.FREQUENCY),
                ComponentCatalog::jackSymbol, AudioParts.JACK, Ratings.NONE));

        // ---- Semi-conducteurs ----
        add(twoPins("diode", "D", List.of(),
                fixed(line(-2, 0, -0.6, 0), line(-0.6, -0.7, 0.6, 0, -0.6, 0.7, -0.6, -0.7),
                        line(0.6, -0.7, 0.6, 0.7), line(0.6, 0, 2, 0)),
                (part, pins) -> List.of(new Diode(pins.get(0), pins.get(1),
                        DIODE_SATURATION_A, DIODE_EMISSION)),
                DIODE_RATINGS));
        add(twoPins("zener", "DZ", List.of(ZENER_VOLTS),
                fixed(line(-2, 0, -0.6, 0), line(-0.6, -0.7, 0.6, 0, -0.6, 0.7, -0.6, -0.7),
                        line(0.95, -0.95, 0.6, -0.7, 0.6, 0.7, 0.25, 0.95), line(0.6, 0, 2, 0)),
                (part, pins) -> List.of(new Zener(pins.get(0), pins.get(1), part.value(ZENER_VOLTS))),
                ZENER_RATINGS));
        add(twoPins("led", "LED", List.of(),
                fixed(line(-2, 0, -0.6, 0), line(-0.6, -0.7, 0.6, 0, -0.6, 0.7, -0.6, -0.7),
                        line(0.6, -0.7, 0.6, 0.7), line(0.6, 0, 2, 0),
                        line(-0.3, -0.8, 0.3, -1.5), line(-0.02, -1.45, 0.3, -1.5, 0.27, -1.18),
                        line(0.4, -0.8, 1, -1.5), line(0.68, -1.45, 1, -1.5, 0.97, -1.18)),
                LED, LED_RATINGS));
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
        // La flèche va du P vers le N : elle entre dans un canal N, et sort d'un canal P. Mêmes places que les MOSFET.
        add(new ComponentKind("jfet_n", "Q", Role.CIRCUIT,
                List.of(new Pin("G", -2, 0), new Pin("D", 1, -2), new Pin("S", 1, 2)), List.of(),
                jfetSymbol(line(-0.65, -0.3, -0.2, 0, -0.65, 0.3)),
                (part, pins) -> List.of(new Jfet(pins.get(0), pins.get(1), pins.get(2), JfetModel.N_2N5457)),
                JFET_N_RATINGS));
        add(new ComponentKind("jfet_p", "Q", Role.CIRCUIT,
                List.of(new Pin("G", -2, 0), new Pin("D", 1, 2), new Pin("S", 1, -2)), List.of(),
                jfetSymbol(line(-0.65, -0.3, -1.1, 0, -0.65, 0.3)),
                (part, pins) -> List.of(new Jfet(pins.get(0), pins.get(1), pins.get(2), JfetModel.P_2N5460)),
                JFET_P_RATINGS));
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

        // ---- Tubes à vide : anode en haut, cathode en bas. Le filament est chauffé par la carte. ----
        add(new ComponentKind("vacuum_diode", "V", Role.CIRCUIT,
                List.of(new Pin("A", 0, -2), new Pin("K", 0, 2)), List.of(),
                withCathode(VACUUM_DIODE_CATHODE, new Stroke.Circle(0, 0, 1.4), line(0, -2, 0, -0.6),
                        line(-0.7, -0.6, 0.7, -0.6)),
                // Froide : la carte la chauffe.
                (part, pins) -> List.of(new VacuumDiode(pins.get(0), pins.get(1), 0.0)),
                VACUUM_DIODE_RATINGS));
        add(new ComponentKind("triode", "V", Role.CIRCUIT,
                List.of(new Pin("A", 0, -2), new Pin("G", -2, 0), new Pin("K", 0, 2)), List.of(),
                withCathode(TRIODE_CATHODE, new Stroke.Circle(0, 0, 1.4), line(0, -2, 0, -0.7),
                        line(-0.7, -0.7, 0.7, -0.7), line(-2, 0, -0.9, 0), line(-0.6, 0, -0.3, 0),
                        line(0, 0, 0.3, 0), line(0.6, 0, 0.9, 0)),
                (part, pins) -> List.of(new Triode(pins.get(0), pins.get(1), pins.get(2), 0.0),
                        interelectrode(pins.get(1), pins.get(2), TRIODE_GRID_CATHODE_F),
                        interelectrode(pins.get(1), pins.get(0), TRIODE_GRID_PLATE_F),
                        interelectrode(pins.get(0), pins.get(2), TRIODE_PLATE_CATHODE_F)),
                TRIODE_RATINGS));
        // ---- Circuits intégrés analogiques. ----
        add(new ComponentKind("regulator", "U", Role.CIRCUIT,
                List.of(new Pin("IN", -2, 0), new Pin("GND", 0, 2), new Pin("OUT", 2, 0)), List.of(),
                fixed(line(-1.6, -0.9, 1.6, -0.9, 1.6, 0.9, -1.6, 0.9, -1.6, -0.9), line(-2, 0, -1.6, 0),
                        line(1.6, 0, 2, 0), line(0, 0.9, 0, 2), new Stroke.Text(0, 0, "7805")),
                (part, pins) -> List.of(new LinearRegulator(pins.get(0), pins.get(2), pins.get(1))),
                REGULATOR_RATINGS));
        add(new ComponentKind("op_amp", "U", Role.CIRCUIT, opAmpPins(), List.of(), opAmpSymbol(),
                opAmp(OpAmpModel.LM358), OP_AMP_RATINGS));
        // Une petite onde le distingue de l'AOP ordinaire.
        add(new ComponentKind("op_amp_audio", "U", Role.CIRCUIT, opAmpPins(), List.of(),
                opAmpSymbol(arc(-0.25, 0, 0.25, Math.PI, 2.0 * Math.PI), arc(0.25, 0, 0.25, Math.PI, 0)),
                opAmp(OpAmpModel.TL072), AUDIO_OP_AMP_RATINGS));
        // Triangle à la pointe coupée et deux cercles liés, le symbole d'une source de courant : la sortie est un
        // courant. La commande I_ABC entre par-dessous.
        add(new ComponentKind("ota", "U", Role.CIRCUIT,
                List.of(new Pin("+", -2, 1), new Pin("-", -2, -1), new Pin("IABC", 1, 2), new Pin("OUT", 2, 0),
                        new Pin("V+", 0, -2), new Pin("V-", 0, 2)), List.of(),
                fixed(line(-1.3, -1.7, 1.2, -0.7, 1.2, 0.7, -1.3, 1.7, -1.3, -1.7), line(-2, 1, -1.3, 1),
                        line(-2, -1, -1.3, -1), line(1.2, 0, 2, 0), line(0, -2, 0, -1.18), line(0, 2, 0, 1.18),
                        line(1, 2, 1, 0.78), line(0.8, 1.15, 1, 0.78, 1.2, 1.15), line(-1.05, -1, -0.55, -1),
                        line(-1.05, 1, -0.55, 1), line(-0.8, 0.75, -0.8, 1.25), new Stroke.Circle(-0.02, 0, 0.35),
                        new Stroke.Circle(0.43, 0, 0.35)),
                (part, pins) -> List.of(new Ota(pins.get(0), pins.get(1), pins.get(2), pins.get(3), pins.get(4),
                                pins.get(5)),
                        new Capacitor(pins.get(3), pins.get(5), Ota.OUTPUT_F, 0.0, REACTIVE_SERIES_OHM)),
                OTA_RATINGS));

        // ---- Capteurs : une résistance dans son boîtier. Deux flèches pour la lumière, « -t° » pour la CTN. ----
        add(twoPins(SensorParts.LDR, "LDR", List.of(SensorParts.R10, SensorParts.LUX),
                fixed(line(-2, 0, -1.2, 0), line(-1.2, -0.4, 1.2, -0.4, 1.2, 0.4, -1.2, 0.4, -1.2, -0.4),
                        line(1.2, 0, 2, 0), new Stroke.Circle(0, 0, 1.45),
                        line(-1.9, -1.7, -1.05, -0.95), line(-1.35, -0.95, -1.05, -0.95, -1.1, -1.25),
                        line(-1.1, -1.9, -0.25, -1.15), line(-0.55, -1.15, -0.25, -1.15, -0.3, -1.45)),
                SensorParts.LDR_MODEL, SensorParts.LDR_RATINGS));
        add(twoPins(SensorParts.THERMISTOR, "TH", List.of(SensorParts.R25, SensorParts.CELSIUS),
                fixed(line(-2, 0, -1.2, 0), line(-1.2, -0.4, 1.2, -0.4, 1.2, 0.4, -1.2, 0.4, -1.2, -0.4),
                        line(1.2, 0, 2, 0), line(-1.5, 0.9, -0.9, 0.9, 0.9, -0.9),
                        new Stroke.Text(0.6, 1.2, "-t°")),
                SensorParts.THERMISTOR_MODEL, SensorParts.THERMISTOR_RATINGS));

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

    /** @return vrai pour un réglage à deux positions, qui se bascule d'un double-clic */
    public static boolean isToggle(ParamSpec param) {
        return param == CLOSED || param == LEVEL || param == ADC || param == AudioParts.JACK_INPUT;
    }

    /** @return le nombre de positions d'un réglage qui se choisit d'un clic ; 0 pour une valeur qui se saisit */
    public static int positionsOf(ParamSpec param) {
        if (isToggle(param)) {
            return 2;
        }
        return param == AudioParts.JACK_SIGNAL ? JackSignal.values().length : 0;
    }

    /** @return vrai pour un tube à vide, dont le filament doit être chauffé par la carte */
    public static boolean isTube(String kindId) {
        return kindId.equals("triode") || kindId.equals("vacuum_diode");
    }

    /**
     * @return la cathode d'un tube, seule, pour la colorer selon sa température ; vide pour un autre
     *         composant
     */
    public static List<Stroke> cathodeStrokes(String kindId) {
        return switch (kindId) {
            case "triode" -> TRIODE_CATHODE;
            case "vacuum_diode" -> VACUUM_DIODE_CATHODE;
            default -> List.of();
        };
    }

    public static Optional<ComponentKind> find(String id) {
        return Optional.ofNullable(KINDS.get(id));
    }

    // ---- Aides à la construction -------------------------------------------

    private static Capacitor interelectrode(Node a, Node b, double farads) {
        return new Capacitor(a, b, farads, 0.0, REACTIVE_SERIES_OHM);
    }

    /** Le drapeau d'une sortie ; numérisée, il porte la barre d'un bus et son nombre de bits. */
    private static List<Stroke> outputSymbol(Part part) {
        List<Stroke> symbol = new ArrayList<>(List.of(line(0, 0, 0.6, -0.6, 2.2, -0.6, 2.2, 0.6, 0.6, 0.6, 0, 0),
                new Stroke.Text(1.3, 0, part.ref())));
        if (part.value(ADC) >= 0.5) {
            symbol.add(line(2.45, 0.45, 2.95, -0.45));
            symbol.add(new Stroke.Text(2.7, 1.1, Integer.toString(ADC_BITS)));
        }
        return symbol;
    }

    /** La flèche du curseur se déplace avec sa position. */
    private static List<Stroke> potentiometerSymbol(Part part) {
        double wiperX = -1.2 + 2.4 * part.value(POSITION);
        return List.of(line(-2, 0, -1.2, 0),
                line(-1.2, -0.4, 1.2, -0.4, 1.2, 0.4, -1.2, 0.4, -1.2, -0.4), line(1.2, 0, 2, 0),
                line(0, -2, 0, -1.2, wiperX, -1.2, wiperX, -0.4),
                line(wiperX - 0.25, -0.75, wiperX, -0.4, wiperX + 0.25, -0.75));
    }

    /** Lame de la pointe, corps, et une flèche qui donne le sens du signal. */
    private static List<Stroke> jackSymbol(Part part) {
        boolean input = AudioParts.isInput(part);
        double tailX = input ? 1.2 : -0.6;
        double headX = input ? -0.6 : 1.2;
        double barbX = input ? headX + 0.4 : headX - 0.4;
        return List.of(line(-2, -1, 0.1, -1, 0.5, -0.5, 0.9, -1), line(-2, 1, 1.4, 1),
                line(1.4, 1.3, 1.4, -0.4, 1.8, -0.4, 1.8, 1.3, 1.4, 1.3),
                line(tailX, -1.7, headX, -1.7), line(barbX, -2, headX, -1.7, barbX, -1.4));
    }

    /** La lame va de NC (repos) à NO selon {@link #ARMATURE} ; un trait pointillé la lie à la bobine. */
    private static List<Stroke> relaySymbol(Part part) {
        double tipX = 1.0 + 2.0 * part.value(ARMATURE);
        double bladeX = (2.0 + tipX) / 2.0; // là où la lame croise le pointillé
        double dash = (bladeX + 1.3) / 7.0;
        return List.of(
                line(-2, -2, -2, -1), line(-2, 1, -2, 2),
                line(-2.7, -1, -1.3, -1, -1.3, 1, -2.7, 1, -2.7, -1), line(-2.7, 0.4, -1.3, -0.4),
                line(-1.3, 0, -1.3 + dash, 0), line(-1.3 + 2 * dash, 0, -1.3 + 3 * dash, 0),
                line(-1.3 + 4 * dash, 0, -1.3 + 5 * dash, 0), line(-1.3 + 6 * dash, 0, bladeX, 0),
                line(2, 2, 2, 1), new Stroke.Circle(2, 1, 0.12), line(2, 1, tipX, -1),
                new Stroke.Circle(1, -1, 0.12), line(1, -2, 1, -1),
                new Stroke.Circle(3, -1, 0.12), line(3, -2, 3, -1));
    }

    private static void add(ComponentKind kind) {
        if (KINDS.put(kind.id(), kind) != null) {
            throw new IllegalStateException("Type de composant en double : " + kind.id());
        }
    }

    /** Dessin d'un JFET : la grille touche le canal, d'un seul trait vertical. */
    private static Function<Part, List<Stroke>> jfetSymbol(Stroke arrow) {
        return fixed(line(-2, 0, -0.1, 0), line(-0.1, -1.1, -0.1, 1.1), line(-0.1, -0.8, 1, -0.8, 1, -2),
                line(-0.1, 0.8, 1, 0.8, 1, 2), arrow);
    }

    /** Dessin qui ne dépend pas des paramètres. */
    private static Function<Part, List<Stroke>> fixed(Stroke... strokes) {
        List<Stroke> symbol = List.of(strokes);
        return part -> symbol;
    }

    /** Dessin fixe d'un tube : l'enveloppe et ses électrodes, puis sa cathode. */
    private static Function<Part, List<Stroke>> withCathode(List<Stroke> cathode, Stroke... envelope) {
        List<Stroke> symbol = new ArrayList<>(List.of(envelope));
        symbol.addAll(cathode);
        return fixed(symbol.toArray(Stroke[]::new));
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
        return arc(centerX, 0.0, 0.3, Math.PI, 2.0 * Math.PI);
    }

    /** Demi-spire d'un enroulement vertical, bombée vers la droite ({@code side} = 1) ou la gauche. */
    private static Stroke winding(double x, double centerY, int side) {
        return arc(x, centerY, 0.4, -Math.PI / 2, -Math.PI / 2 + side * Math.PI);
    }

    /**
     * Arc de cercle en segments. Les angles sont mesurés depuis l'axe des x, positifs vers le bas de la
     * feuille : de π à 2π, l'arc passe donc par le haut.
     */
    private static Stroke arc(double centerX, double centerY, double radius, double from, double to) {
        int sides = 8;
        List<Stroke.Vertex> vertices = new ArrayList<>();
        for (int i = 0; i <= sides; i++) {
            double angle = from + i * (to - from) / sides;
            vertices.add(new Stroke.Vertex(centerX + radius * Math.cos(angle),
                    centerY + radius * Math.sin(angle)));
        }
        return new Stroke.Polyline(vertices);
    }
}
