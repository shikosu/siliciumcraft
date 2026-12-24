package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import eu.teovidal.siliciumcraft.sim.analog.Capacitor;
import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Diode;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.SimModel;

/**
 * Modèles des composants faits pour l'audio : condensateur polarisé, haut-parleur et jack. Leur dessin et leur
 * place dans la palette sont dans {@link ComponentCatalog}.
 */
public final class AudioParts {

    private static final double UNLIMITED = Double.POSITIVE_INFINITY;

    // ---- Condensateur polarisé --------------------------------------------------------
    /*
     * Condensateur électrolytique à l'aluminium Nichicon UVR (CAT.8100M, p. 1).
     */
    /** Tangente de l'angle de pertes à 120 Hz, selon la tension nominale, en volts. */
    private static final TreeMap<Double, Double> LOSS_TANGENT = new TreeMap<>(Map.ofEntries(
            Map.entry(6.3, 0.28), Map.entry(10.0, 0.24), Map.entry(16.0, 0.20), Map.entry(25.0, 0.16),
            Map.entry(35.0, 0.14), Map.entry(50.0, 0.12), Map.entry(63.0, 0.10), Map.entry(100.0, 0.08),
            Map.entry(315.0, 0.20), Map.entry(450.0, 0.25)));
    /** Elle augmente de 0,02 par 1 000 µF au-delà des 1 000 premiers. */
    private static final double LARGE_FARADS = 1.0e-3;
    private static final double LOSS_PER_FARAD = 0.02 / LARGE_FARADS;
    private static final double LOSS_FREQUENCY_HZ = 120.0;
    /**
     * Courant de fuite : 0,01·C·V, en microampères pour C en microfarads ; donc 0,01·C siemens en SI. La fiche ne
     * donne cette loi que jusqu'à 100 V ; au-dessus, un vrai condensateur fuit davantage.
     */
    private static final double LEAKAGE_PER_FARAD_S = 0.01;

    /*
     * À l'envers, la couche d'oxyde qui sert d'isolant se défait et le courant s'emballe. On en fait une diode
     * de − vers + qui laisse passer 1 mA à 1,0 V et 100 mA à 1,5 V, et qui éclate en quelques secondes si une
     * source puissante la maintient là (choix de jeu : aucune fiche ne donne cette courbe).
     */
    private static final double REVERSE_SATURATION_A = 1.0e-7;
    private static final double REVERSE_EMISSION = 4.2;
    private static final double REVERSE_W = 0.25;
    private static final double CASE_S = 5.0;

    static final ParamSpec FARADS = new ParamSpec("farads", "F", 1.0e-5, 1.0e-7, 0.1);
    static final ParamSpec RATED_VOLTS = new ParamSpec("rated_volts", "V", 25.0, 6.3, 450.0);

    /** Condensateur avec sa résistance série, sa fuite et sa conduction inverse, dans cet ordre. */
    static final SimModel POLARIZED_CAPACITOR = new SimModel() {
        @Override
        public List<Component> build(Part part, List<Node> pins) {
            Node positive = pins.get(0);
            Node negative = pins.get(1);
            double farads = part.value(FARADS);
            return List.of(
                    new Capacitor(positive, negative, farads, 0.0, seriesOhm(farads, part.value(RATED_VOLTS))),
                    new Resistor(positive, negative, 1.0 / (LEAKAGE_PER_FARAD_S * farads)),
                    new Diode(negative, positive, REVERSE_SATURATION_A, REVERSE_EMISSION));
        }

        /** La tension nominale est réglée pièce par pièce ; seule la conduction inverse chauffe. */
        @Override
        public Ratings limitsOf(int element, Part part, Ratings kindLimits) {
            return switch (element) {
                case 0 -> new Ratings(UNLIMITED, UNLIMITED, part.value(RATED_VOLTS), UNLIMITED, CASE_S);
                case 2 -> new Ratings(REVERSE_W, UNLIMITED, UNLIMITED, UNLIMITED, CASE_S);
                default -> Ratings.NONE;
            };
        }
    };

