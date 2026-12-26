package eu.teovidal.siliciumcraft.sim.curves;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.AudioParts;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind.Role;
import eu.teovidal.siliciumcraft.sim.schematic.ParamSpec;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Ce que le joueur peut faire varier dans son schéma : une source, une résistance, un potentiomètre. Un ampèremètre
 * compte aussi, pour le Bode : placé dans une contre-réaction, il sert de point d'injection pour mesurer la boucle
 * sans l'ouvrir ({@code docs/04} §10).
 *
 * @param name repère du composant ; « VCC » pour l'alimentation
 * @param kind nature de la grandeur
 * @param part composant du schéma
 */
public record Stimulus(String name, Kind kind, Part part) {

    /** Nature d'une grandeur, avec son unité. L'ordre est celui où on les propose. */
    public enum Kind {
        VOLTAGE("V"),
        CURRENT("A"),
        RESISTANCE("Ω"),
        /** Position d'un curseur, de 0 à 1. */
        POSITION(""),
        /** Boucle de contre-réaction, coupée par un ampèremètre. */
        LOOP("");

        private final String unit;

        Kind(String unit) {
            this.unit = unit;
        }

        /** @return l'unité SI, vide pour une grandeur qui n'en a pas */
        public String unit() {
            return unit;
        }
    }

    /** Un « rien » pour proposer une plage à une source réglée à zéro, en ampères. */
    private static final double DEFAULT_CURRENT_A = 1.0e-3;
    /** Une résistance varie d'une décade de part et d'autre de sa valeur (sans unité). */
    private static final double RESISTANCE_SPAN = 10.0;
    /** Bornes de saisie d'une tension et d'un courant : celles des générateurs du catalogue. */
    private static final double MAX_VOLTS = 1.0e3;
    private static final double MAX_AMPS = 100.0;
    /**
     * Étendue minimale d'une plage, en fraction de sa plus grande valeur : en dessous, les graduations s'écriraient
     * toutes pareil, et les points se confondraient.
     */
    private static final double MIN_SPAN_REL = 1.0e-3;

    /** @return les entrées possibles d'un Bode : le signal d'abord, puis l'alimentation, puis les boucles */
    public static List<Stimulus> inputs(SchematicDesign design) {
        return all(design).stream()
                .filter(each -> each.kind != Kind.RESISTANCE && each.kind != Kind.POSITION)
                .sorted(Comparator.comparingInt(Stimulus::inputRank)).toList();
    }

    /** @return les grandeurs qu'un balayage peut faire varier : les générateurs d'abord */
    public static List<Stimulus> variables(SchematicDesign design) {
        return all(design).stream().filter(each -> each.kind != Kind.LOOP)
                .sorted(Comparator.comparingInt(Stimulus::variableRank)).toList();
    }

    /**
     * Ce qui porte un signal est presque toujours l'entrée : un sinus, le jack du son, un créneau. Un sinus ou un jack
     * d'amplitude nulle n'est qu'une commande ; une source continue, presque toujours une alimentation.
     */
    private int inputRank() {
        if (kind == Kind.LOOP) {
            return 6;
        }
        return switch (part.kind()) {
            case "sine_source", "jack" -> value("amplitude") > 0.0 ? 0 : 2;
            case "pulse_source" -> value("low") != value("high") ? 1 : 4;
            default -> role() == Role.INPUT ? 3 : role() == Role.SUPPLY ? 5 : 4;
        };
    }

    private int variableRank() {
        return kind.ordinal() * 2 + (role() == Role.SUPPLY ? 1 : 0);
    }

    private static List<Stimulus> all(SchematicDesign design) {
        BoardSupply supply = Technology.of(design).supply();
        Set<String> names = new HashSet<>();
        return design.parts().stream().flatMap(part -> of(part, supply).stream()).filter(each -> names.add(each.name))
                .toList();
    }

    /** @return ce que ce composant permet de faire varier */
    static Optional<Stimulus> of(Part part, BoardSupply supply) {
        ComponentKind kind = ComponentCatalog.find(part.kind()).orElse(null);
        if (kind == null) {
            return Optional.empty();
        }
        return switch (kind.role()) {
            // Les rails d'une carte audio sont des convertisseurs, pas des sources réglables.
            case SUPPLY -> supply.hasNegativeRail() ? Optional.empty()
                    : Optional.of(new Stimulus(Reading.SUPPLY, Kind.VOLTAGE, part));
            case INPUT -> Optional.of(new Stimulus(part.ref(), Kind.VOLTAGE, part));
            case GENERATOR -> Optional.of(new Stimulus(part.ref(),
                    part.kind().equals("current_source") ? Kind.CURRENT : Kind.VOLTAGE, part));
            case AMMETER -> Optional.of(new Stimulus(part.ref(), Kind.LOOP, part));
            case CIRCUIT -> switch (part.kind()) {
                case "resistor" -> Optional.of(new Stimulus(part.ref(), Kind.RESISTANCE, part));
                case "potentiometer" -> Optional.of(new Stimulus(part.ref(), Kind.POSITION, part));
                case "jack" -> AudioParts.isInput(part)
                        ? Optional.of(new Stimulus(part.ref(), Kind.VOLTAGE, part)) : Optional.empty();
                default -> Optional.empty();
            };
            case GROUND, SUPPLY_NEGATIVE, OUTPUT -> Optional.empty();
        };
    }

