package eu.teovidal.siliciumcraft.sim.cpu.cert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.InstrClass;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuBuilder.Option;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;

/**
 * Le banc éprouvé sur un vrai processeur en portes. Par défaut, chaque processeur fautif reprend au test qui
 * doit le prendre ; « -PslowTests » les joue depuis le début, ce qui prouve que c'est bien le premier échec.
 */
class CertificationRunTest {

    private static final ChipKey CHIP = new ChipKey("cpu-de-test", Lithography.T2);
    private static final long SEED = 1;
    private static final int RANDOM = CertificationRun.SUITE.size();

    private static CertificationRun run(Netlist netlist, Checkpoint from) {
        return new CertificationRun(netlist, "Essai", CHIP, SEED, from);
    }

    private static Checkpoint at(String test) {
        Checkpoint start = Checkpoint.START;
        int index = test.equals(CertificationRun.RANDOM_TEST) ? RANDOM : CertificationRun.SUITE.indexOf(test);
        return new Checkpoint(index, start.cyclesPerClass(), start.countPerClass(), 0, 0);
    }

    private static CertificationReport finish(CertificationRun run) {
        return run.advance(Integer.MAX_VALUE).orElseThrow();
    }

    private static CpuCertificate certified(CertificationReport report) {
        return assertInstanceOf(CertificationReport.Certified.class, report, report::toString).certificate();
    }

    private static double cycles(CpuCertificate certificate, InstrClass family) {
        return (double) certificate.spec().cycles().of(family) / CycleCosts.ONE;
    }