    /** @return la résistance série (ESR), en ohms : tan δ / (2π · 120 Hz · C) */
    static double seriesOhm(double farads, double ratedV) {
        // Entre deux tensions du catalogue, c'est la série du dessus qu'on achète.
        double loss = LOSS_TANGENT.ceilingEntry(Math.min(ratedV, LOSS_TANGENT.lastKey())).getValue()
                + LOSS_PER_FARAD * Math.max(0.0, farads - LARGE_FARADS);
        return loss / (2.0 * Math.PI * LOSS_FREQUENCY_HZ * farads);
    }

    // ---- Haut-parleur --------------------------------------------------------------------
    /** Impédance nominale, en ohms. La bobine mobile et la membrane ne sont pas modélisées. */
    public static final double SPEAKER_OHM = 8.0;
    /** Petit haut-parleur : 1 W permanent (choix de jeu). */
    static final Ratings SPEAKER_RATINGS = new Ratings(1.0, UNLIMITED, UNLIMITED, UNLIMITED, CASE_S);

    static final SimModel SPEAKER =
            (part, pins) -> List.of(new Resistor(pins.get(0), pins.get(1), SPEAKER_OHM));

    // ---- Jack ------------------------------------------------------------------------------
    /** 1 = entrée : un module voisin y envoie un signal ; 0 = sortie. */
    public static final ParamSpec JACK_INPUT = ParamSpec.toggle("jack_input", false);
    /** Rang d'un {@link JackSignal}. */
    public static final ParamSpec JACK_SIGNAL =
            new ParamSpec("jack_signal", "", 0.0, 0.0, JackSignal.values().length - 1.0);
    static final ParamSpec OFFSET = new ParamSpec("offset", "V", 0.0, -10.0, 10.0);
    static final ParamSpec AMPLITUDE = new ParamSpec("amplitude", "V", 5.0, 0.0, 10.0);
    static final ParamSpec FREQUENCY = new ParamSpec("frequency", "Hz", 440.0, 1.0e-2, 2.0e4);

    /** Impédances d'usage dans un synthé modulaire : 1 kΩ en sortie d'un module, 100 kΩ à son entrée. */
    static final double SOURCE_OHM = 1.0e3;
    static final double LOAD_OHM = 1.0e5;

    /**
     * Jack entre sa pointe et son corps, avec un nœud propre au modèle.
     *
     * <pre>
     *   entrée : pointe ──[ 1 kΩ ]──●──( générateur d'essai )── corps
     *   sortie : pointe ──[ 50 kΩ ]──●──[ 50 kΩ ]── corps     la charge d'un module voisin
     * </pre>
     */
    static final SimModel JACK = new SimModel() {
        @Override
        public int internalNodes() {
            return 1;
        }

        @Override
        public List<Component> build(Part part, List<Node> nodes) {
            Node tip = nodes.get(0);
            Node sleeve = nodes.get(1);
            Node middle = nodes.get(2);
            if (!isInput(part)) {
                return List.of(new Resistor(tip, middle, LOAD_OHM / 2.0),
                        new Resistor(middle, sleeve, LOAD_OHM / 2.0));
            }
            double amplitudeV = part.value(AMPLITUDE);
            double offsetV = part.value(OFFSET);
            return List.of(new Resistor(tip, middle, SOURCE_OHM),
                    new VoltageSource(middle, sleeve, amplitudeV == 0.0 ? new Waveform.Constant(offsetV)
                            : new Waveform.Sine(offsetV, amplitudeV, part.value(FREQUENCY))));
        }
    };

    private AudioParts() {
    }

    /** @return vrai pour un jack réglé en entrée */
    public static boolean isInput(Part jack) {
        return jack.value(JACK_INPUT) >= 0.5;
    }

    /** @return ce que transporte ce jack ; un plan d'avant ce réglage transporte du son */
    public static JackSignal signalOf(Part jack) {
        return JackSignal.values()[(int) Math.round(jack.value(JACK_SIGNAL))];
    }

    /**
     * Le générateur d'essai d'un jack n'existe que dans l'aperçu. Au banc et sur une carte, rien n'est branché :
     * le contact de coupure du jack relie l'entrée à la masse, comme sur un vrai module.
     *
     * @return ce composant, avec un signal de 0 V si c'est un jack d'entrée
     */
    static Part unplugged(Part part) {
        return part.kind().equals("jack") && isInput(part)
                ? part.withValue(AMPLITUDE, 0.0).withValue(OFFSET, 0.0) : part;
    }
}
