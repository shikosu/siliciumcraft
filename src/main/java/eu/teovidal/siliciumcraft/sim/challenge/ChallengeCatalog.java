package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge.Level;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengePort.Radix;

/**
 * Tous les défis, du premier pont diviseur à l'UAL. Les mesures de référence sont celles des circuits de
 * {@code sim.challenge.reference} : un test repasse chacun d'eux au banc et compare.
 */
public final class ChallengeCatalog {

    /** Segments de chaque chiffre, a en bit 0 ; le 6 et le 9 ont leur barre. */
    private static final int[] SEGMENTS = {0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F};

    /** Opérations de l'UAL, dans l'ordre des codes. */
    static final int ALU_OPERATIONS = 6;

    /** Expérience d'une première réussite, par niveau : environ 7, 17 et 28 niveaux de joueur. */
    private static final int STARTER_XP = 100;
    private static final int CONFIRMED_XP = 400;
    private static final int EXPERT_XP = 1_200;

    private static final Map<String, Challenge> ALL = new LinkedHashMap<>();

    static {
        // ---- Premiers circuits -------------------------------------------------------------
        analog("loaded_divider", 1, Level.STARTER, STARTER_XP, AnalogSpec.OUTPUT_ONLY, BoardSupply.LOGIC_5V,
                AnalogTrials::loadedDivider,
                Measures.of(Metric.ERROR, 0.0446, Metric.PARTS, 2, Metric.POWER, 0.0172));
        combinational("full_adder", 1, Level.STARTER, STARTER_XP,
                List.of(ChallengePort.in("A", 1), ChallengePort.in("B", 1), ChallengePort.in("CIN", 1),
                        ChallengePort.out("S", 1), ChallengePort.out("COUT", 1)),
                in -> split(in[0] + in[1] + in[2], 1),
                Measures.of(Metric.PARTS, 50, Metric.DELAY, 4.49e-8, Metric.ENERGY, 1.28e-9));
        analog("low_pass", 2, Level.STARTER, STARTER_XP, AnalogSpec.INPUT_AND_OUTPUT, BoardSupply.AUDIO_12V,
                AnalogTrials::lowPass,
                Measures.of(Metric.ERROR, 0.0107, Metric.PARTS, 2, Metric.REJECTION, 20.0));
        combinational("comparator", 1, Level.STARTER, STARTER_XP,
                List.of(ChallengePort.in("A", 4), ChallengePort.in("B", 4), ChallengePort.out("LT", 1),
                        ChallengePort.out("EQ", 1), ChallengePort.out("GT", 1)),
                in -> new int[] {bit(in[0] < in[1]), bit(in[0] == in[1]), bit(in[0] > in[1])},
                Measures.of(Metric.PARTS, 172, Metric.DELAY, 8.63e-8, Metric.ENERGY, 3.09e-9));
        combinational("seven_segments", 1, Level.STARTER, STARTER_XP,
                List.of(ChallengePort.in("D", 4), ChallengePort.out("SEG", 7).in(Radix.BINARY)),
                in -> in[0] < SEGMENTS.length ? new int[] {SEGMENTS[in[0]]} : null,
                Measures.of(Metric.PARTS, 168, Metric.DELAY, 5.22e-8, Metric.ENERGY, 3.06e-9));

        // ---- Circuits confirmés ---------------------------------------------------------------
        analog("schmitt_trigger", 2, Level.CONFIRMED, CONFIRMED_XP, AnalogSpec.INPUT_AND_OUTPUT, BoardSupply.LOGIC_5V,
                AnalogTrials::schmittTrigger,
                Measures.of(Metric.ERROR, 0.0123, Metric.PARTS, 4, Metric.POWER, 3.78e-3));
        sequential("decade_counter", 1, Level.CONFIRMED, CONFIRMED_XP,
                List.of(ChallengePort.in(LogicSpec.CLOCK, 1), ChallengePort.in("RESET", 1),
                        ChallengePort.in("EN", 1), ChallengePort.out("Q", 4), ChallengePort.out("CO", 1)),
                new LogicSpec.Sequential(LogicJudges.DecadeCounter::new, 4_000),
                Measures.of(Metric.PARTS, 318, Metric.FREQUENCY, 8.9e6, Metric.ENERGY, 4.08e-9));
        analog("voltage_reference", 1, Level.CONFIRMED, CONFIRMED_XP, AnalogSpec.OUTPUT_ONLY, BoardSupply.AUDIO_12V,
                AnalogTrials::voltageReference,
                Measures.of(Metric.ERROR, 6.24e-3, Metric.PARTS, 5, Metric.POWER, 0.249));
        combinational("adder", 1, Level.CONFIRMED, CONFIRMED_XP,
                List.of(ChallengePort.in("A", 8), ChallengePort.in("B", 8), ChallengePort.in("CIN", 1),
                        ChallengePort.out("S", 8), ChallengePort.out("COUT", 1)),
                in -> split(in[0] + in[1] + in[2], 8),
                Measures.of(Metric.PARTS, 400, Metric.DELAY, 1.8e-7, Metric.ENERGY, 8.74e-9));
        analog("amplifier", 2, Level.CONFIRMED, CONFIRMED_XP, AnalogSpec.INPUT_AND_OUTPUT, BoardSupply.AUDIO_12V,
                AnalogTrials::amplifier,
                Measures.of(Metric.ERROR, 8.22e-4, Metric.PARTS, 3, Metric.POWER, 0.0412));
        sequential("crc8", 1, Level.CONFIRMED, CONFIRMED_XP,
                List.of(ChallengePort.in(LogicSpec.CLOCK, 1), ChallengePort.in("RESET", 1),
                        ChallengePort.in("D", 1), ChallengePort.out("CRC", 8).in(Radix.HEXADECIMAL)),
                new LogicSpec.Sequential(LogicJudges.Crc8::new, 8_000),
                Measures.of(Metric.PARTS, 466, Metric.FREQUENCY, 1.02e7, Metric.ENERGY, 8.4e-9));

        // ---- Fin de jeu --------------------------------------------------------------------------
        analog("oscillator", 2, Level.EXPERT, EXPERT_XP, AnalogSpec.OUTPUT_ONLY, BoardSupply.LOGIC_5V,
                AnalogTrials::oscillator,
                Measures.of(Metric.ERROR, 0.0156, Metric.PARTS, 8, Metric.POWER, 0.0171));
        combinational("multiplier", 1, Level.EXPERT, EXPERT_XP,
                List.of(ChallengePort.in("A", 4), ChallengePort.in("B", 4), ChallengePort.out("P", 8)),
                in -> new int[] {in[0] * in[1]},
                Measures.of(Metric.PARTS, 696, Metric.DELAY, 2.4e-7, Metric.ENERGY, 1.38e-8));
        analog("band_pass", 2, Level.EXPERT, EXPERT_XP, AnalogSpec.INPUT_AND_OUTPUT, BoardSupply.AUDIO_12V,
                AnalogTrials::bandPass,
                Measures.of(Metric.ERROR, 1.9e-3, Metric.PARTS, 6, Metric.REJECTION, 39.9));
        sequential("serial_receiver", 1, Level.EXPERT, EXPERT_XP,
                List.of(ChallengePort.in(LogicSpec.CLOCK, 1), ChallengePort.in("RESET", 1),
                        ChallengePort.in("RX", 1), ChallengePort.out("DATA", 8).in(Radix.HEXADECIMAL),
                        ChallengePort.out("VALID", 1)),
                new LogicSpec.Sequential(LogicJudges.SerialReceiver::new, 40_000),
                Measures.of(Metric.PARTS, 1_200, Metric.FREQUENCY, 7.83e6, Metric.ENERGY, 6.56e-9));
        combinational("alu", 1, Level.EXPERT, EXPERT_XP,
                List.of(ChallengePort.in("A", 8), ChallengePort.in("B", 8), ChallengePort.in("OP", 3),
                        ChallengePort.out("Y", 8), ChallengePort.out("ZERO", 1)),
                ChallengeCatalog::alu,
                Measures.of(Metric.PARTS, 1_246, Metric.DELAY, 2.5e-7, Metric.ENERGY, 3.07e-8));
    }