    @Test
    @DisplayName("Un RV32I monocycle est certifié, et la reprise d'un point intermédiaire donne le même verdict")
    void certifiesASingleCycleProcessorAndResumes() {
        Netlist netlist = CpuBuilder.build();
        CertificationRun whole = run(netlist, Checkpoint.START);
        Checkpoint middle = null;
        int calls = 0;
        long start = System.nanoTime();
        // De petites tranches : le calcul s'interrompt au milieu des cycles, et même d'une date.
        while (whole.advance(50_000).isEmpty()) {
            calls++;
            if (middle == null && whole.checkpoint().nextTest() == CertificationRun.SUITE.indexOf("sw")) {
                middle = whole.checkpoint();
            }
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        CpuCertificate certificate = certified(finish(whole));
        System.out.printf("Certification : %d portes, %.1f s, %d événements et évaluations (%.0f ns chacun), "
                        + "période %d ps, %s%n", netlist.gates().size(), seconds, whole.totalWork(),
                seconds * 1e9 / whole.totalWork(), whole.periodPs(), certificate.spec());

        assertTrue(calls > 100);
        assertEquals(1.0, whole.progress());
        assertEquals(CHIP, certificate.chip());
        assertEquals("Essai", certificate.spec().name());
        for (InstrClass family : InstrClass.values()) {
            assertEquals(1.0, cycles(certificate, family), family.name());
        }
        // Le chemin d'un LW passe par les deux mémoires : 150 ns + 70 ns, plus la logique et la marge.
        long period = certificate.spec().timing().periodPs(MacroSpec.memory(MacroKind.ROM).accessPs(Lithography.T2),
                MacroSpec.memory(MacroKind.RAM).accessPs(Lithography.T2));
        assertEquals(period, whole.periodPs());
        assertTrue(certificate.spec().timing().viaBothPs() > 0 && period > 220_000, "période " + period);
        assertTrue(certificate.spec().energyPerCycleJ() > 0 && certificate.spec().staticPowerW() > 0);
        assertEquals(new CertificationReport.Certified(certificate), finish(run(netlist, middle)));
    }

    @Test
    @DisplayName("Pipeline : un saut pris coûte un cycle, compté au saut")
    void measuresAPipeline() {
        CpuCertificate certificate = certified(finish(run(CpuBuilder.build(Option.PIPELINE), at("sw"))));
        assertEquals(1.0, cycles(certificate, InstrClass.ALU));
        assertEquals(1.0, cycles(certificate, InstrClass.STORE));
        assertEquals(1.0, cycles(certificate, InstrClass.BRANCH_NOT_TAKEN));
        assertEquals(2.0, cycles(certificate, InstrClass.BRANCH_TAKEN));
    }

    @Test
    @DisplayName("Deux cycles, écriture avant la fin de l'instruction : certifié")
    void acceptsAStoreBeforeItsRetire() {
        CpuCertificate certificate = certified(finish(run(CpuBuilder.build(Option.TWO_CYCLES), at("sw"))));
        for (InstrClass family : InstrClass.values()) {
            assertEquals(2.0, cycles(certificate, family), family.name());
        }
    }

    /** Défaut, test qui le prend le premier, champ signalé. */
    static Stream<Arguments> mutants() {
        return Stream.of(
                Arguments.of(Option.SRA_AS_SRL, "lui", Field.VALUE),
                Arguments.of(Option.WRITABLE_X0, "add", Field.VALUE),
                Arguments.of(Option.LB_WITHOUT_SIGN, "lb", Field.VALUE),
                Arguments.of(Option.LH_WITHOUT_SIGN, "ld_st", Field.VALUE),
                Arguments.of(Option.BLTU_SIGNED, "bgeu", Field.RD),
                Arguments.of(Option.SLTU_SIGNED, "sltiu", Field.VALUE),
                Arguments.of(Option.SB_WRONG_ENABLE, "ld_st", Field.STORE_ENABLE),
                Arguments.of(Option.SB_WRONG_LANE, "ld_st", Field.STORE_DATA),
                Arguments.of(Option.AUIPC_WITHOUT_PC, "auipc", Field.VALUE),
                Arguments.of(Option.NEVER_HALTS, "simple", Field.HALT),
                Arguments.of(Option.FENCE_HALTS, "fence", Field.HALT),
                Arguments.of(Option.NEVER_RETIRES, "simple", Field.STUCK),
                Arguments.of(Option.RESET_IGNORED, "simple", Field.UNDEFINED),
                Arguments.of(Option.LATE_STORE, "fence", Field.STORE_ENABLE),
                // Ces deux-là passent toute la suite rv32ui : seul le programme aléatoire les prend.
                Arguments.of(Option.JALR_WITHOUT_MASK, "random", Field.VALUE),
                Arguments.of(Option.NO_X9, "random", Field.UNDEFINED));
    }

    private static Netlist mutant(Option option) {
        return option == Option.LATE_STORE
                ? CpuBuilder.build(Option.TWO_CYCLES, option) : CpuBuilder.build(option);
    }

    private static void assertRefused(Option option, String test, Field field, CertificationReport report) {
        CertificationReport.Failed failed = assertInstanceOf(CertificationReport.Failed.class, report,
                () -> option + " : " + report);
        assertEquals(test, failed.test(), () -> option + " : " + failed);
        assertEquals(field, failed.field(), () -> option + " : " + failed);
    }

    @ParameterizedTest(name = "{0} : {1}, {2}")
    @MethodSource("mutants")
    @DisplayName("Processeurs fautifs, au test qui doit les prendre")
    void refusesMutants(Option option, String test, Field field) {
        assertRefused(option, test, field, finish(run(mutant(option), at(test))));
    }

    @Tag("slow")
    @ParameterizedTest(name = "{0} : {1}, {2}")
    @MethodSource("mutants")
    @DisplayName("Processeurs fautifs, depuis le début : c'est bien le premier échec")
    void refusesMutantsFromTheStart(Option option, String test, Field field) {
        assertRefused(option, test, field, finish(run(mutant(option), Checkpoint.START)));
    }

    @Test
    @Tag("slow")
    @DisplayName("Pipeline et deux cycles : certification complète")
    void certifiesTheOtherArchitectures() {
        certified(finish(run(CpuBuilder.build(Option.PIPELINE), Checkpoint.START)));
        certified(finish(run(CpuBuilder.build(Option.TWO_CYCLES), Checkpoint.START)));
    }

    @Test
    @DisplayName("Une porte lente de plus : acceptée à sa période, manquée à celle du processeur sans elle")
    void provesThePeriodBySimulation() {
        CertificationRun good = run(CpuBuilder.build(), at("lw"));
        good.advance(1);
        Netlist slow = CpuBuilder.build(Option.SLOW_LOAD_GATE);

        CertificationRun own = run(slow, at("lw"));
        while (own.checkpoint().nextTest() == at("lw").nextTest()) {
            assertTrue(own.advance(100_000).isEmpty(), "refusé à sa propre période");
        }
        assertTrue(own.periodPs() > good.periodPs() + CpuBuilder.SLOW_GATE_PS / 2);

        CertificationRun forced = run(slow, at("lw"));
        forced.forcePeriodPs(good.periodPs());
        assertRefused(Option.SLOW_LOAD_GATE, "lw", Field.VALUE, finish(forced));
    }

    @Test
    @DisplayName("Horloge à travers une porte, verrou, boucle par une mémoire : refusés avant tout essai")
    void refusesUnsupportedCircuits() {
        List.of(Arguments.of(Option.CLOCK_THROUGH_GATE, ErcIssue.Code.CPU_CLOCK),
                        Arguments.of(Option.LATCH, ErcIssue.Code.CPU_LATCH),
                        Arguments.of(Option.LOOP_THROUGH_ROM, ErcIssue.Code.CPU_LOOP),
                        Arguments.of(Option.WRITE_DATA_FROM_READ_DATA, ErcIssue.Code.CPU_LOOP))
                .forEach(arguments -> {
                    Option option = (Option) arguments.get()[0];
                    CertificationReport report = finish(run(CpuBuilder.build(option), Checkpoint.START));
                    CertificationReport.Refused refused =
                            assertInstanceOf(CertificationReport.Refused.class, report, option::name);
                    assertEquals(arguments.get()[1], refused.issue().code(), option.name());
                });
    }

    @Test
    @DisplayName("Programme aléatoire : même graine, même programme, et le processeur de référence le termine")
    void generatesRandomPrograms() {
        for (long seed = 0; seed < 200; seed++) {
            byte[] image = RandomProgram.generate(seed); // vérifie lui-même qu'il se termine par ECALL
            assertEquals(RandomProgram.DATA_ADDRESS + RandomProgram.DATA_BYTES, image.length);
        }
        assertTrue(java.util.Arrays.equals(RandomProgram.generate(7), RandomProgram.generate(7)));
        assertTrue(!java.util.Arrays.equals(RandomProgram.generate(7), RandomProgram.generate(8)));
    }
}
