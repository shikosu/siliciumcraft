package eu.teovidal.siliciumcraft.sim.board;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.Node;
import eu.teovidal.siliciumcraft.sim.analog.RailSource;
import eu.teovidal.siliciumcraft.sim.analog.Solution;
import eu.teovidal.siliciumcraft.sim.analog.Triode;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;

/**
 * Alimentation montée sur une carte : elle fabrique VCC à partir du réseau (6 à 24 V).
 *
 * <pre>
 *   réseau ──►[ alimentation ]──► VCC
 * </pre>
 *
 * <ul>
 *   <li>{@link #LOGIC_5V} : régulateur linéaire 5 V. Le même courant passe des deux côtés, la
 *       différence de tension part en chaleur.</li>
 *   <li>{@link #RELAY_12V} : le réseau, tel quel.</li>
 *   <li>{@link #TUBE_250V} : vibreur et transformateur (rendement 0,7) ; 250 V à partir de 10,5 V,
 *       proportionnel en dessous.</li>
 *   <li>{@link #AUDIO_12V} : convertisseur isolé à deux sorties, +12 V (VCC) et −12 V (VEE), 500 mA
 *       chacune ; pleine tension à partir de 9 V, proportionnelle en dessous.</li>
 * </ul>
 *
 * Toutes se coupent au-delà de {@link #maxInputV}.
 */
public enum BoardSupply {

    LOGIC_5V(5.0, 4.5),
    RELAY_12V(12.0, 4.5),
    TUBE_250V(250.0, 225.0),
    AUDIO_12V(12.0, 10.8);

    /** Puissance des filaments d'un tube, en watts (6,3 V, 0,3 A), à ajouter à celle de la carte. */
    public static final double HEATER_W = 1.9;

    /** Chute minimale du régulateur linéaire, en volts (faible chute). */
    private static final double DROPOUT_V = 0.5;
    /** Tension de coupure, en volts : 24 V, avec une marge. */
    private static final double MAX_INPUT_V = 26.0;
    /** Courant de repos des cartes en basse tension, en ampères : elles consomment même immobiles. */
    private static final double QUIESCENT_A = 5.0e-3;
    /** Tension du réseau à partir de laquelle le vibreur donne sa pleine tension, en volts. */
    private static final double VIBRATOR_FULL_INPUT_V = 10.5;
    /** Rendement du vibreur et de son transformateur (sans unité). */
    private static final double VIBRATOR_EFFICIENCY = 0.7;
    /** Consommation minimale du vibreur à pleine tension, en watts. */
    private static final double VIBRATOR_IDLE_W = 0.35;
    /*
     * Convertisseur ±12 V : Traco Power TEN 12-2422 (fiche « TEN 12WI », p. 1 et 2). Entrée de 9 à 36 V,
     * ±500 mA, limités au-delà de 110 % ; 40 mA à vide sous 24 V ; rendement de 84 % à 12 W : ses pertes à vide,
     * plus 10 % de la puissance.
     */
    /** Tension du réseau à partir de laquelle le convertisseur donne ses ±12 V, en volts. */
    private static final double CONVERTER_FULL_INPUT_V = 9.0;
    /** Courant limite de chaque rail, en ampères : 110 % des 500 mA nominaux, qui restent donc disponibles. */
    private static final double RAIL_LIMIT_A = 0.55;
    /** Consommation à vide, en watts : 24 V × 40 mA. */
    private static final double CONVERTER_IDLE_W = 0.96;
    /** Rendement hors pertes à vide (sans unité) : 12 / (0,96 + 12 / 0,9) = 84 %. */
    private static final double CONVERTER_EFFICIENCY = 0.9;
    /** Niveau logique haut échangé avec les bus, en volts : aucune haute tension ne sort d'une carte. */
    private static final double BUS_V = 5.0;

    /**
     * Durée de montée de la haute tension, en secondes : le condensateur de filtrage du vibreur. Un saut
     * instantané de 250 V claquerait la grille d'une cathode suiveuse à travers les capacités du tube.
     */
    private static final double HIGH_VOLTAGE_RISE_S = 2.0e-3;
    /** Palier « sans fin » d'une rampe, en secondes. */
    private static final double FOREVER_S = 1.0e9;

    private final double nominalV;
    private final double minVccV;

    BoardSupply(double nominalV, double minVccV) {
        this.nominalV = nominalV;
        this.minVccV = minVccV;
    }

    /** @return la tension donnée à la carte, en volts */
    public double outputV(double inputV) {
        if (inputV > MAX_INPUT_V) {
            return 0.0;
        }
        return switch (this) {
            case LOGIC_5V -> Math.clamp(inputV - DROPOUT_V, 0.0, nominalV);
            case RELAY_12V -> Math.max(0.0, inputV);
            case TUBE_250V -> nominalV * Math.clamp(inputV / VIBRATOR_FULL_INPUT_V, 0.0, 1.0);
            case AUDIO_12V -> nominalV * Math.clamp(inputV / CONVERTER_FULL_INPUT_V, 0.0, 1.0);
        };
    }