    private Role role() {
        return ComponentCatalog.find(part.kind()).orElseThrow().role();
    }

    /** @return la broche par où le signal entre dans le circuit */
    GridPoint outlet() {
        return part.positionOf(ComponentCatalog.find(part.kind()).orElseThrow().pins().getFirst());
    }

    /** @return vrai si ses valeurs se répartissent mieux en rapports égaux qu'en écarts égaux */
    public boolean logarithmic() {
        return kind == Kind.RESISTANCE;
    }

    /** @return la plus petite et la plus grande valeur que la grandeur peut prendre */
    public Range limits() {
        return switch (kind) {
            case VOLTAGE -> new Range(-MAX_VOLTS, MAX_VOLTS);
            case CURRENT -> new Range(-MAX_AMPS, MAX_AMPS);
            case RESISTANCE -> new Range(param("ohms").min(), param("ohms").max());
            case POSITION, LOOP -> new Range(ComponentCatalog.POSITION.min(), ComponentCatalog.POSITION.max());
        };
    }

    /** @return vrai si la grandeur peut parcourir cette plage */
    public boolean accepts(Range range) {
        Range limits = limits();
        double low = Math.min(range.from(), range.to());
        double high = Math.max(range.from(), range.to());
        return low >= limits.from() && high <= limits.to()
                && high - low >= MIN_SPAN_REL * Math.max(Math.abs(low), Math.abs(high)) && low < high;
    }

    /**
     * Plage proposée : celle que le composant couvre déjà. Une source continue va de 0 à sa valeur, un sinus d'une
     * crête à l'autre. Réglée à zéro, une source va jusqu'à l'alimentation, des deux côtés si la carte a deux rails :
     * un trigger centré sur 0 V ne basculerait pas autrement.
     *
     * @param supply alimentation de la carte, pour une source réglée à zéro
     */
    public Range defaultRange(BoardSupply supply) {
        double nominalV = supply.nominalV();
        return switch (kind) {
            case VOLTAGE -> switch (role()) {
                case SUPPLY -> new Range(0.0, nominalV);
                case INPUT -> new Range(0.0, supply.signalV(nominalV));
                default -> generatorRange(new Range(supply.hasNegativeRail() ? -nominalV : 0.0, nominalV));
            };
            case CURRENT -> fromZero(value("amps"), new Range(0.0, DEFAULT_CURRENT_A));
            case RESISTANCE -> {
                ParamSpec ohms = param("ohms");
                yield new Range(Math.max(ohms.min(), part.value(ohms) / RESISTANCE_SPAN),
                        Math.min(ohms.max(), part.value(ohms) * RESISTANCE_SPAN));
            }
            case POSITION, LOOP -> new Range(0.0, 1.0);
        };
    }

    private Range generatorRange(Range rails) {
        return switch (part.kind()) {
            case "dc_source" -> fromZero(value("volts"), rails);
            case "pulse_source" -> value("low") != value("high") ? new Range(value("low"), value("high"))
                    : fromZero(value("high"), rails);
            default -> { // sinus et jack
                double offsetV = value("offset");
                double amplitudeV = value("amplitude");
                yield amplitudeV > 0.0 ? new Range(offsetV - amplitudeV, offsetV + amplitudeV)
                        : fromZero(offsetV, rails);
            }
        };
    }

    private static Range fromZero(double value, Range otherwise) {
        return value != 0.0 ? new Range(0.0, value) : otherwise;
    }

    /**
     * Plage proposée pour une famille de courbes. Une source qui part de zéro saute cette valeur : pour un transistor,
     * I_B = 0 ne donne qu'une courbe couchée sur l'axe.
     */
    public Range defaultFamily(BoardSupply supply, int count) {
        Range range = defaultRange(supply);
        return range.from() == 0.0 && (kind == Kind.VOLTAGE || kind == Kind.CURRENT)
                ? new Range(range.to() / count, range.to()) : range;
    }

    private ParamSpec param(String key) {
        return ComponentCatalog.find(part.kind()).orElseThrow().params().stream()
                .filter(each -> each.key().equals(key)).findFirst().orElseThrow();
    }

    private double value(String key) {
        return part.value(param(key));
    }
}
