package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

import eu.teovidal.siliciumcraft.sim.board.CompiledLogicBoard;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTiming;
import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.InstrClass;
import eu.teovidal.siliciumcraft.sim.logic.DesignWarning;
import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.NetlistChecker;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.Port;
import eu.teovidal.siliciumcraft.sim.logic.TimingAnalyzer;
import eu.teovidal.siliciumcraft.sim.logic.Wire;
import eu.teovidal.siliciumcraft.sim.logicsheet.PartPath;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.SheetCompiler;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;

/**
 * Banc de certification d'un processeur RV32I en portes logiques : il refuse le plan, ou joue les 41 tests
 * rv32ui puis un programme aléatoire en comparant chaque instruction au processeur de référence, et mesure
 * les performances.
 *
 * <h2>Règles imposées au circuit</h2>
 * <ul>
 *   <li>Ports de {@link CpuPorts#REQUIRED} ; plan intégrable en silicium (CMOS, 208 broches).</li>
 *   <li>Seules les bascules D mémorisent, et {@code clk} va directement à leur horloge, et nulle part
 *       ailleurs : ni horloge divisée, ni validée par une porte.</li>
 *   <li>Aucune boucle sans bascule, mémoires comprises ; les sorties {@code dmem_*} ne dépendent pas de
 *       {@code dmem_rdata} sans passer par une bascule.</li>
 *   <li>{@code reset} est synchrone, maintenu 4 fronts. Les bascules démarrent à X ; les registres x1 à x31
 *       n'ont pas à être remis à zéro, les programmes les écrivent avant de les lire.</li>
 *   <li>Mémoire : lecture asynchrone, écriture au front montant. <b>Exactement un front avec
 *       {@code dmem_we = 1} (et {@code dmem_be ≠ 0}) par instruction de stockage, au plus tard dans le cycle
 *       où elle se termine</b> ; les écritures sont comparées dans l'ordre. Aucune écriture d'une
 *       instruction annulée.</li>
 *   <li>Une écriture donne une adresse de mot (deux bits de poids faible à 0) ; à la lecture, ces deux
 *       bits sont ignorés. La mémoire du banc fait {@value WordMemory#BYTES} octets à partir de 0.</li>
 *   <li>Les sorties {@code debug_*} sont lues en fin de cycle quand {@code debug_retire = 1} ;
 *       {@code debug_data} est ignoré si {@code debug_rd = 0}.</li>
 * </ul>
 *
 * <p>Le calcul se fait par tranches avec {@link #advance}. Il peut durer des dizaines de secondes : à
 * appeler sur un fil à part. Une instance appartient à un seul fil.
 */
public final class CertificationRun {

    /** Version de la suite : à augmenter quand les tests changent, pour invalider les certificats. */
    public static final int SUITE_VERSION = 1;
    /**
     * Travail total permis, en événements et évaluations : environ 90 s à 18 ns l'unité. Un processeur
     * monocycle de 15 700 portes en demande 0,3 milliard.
     */
    public static final long MAX_TOTAL_WORK = 5_000_000_000L;

    /** Nom du programme aléatoire dans un rapport. */
    public static final String RANDOM_TEST = "random";
    /** Programmes rv32ui, du plus élémentaire aux suivants : le premier échec est le plus parlant. */
    static final List<String> SUITE = List.of("simple", "add", "addi", "and", "andi", "auipc", "beq", "bge",
            "bgeu", "blt", "bltu", "bne", "fence", "jal", "jalr", "lb", "lbu", "ld_st", "lh", "lhu", "lui", "lw",
            "or", "ori", "sb", "sh", "sll", "slli", "slt", "slti", "sltiu", "sltu", "sra", "srai", "srl", "srli",
            "st_ld", "sub", "sw", "xor", "xori");
    /** Nombre de programmes joués : la suite, puis le programme aléatoire. */
    public static final int TEST_COUNT = SUITE.size() + 1;

    private static final int ROM = 0;
    private static final int RAM = 1;
    /** Au-delà, la consommation n'a plus de sens : bornes de {@link CpuSpec}. */
    private static final double MAX_ENERGY_J = 0.5;
    private static final double MAX_POWER_W = 500.0;

    private final Lithography tier;
    private final long seed;
    /** Plan à compiler, {@code null} pour un circuit déjà aplati (tests). */
    private final LogicDesign design;
    private Netlist netlist;
    private String name;
    private ChipKey chip;