    /**
     * Résistance qui absorbe le même courant que la carte : le réseau d'énergie reste linéaire.
     *
     * @param inputV tension du réseau, en volts (0 avant son premier calcul)
     * @param powerW puissance consommée par la carte sous VCC, en watts
     */
    public double inputOhm(double inputV, double powerW) {
        return switch (this) {
            case LOGIC_5V -> Math.max(inputV, nominalV) / (powerW / nominalV + QUIESCENT_A);
            case RELAY_12V -> {
                double v = Math.max(inputV, minVccV); // évite 0/0 sur un réseau mort
                yield v / (powerW / v + QUIESCENT_A);
            }
            case TUBE_250V -> {
                double v = inputV > 0.0 ? inputV : VIBRATOR_FULL_INPUT_V;
                // Sous la pleine tension, la consommation minimale suit v² : une résistance.
                double share = Math.min(1.0, v / VIBRATOR_FULL_INPUT_V);
                yield VIBRATOR_EFFICIENCY * v * v / Math.max(powerW, VIBRATOR_IDLE_W * share * share);
            }
            case AUDIO_12V -> {
                double v = inputV > 0.0 ? inputV : CONVERTER_FULL_INPUT_V;
                double share = Math.min(1.0, v / CONVERTER_FULL_INPUT_V);
                yield v * v / (powerW / CONVERTER_EFFICIENCY + CONVERTER_IDLE_W * share * share);
            }
        };
    }

    /**
     * @return la source VCC qui passe de {@code fromV} à {@code toV} à partir de l'instant {@code atS} :
     *         d'un coup en basse tension, en 2 ms en haute tension
     */
    public Waveform waveform(double fromV, double toV, double atS) {
        return this != TUBE_250V || fromV == toV ? new Waveform.Constant(toV)
                : new Waveform.Pulse(fromV, toV, atS, HIGH_VOLTAGE_RISE_S, HIGH_VOLTAGE_RISE_S, FOREVER_S,
                        2.0 * FOREVER_S);
    }

    /** @return vrai si la carte a aussi un rail négatif, VEE, de même valeur que VCC */
    public boolean hasNegativeRail() {
        return this == AUDIO_12V;
    }

    /**
     * Source d'un rail de la carte, qui passe de {@code fromV} à {@code toV} à partir de l'instant {@code atS}.
     *
     * @param negative vrai pour VEE : les tensions données restent positives, la source les inverse
     * @throws IllegalArgumentException si cette alimentation n'a pas de rail négatif
     */
    public Component railSource(Node node, boolean negative, double fromV, double toV, double atS) {
        if (hasNegativeRail()) {
            return new RailSource(node, negative ? -toV : toV, RAIL_LIMIT_A);
        }
        if (negative) {
            throw new IllegalArgumentException("Pas de rail négatif : " + this);
        }
        return new VoltageSource(node, Node.GROUND, waveform(fromV, toV, atS));
    }

    /**
     * @param source source rendue par {@link #railSource}
     * @return la puissance qu'elle fournit au circuit, en watts
     */
    public static double railPowerW(Component source, Solution solution) {
        return switch (source) {
            // Le courant d'une source est compté entrant par sa borne + : négatif quand elle débite.
            case VoltageSource rail -> -solution.voltage(rail.plus()) * solution.current(rail);
            // Un convertisseur ne rend rien au réseau quand le circuit lui renvoie du courant.
            case RailSource rail -> Math.max(0.0, solution.voltage(rail.node()) * rail.deliveredA(solution));
            default -> throw new IllegalArgumentException("Ce n'est pas la source d'un rail : " + source);
        };
    }

    /** @return VCC en fonctionnement normal, en volts */
    public double nominalV() {
        return nominalV;
    }

    /** @return la plus grande tension de réseau acceptée, en volts */
    public double maxInputV() {
        return MAX_INPUT_V;
    }

    /** @return VCC en dessous de laquelle les circuits ne fonctionnent pas, en volts */
    public double minVccV() {
        return minVccV;
    }

    /** @return la tension d'un « 1 » échangé avec les bus, en volts, quand la carte reçoit cette VCC */
    public double signalV(double vccV) {
        return this == TUBE_250V || this == AUDIO_12V ? Math.clamp(vccV, 0.0, BUS_V) : vccV;
    }

    /** @return la tension des filaments, en volts ; 0 sans tubes */
    public double heaterV(double vccV) {
        return this == TUBE_250V ? Triode.HEATER_NOMINAL_V * vccV / nominalV : 0.0;
    }
}