    private ChallengeCatalog() {
    }

    // ---- Fonctions attendues ------------------------------------------------------------------------

    /** @return les {@code width} bits de poids faible, puis la retenue */
    private static int[] split(int sum, int width) {
        return new int[] {sum & (1 << width) - 1, sum >>> width};
    }

    private static int bit(boolean value) {
        return value ? 1 : 0;
    }

    private static int[] alu(int[] in) {
        int a = in[0];
        int b = in[1];
        if (in[2] >= ALU_OPERATIONS) {
            return null; // codes 6 et 7 : libres
        }
        int y = switch (in[2]) {
            case 0 -> a + b;
            case 1 -> a - b;
            case 2 -> a & b;
            case 3 -> a | b;
            case 4 -> a ^ b;
            default -> bit(a < b);
        } & 0xFF;
        return new int[] {y, bit(y == 0)};
    }

    // ---- Déclaration -----------------------------------------------------------------------------------

    // La version d'un défi augmente quand son essai ou ses mesures changent : les anciens records ne se comparent plus.

    private static void combinational(String id, int version, Level level, int experience, List<ChallengePort> ports,
                                      LogicSpec.Function function, Measures reference) {
        add(id, version, level, experience, new LogicSpec(ports, new LogicSpec.Combinational(function)),
                List.of(Metric.PARTS, Metric.DELAY, Metric.ENERGY), reference);
    }

    private static void sequential(String id, int version, Level level, int experience, List<ChallengePort> ports,
                                   LogicSpec.Sequential behaviour, Measures reference) {
        add(id, version, level, experience, new LogicSpec(ports, behaviour),
                List.of(Metric.PARTS, Metric.FREQUENCY, Metric.ENERGY), reference);
    }

    private static void analog(String id, int version, Level level, int experience, List<ChallengePort> ports,
                               BoardSupply supply, AnalogSpec.Trial trial, Measures reference) {
        List<Metric> metrics = reference.values().keySet().stream().sorted().toList();
        add(id, version, level, experience, new AnalogSpec(ports, supply, trial), metrics, reference);
    }

    private static void add(String id, int version, Level level, int experience, ChallengeSpec spec,
                            List<Metric> metrics, Measures reference) {
        ALL.put(id, new Challenge(id, version, level, spec, metrics, reference, experience));
    }

    // ---- Lecture -------------------------------------------------------------------------------------------

    /** @return tous les défis, du plus simple au plus difficile */
    public static Collection<Challenge> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    public static Optional<Challenge> find(String id) {
        return Optional.ofNullable(ALL.get(id));
    }
}