    private TestBench.Rig rig;
    private CpuTiming timing;
    private long forcedPeriodPs;
    private TestBench bench;
    private CertificationReport report;
    private long totalWork;
    /** Travail au dernier test terminé : le test en cours sera refait après une reprise. */
    private long committedWork;

    private int nextTest;
    private final long[] cycles = new long[InstrClass.values().length];
    private final long[] counts = new long[InstrClass.values().length];
    private double energyJ;

    /**
     * @param design plan du processeur
     * @param tier   finesse de gravure de la puce ; les mémoires du banc sont du même tier
     * @param seed   graine du programme aléatoire, choisie par le serveur
     * @param from   {@link Checkpoint#START}, ou un point de reprise du même plan, tier et graine
     */
    public CertificationRun(LogicDesign design, Lithography tier, long seed, Checkpoint from) {
        this(Objects.requireNonNull(design, "design"), null, null, null, tier, seed, from);
    }

    /** Pour les tests : un circuit déjà compilé, dont les portes ont leurs caractéristiques définitives. */
    CertificationRun(Netlist netlist, String name, ChipKey chip, long seed, Checkpoint from) {
        this(null, netlist, name, chip, chip.tier(), seed, from);
    }

    private CertificationRun(LogicDesign design, Netlist netlist, String name, ChipKey chip, Lithography tier,
                             long seed, Checkpoint from) {
        this.design = design;
        this.netlist = netlist;
        this.name = name;
        this.chip = chip;
        this.tier = Objects.requireNonNull(tier, "tier");
        this.seed = seed;
        this.nextTest = from.nextTest();
        for (int i = 0; i < cycles.length; i++) {
            cycles[i] = from.cyclesPerClass().get(i);
            counts[i] = from.countPerClass().get(i);
        }
        this.energyJ = from.energyJ();
        this.totalWork = from.work();
        this.committedWork = from.work();
    }

    /** Pour les tests : impose une période au lieu de celle de l'analyse, avant le premier calcul. */
    void forcePeriodPs(long periodPs) {
        forcedPeriodPs = periodPs;
    }

    /**
     * Fait avancer la certification.
     *
     * @param work budget de cet appel, en événements et évaluations de portes ; le premier appel compile
     *             aussi le plan, ce qui n'est pas décompté
     * @return le verdict, ou vide s'il reste du travail ; le même verdict aux appels suivants
     */
    public Optional<CertificationReport> advance(int work) {
        if (work < 1) {
            throw new IllegalArgumentException("Budget invalide : " + work);
        }
        if (report == null && rig == null) {
            prepare();
        }
        long spent = 0;
        while (report == null && spent < work) {
            if (nextTest == TEST_COUNT) {
                report = new CertificationReport.Certified(certificate());
                break;
            }
            if (bench == null) {
                bench = new TestBench(rig, testName(nextTest), program(nextTest));
            }
            long before = bench.workCount();
            bench.run(Math.min(work - spent, MAX_TOTAL_WORK - totalWork + 1));
            long done = bench.workCount() - before;
            spent += done;
            totalWork += done;
            if (bench.failure() != null) {
                report = bench.failure();
            } else if (totalWork > MAX_TOTAL_WORK) {
                report = bench.overworked();
            } else if (bench.passed()) {
                commit();
            }
        }
        return Optional.ofNullable(report);
    }

    /** @return le point de reprise du dernier test terminé */
    public Checkpoint checkpoint() {
        return new Checkpoint(nextTest, Arrays.stream(cycles).boxed().toList(),
                Arrays.stream(counts).boxed().toList(), energyJ, committedWork);
    }

    /** @return la part des tests terminés, de 0 à 1 */
    public double progress() {
        return (double) nextTest / TEST_COUNT;
    }

    /** @return événements et évaluations simulés, reprises comprises */
    long totalWork() {
        return totalWork;
    }

    /** @return la période d'horloge du banc, en picosecondes ; après le premier {@link #advance} */
    long periodPs() {
        return rig.periodPs;
    }

    /** @return le nom du test de ce rang, de 0 à {@link #TEST_COUNT} - 1 */
    public static String testName(int test) {
        return test < SUITE.size() ? SUITE.get(test) : RANDOM_TEST;
    }

    private byte[] program(int test) {
        if (test >= SUITE.size()) {
            return RandomProgram.generate(seed);
        }
        String path = "/data/siliciumcraft/rv32ui/" + SUITE.get(test) + ".bin";
        try (InputStream stream = CertificationRun.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Test absent du mod : " + path);
            }
            return stream.readAllBytes();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private void commit() {
        if (nextTest < SUITE.size()) { // les performances se mesurent sur la suite, la même pour tous
            bench.addStatistics(cycles, counts);
            energyJ += bench.switchingEnergyJ();
        }
        nextTest++;
        committedWork = totalWork;
        bench = null;
    }

    // ---- Vérification du plan --------------------------------------------------------

    private void prepare() {
        try {
            if (design != null) {
                Optional<ErcIssue> ports = CpuPorts.check(design);
                if (ports.isPresent()) {
                    report = new CertificationReport.Refused(ports.get());
                    return;
                }
                CompiledLogicBoard.compileDie(design); // câblage, récursion, taille et sortance
                DieReport die = DieReport.of(design); // nom, CMOS, broches
                LogicDesign placed = design.placedOnly();
                netlist = SheetCompiler.compile(placed.withSheet(placed.sheet().withClocksAsInputs()),
                        tier.scale(), false).netlist();
                name = design.sheet().name();
                chip = new ChipKey(die.fingerprint(), tier);
            }
            try {
                check(netlist);
            } catch (ErcException inside) {
                throw localized(inside);
            }
        } catch (ErcException refused) {
            report = new CertificationReport.Refused(refused.issue());
        }
    }

    /** Une porte enfouie dans des sous-circuits se désigne par la pièce de la feuille et son chemin. */
    private ErcException localized(ErcException refused) {
        ErcIssue issue = refused.issue();
        if (design == null || !issue.detail().contains("/")) {
            return refused;
        }
        return new ErcException(PartPath.issue(design, issue.code(), issue.detail(), ""));
    }

    /** La boucle est nommée par une de ses portes, s'il y en a une ; sinon elle passe par une mémoire. */
    private static ErcException loopRefusal(Netlist circuit) {
        return refused(ErcIssue.Code.CPU_LOOP, NetlistChecker.check(circuit).stream()
                .filter(DesignWarning.CombinationalLoop.class::isInstance)
                .map(DesignWarning.CombinationalLoop.class::cast)
                .map(loop -> loop.gates().getFirst().name()).findFirst().orElse(""));
    }

    /** Vérifie l'horloge et les mémorisations, puis calcule les chemins critiques et la période. */
    private void check(Netlist circuit) {
        checkStorage(circuit);
        List<TimingAnalyzer.AsyncMemory> memories = List.of(
                new TimingAnalyzer.AsyncMemory(bits(CpuPorts.IMEM_ADDR), bits(CpuPorts.IMEM_DATA)),
                new TimingAnalyzer.AsyncMemory(bits(CpuPorts.DMEM_ADDR), bits(CpuPorts.DMEM_RDATA)));
        TimingAnalyzer.Arrivals arrivals = TimingAnalyzer.arrivals(circuit, memories, List.of(CpuPorts.RESET))
                .orElseThrow(() -> loopRefusal(circuit));

        long setupPs = arrivals.setupPs();
        long[] worst = {TimingAnalyzer.Arrivals.NONE, TimingAnalyzer.Arrivals.NONE,
            TimingAnalyzer.Arrivals.NONE, TimingAnalyzer.Arrivals.NONE};
        for (int mask = 0; mask < worst.length; mask++) {
            worst[mask] = Math.max(worst[mask], plusSetup(arrivals.atFlipFlops(mask), setupPs));
            for (String port : debugPorts()) {
                worst[mask] = Math.max(worst[mask], plusSetup(arrivals.atOutput(port, mask), setupPs));
            }
            for (String port : writePorts()) {
                long arrival = arrivals.atOutput(port, mask);
                if (arrival == TimingAnalyzer.Arrivals.NONE) {
                    continue;
                }
                if ((mask & 1 << RAM) != 0 && !port.startsWith(CpuPorts.DMEM_ADDR)) {
                    throw refused(ErcIssue.Code.CPU_LOOP, port);
                }
                worst[mask] = Math.max(worst[mask], arrival + setupPs);
                // L'écriture dans la SRAM : un accès de plus après l'adresse et la donnée.
                int written = mask | 1 << RAM;
                worst[written] = Math.max(worst[written], arrival);
            }
        }
        timing = new CpuTiming(Math.max(1, worst[0]), worst[1 << ROM], worst[1 << RAM],
                worst[1 << ROM | 1 << RAM]);
        long romPs = MacroSpec.memory(MacroKind.ROM).accessPs(tier);
        long ramPs = MacroSpec.memory(MacroKind.RAM).accessPs(tier);
        long periodPs = forcedPeriodPs > 0 ? forcedPeriodPs : timing.periodPs(romPs, ramPs);
        rig = new TestBench.Rig(circuit, periodPs, setupPs, romPs, ramPs);
    }

    private static long plusSetup(long arrival, long setupPs) {
        return arrival == TimingAnalyzer.Arrivals.NONE ? arrival : arrival + setupPs;
    }

    private static void checkStorage(Netlist circuit) {
        Wire clock = circuit.inputs().stream().filter(port -> port.name().equals(CpuPorts.CLK))
                .map(Port::wire).findFirst().orElseThrow(() -> refused(ErcIssue.Code.CPU_PORTS, CpuPorts.CLK));
        for (Gate gate : circuit.gates()) {
            if (gate.type() == GateType.D_LATCH || gate.type() == GateType.SR_LATCH) {
                throw refused(ErcIssue.Code.CPU_LATCH, gate.name());
            }
            boolean flipFlop = gate.type() == GateType.D_FLIP_FLOP;
            for (int pin = 0; pin < gate.inputs().size(); pin++) {
                boolean isClockPin = flipFlop && pin == 1;
                if (gate.inputs().get(pin).equals(clock) != isClockPin) {
                    throw refused(ErcIssue.Code.CPU_CLOCK, gate.name());
                }
            }
            if (gate.output().equals(clock)) {
                throw refused(ErcIssue.Code.CPU_CLOCK, gate.name());
            }
        }
        circuit.outputs().stream().filter(port -> port.wire().equals(clock)).findFirst().ifPresent(port -> {
            throw refused(ErcIssue.Code.CPU_CLOCK, port.name());
        });
    }

    private static List<String> bits(String port) {
        return IntStream.range(0, CpuPorts.WORD_BITS).mapToObj(bit -> port + "[" + bit + "]").toList();
    }

    private static List<String> debugPorts() {
        List<String> ports = new ArrayList<>(List.of(CpuPorts.DEBUG_RETIRE, CpuPorts.DEBUG_HALT));
        ports.addAll(bits(CpuPorts.DEBUG_DATA));
        for (int bit = 0; bit < CpuPorts.REGISTER_BITS; bit++) {
            ports.add(CpuPorts.DEBUG_RD + "[" + bit + "]");
        }
        return ports;
    }

    private static List<String> writePorts() {
        List<String> ports = new ArrayList<>(List.of(CpuPorts.DMEM_WE));
        for (int lane = 0; lane < CpuPorts.BYTE_LANES; lane++) {
            ports.add(CpuPorts.DMEM_BE + "[" + lane + "]");
        }
        ports.addAll(bits(CpuPorts.DMEM_ADDR));
        ports.addAll(bits(CpuPorts.DMEM_WDATA));
        return ports;
    }

    private static ErcException refused(ErcIssue.Code code, String detail) {
        return new ErcException(new ErcIssue(code, new GridPoint(0, 0), detail));
    }

    // ---- Certificat ------------------------------------------------------------------

    /** Cycles moyens par famille, bornés de 1 à 64 ; une famille jamais vue prend la moyenne générale. */
    private CpuCertificate certificate() {
        long totalCycles = Math.max(1, Arrays.stream(cycles).sum());
        long totalCount = Math.max(1, Arrays.stream(counts).sum());
        List<Integer> q8 = IntStream.range(0, cycles.length).mapToObj(family -> {
            double mean = counts[family] == 0 ? (double) totalCycles / totalCount
                    : (double) cycles[family] / counts[family];
            return (int) Math.clamp(Math.round(mean * CycleCosts.ONE), CycleCosts.ONE,
                    (long) CycleCosts.MAX_CYCLES * CycleCosts.ONE);
        }).toList();
        CpuSpec spec = new CpuSpec(name, timing, new CycleCosts(q8),
                Math.min(MAX_ENERGY_J, energyJ / totalCycles),
                Math.min(MAX_POWER_W, netlist.staticPowerW()));
        return new CpuCertificate(chip, spec, SUITE_VERSION);
    }
}
