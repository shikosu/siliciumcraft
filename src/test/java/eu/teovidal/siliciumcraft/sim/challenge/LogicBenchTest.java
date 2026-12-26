package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Broken;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.Rule;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeFailure.WrongOutput;
import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicPen.Net;
import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicReferences;
import eu.teovidal.siliciumcraft.sim.challenge.reference.ReferenceGates;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;

/** Ce que le banc logique refuse, et ce qu'il en dit. */
class LogicBenchTest {

    private static final GateModel LATCH = new GateModel(new UUID(9, 1), "LATCH", GateType.D_LATCH, 2,
            GateSpecs.clocked(5_000, 10_000, 1.0e-10, 1.0e-8, 50), new Bom(Map.of("nmos", 8, "pmos", 8)));
    private static final GateModel TRI_STATE = new GateModel(new UUID(9, 2), "TRI", GateType.TRI_STATE, 2,
            GateSpecs.combinational(5_000, 1.0e-10, 1.0e-8, 50), new Bom(Map.of("nmos", 4, "pmos", 4)));

    private static ChallengeVerdict run(String challenge, LogicDesign design) {
        return ChallengeBench.run(ChallengeCatalog.find(challenge).orElseThrow(), design, 7);
    }

    private static <T extends ChallengeFailure> T failure(Class<T> type, ChallengeVerdict verdict) {
        return assertInstanceOf(type, assertInstanceOf(ChallengeVerdict.Failed.class, verdict).failure());
    }

    private static void assertBroken(Rule rule, String detail, ChallengeVerdict verdict) {
        assertEquals(new Broken(rule, detail), failure(Broken.class, verdict));
    }

    /** Un additionneur complet dont la retenue est au choix. */
    private interface Carry {
        Net of(LogicPen pen, Net a, Net b, Net carry);
    }

    private static LogicDesign adderWith(LogicPen d, Carry carry) {
        Net a = d.in("A");
        Net b = d.in("B");
        Net c = d.in("CIN");
        d.out("S", d.xor(d.xor(a, b), c));
        d.out("COUT", carry.of(d, a, b, c));
        return d.design("FA");
    }

    @Test
    @DisplayName("Une seule combinaison fausse suffit ; le message dit laquelle")
    void wrongCaseIsNamed() {
        ChallengeVerdict verdict = run("full_adder", adderWith(new LogicPen(), (d, a, b, c) -> d.and(a, b)));
        assertEquals(new WrongOutput(WrongOutput.NO_CYCLE, "A=0 B=1 CIN=1", "S=0 COUT=1", "S=0 COUT=0"),
                failure(WrongOutput.class, verdict));
    }

    @Test
    @DisplayName("Un circuit qui n'est faux que pour une combinaison sur 131 072 est pris")
    void rareCaseIsFound() {
        // Un produit de tous les bits, mélangé à la retenue : faux seulement pour 255 + 255 + 1.
        LogicPen trap = new LogicPen(LogicReferences.adder().chips().getFirst());
        Net[] x = trap.in("A", 8);
        Net[] y = trap.in("B", 8);
        Net carry = trap.in("CIN");
        Net all = trap.and(trap.and(trap.all(x), trap.all(y)), carry);
        Net[] sum = new Net[8];
        for (int i = 0; i < 8; i++) {
            Map<String, Net> cell = trap.chip("FA", x[i], y[i], carry);
            sum[i] = cell.get("S");
            carry = cell.get("COUT");
        }
        trap.out("S", sum);
        trap.out("COUT", trap.xor(carry, all));
        assertEquals("A=255 B=255 CIN=1", failure(WrongOutput.class, run("adder", trap.design("TRAP"))).inputs());
    }

    @Test
    @DisplayName("Ports : nom, largeur et sens exacts ; une sortie de plus est permise, pas une entrée")
    void portsAreChecked() {
        LogicPen d = new LogicPen();
        d.out("SEG", d.in("D", 3));
        assertBroken(Rule.MISSING_PORTS, "D[4], SEG[7]", run("seven_segments", d.design("NARROW")));

        LogicPen more = new LogicPen();
        more.out("TEST", more.and(more.constant(1), more.constant(1)));
        assertInstanceOf(ChallengeVerdict.Passed.class, run("full_adder", adderWith(more, LogicBenchTest::carry)));

        LogicPen extra = new LogicPen();
        extra.out("TEST", extra.not(extra.in("MODE")));
        assertBroken(Rule.EXTRA_INPUTS, "MODE", run("full_adder", adderWith(extra, LogicBenchTest::carry)));
    }

    private static Net carry(LogicPen d, Net a, Net b, Net c) {
        return d.or(d.and(a, b), d.and(c, d.or(a, b)));
    }

    @Test
    @DisplayName("Combinatoire : ni mémoire, ni boucle")
    void combinationalHasNoState() {
        ChallengeVerdict memory = run("full_adder", adderWith(new LogicPen().with(LATCH),
                (d, a, b, c) -> d.gate(LATCH, carry(d, a, b, c), d.constant(1))));
        assertEquals(Rule.HAS_MEMORY, failure(Broken.class, memory).rule());
        ChallengeVerdict loop = run("full_adder", adderWith(new LogicPen(), (d, a, b, c) -> {
            Net q = d.net(1);
            d.drive(q, ReferenceGates.OR, carry(d, a, b, c), d.and(q, d.constant(0)));
            return q;
        }));
        assertEquals(Rule.LOOP, failure(Broken.class, loop).rule());
    }

    @Test
    @DisplayName("Une sortie en l'air ou en conflit est fausse, et se lit Z ou X")
    void undefinedOutputsFail() {
        ChallengeVerdict floating = run("full_adder", adderWith(new LogicPen().with(TRI_STATE),
                (d, a, b, c) -> d.gate(TRI_STATE, d.constant(1), carry(d, a, b, c))));
        assertEquals("S=0 COUT=Z", failure(WrongOutput.class, floating).obtained());

        ChallengeVerdict conflict = run("full_adder", adderWith(new LogicPen().with(TRI_STATE), (d, a, b, c) -> {
            Net carry = carry(d, a, b, c);
            Net bus = d.net(1);
            d.drive(bus, TRI_STATE, carry, d.constant(1));
            d.drive(bus, TRI_STATE, a, d.constant(1));
            return bus;
        }));
        assertEquals("X", failure(WrongOutput.class, conflict).obtained().split("COUT=")[1]);
    }

    @Test
    @DisplayName("Séquentiel : bascules D seulement, et l'horloge y va tout droit")
    void clockRules() {
        LogicPen gated = new LogicPen();
        Net clock = gated.clock("CLK", 1_000_000);
        Net run = gated.not(gated.in("RESET"));
        Net data = gated.in("D");
        Net[] crc = gated.bits(8);
        for (Net bit : crc) {
            gated.flipFlop(bit, gated.and(data, run), gated.and(clock, run));
        }
        gated.out("CRC", crc);
        assertEquals(Rule.CLOCK, failure(Broken.class, run("crc8", gated.design("GATED"))).rule());

        LogicPen latched = new LogicPen().with(LATCH);
        Net enable = latched.clock("CLK", 1_000_000);
        Net on = latched.not(latched.in("RESET"));
        Net in = latched.in("D");
        Net[] q = latched.bits(8);
        for (Net bit : q) {
            latched.drive(bit, LATCH, latched.and(in, on), enable);
        }
        latched.out("CRC", q);
        assertEquals(Rule.LATCH, failure(Broken.class, run("crc8", latched.design("LATCHED"))).rule());
    }

    @Test
    @DisplayName("Un compteur qui ignore EN : le cycle, les entrées, l'attendu et l'obtenu")
    void sequentialFailureNamesTheCycle() {
        LogicPen d = new LogicPen();
        Net clock = d.clock("CLK", 1_000_000);
        Net run = d.not(d.in("RESET"));
        d.not(d.in("EN"));
        Net[] q = d.bits(4);
        Net step2 = d.and(q[0], q[1]);
        Net[] toggle = {d.constant(1), d.and(q[0], d.not(q[3])), step2,
                d.or(d.and(step2, q[2]), d.and(q[0], q[3]))};
        for (int i = 0; i < 4; i++) {
            d.flipFlop(q[i], d.and(d.xor(q[i], toggle[i]), run), clock);
        }
        d.out("Q", q);
        d.out("CO", d.and(q[3], q[0]));
        WrongOutput wrong = failure(WrongOutput.class, run("decade_counter", d.design("FREE")));
        assertTrue(wrong.cycle() > 0);
        assertEquals("RESET=0 EN=0", wrong.inputs());
        assertTrue(wrong.expected().matches("Q=\\d CO=[01]") && !wrong.expected().equals(wrong.obtained()));
    }

    /**
     * Un autre récepteur série que celui de référence : un registre à décalage de dix bits, au repos à 1, où le bit de
     * départ avance jusqu'au bout. La bascule qui échantillonne RX n'est pas remise à zéro.
     *
     * @param misread octet toujours lu de travers ; −1 pour un circuit juste
     */
    private static LogicDesign shiftReceiver(int misread) {
        LogicPen d = new LogicPen();
        Net clock = d.clock("CLK", 1_000_000);
        Net run = d.not(d.in("RESET"));
        Net line = d.net(1);
        d.flipFlop(line, d.in("RX"), clock);
        Net busy = d.net(1);
        Net[] phase = d.bits(3);
        Net[] shift = d.bits(10);
        Net three = d.and(phase[0], phase[1]);
        d.flipFlop(phase[0], d.and(busy, d.not(phase[0])), clock);
        d.flipFlop(phase[1], d.and(busy, d.xor(phase[1], phase[0])), clock);
        d.flipFlop(phase[2], d.and(busy, d.xor(phase[2], three)), clock);
        Net middle = d.all(busy, d.not(phase[2]), three);
        for (int i = 0; i < 10; i++) {
            Net next = d.mux(middle, shift[i], i == 9 ? line : shift[i + 1]);
            d.flipFlop(shift[i], d.nand(busy, d.not(next)), clock);
        }
        Net done = d.and(busy, d.not(shift[0]));
        Net glitch = d.all(middle, line, d.all(shift));
        d.flipFlop(busy, d.and(run, d.mux(busy, d.not(line), d.not(d.or(done, glitch)))), clock);
        Net[] data = new Net[8];
        System.arraycopy(shift, 1, data, 0, 8);
        if (misread >= 0) {
            Net[] match = new Net[8];
            for (int i = 0; i < 8; i++) {
                match[i] = (misread >> i & 1) == 1 ? data[i] : d.not(data[i]);
            }
            data[0] = d.xor(data[0], d.all(match));
        }
        d.out("DATA", data);
        d.out("VALID", d.and(done, shift[9]));
        return d.design("RX2");
    }

    @Test
    @DisplayName("Un récepteur juste passe avec toutes les graines, le même avec un octet faux jamais")
    void serialTrialsAreFair() {
        Challenge challenge = ChallengeCatalog.find("serial_receiver").orElseThrow();
        for (long seed = 1; seed <= 20; seed++) {
            assertInstanceOf(ChallengeVerdict.Passed.class, ChallengeBench.run(challenge, shiftReceiver(-1), seed));
            failure(WrongOutput.class, ChallengeBench.run(challenge, shiftReceiver(0x5A), seed));
        }
    }

    @Test
    @DisplayName("Un plafond de calcul, et un essai qui s'interrompt")
    void workIsBounded() {
        Challenge adder = ChallengeCatalog.find("adder").orElseThrow();
        assertBroken(Rule.OVERWORKED, "", ChallengeBench.run(adder, LogicReferences.adder(), 1, 10_000));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> run("adder", LogicReferences.adder()));
        } finally {
            assertTrue(Thread.interrupted());
        }
    }

    @Test
    @DisplayName("Graver un sous-circuit ne change aucune mesure")
    void siliconDoesNotHelp() {
        LogicDesign adder = LogicReferences.adder();
        LogicDesign etched = new LogicDesign(adder.sheet(), adder.chips(), adder.gateModels(),
                Map.of("FA", Lithography.values()[Lithography.values().length - 1]));
        assertEquals(run("adder", adder), run("adder", etched));
    }

    @Test
    @DisplayName("Un plan incomplet est refusé avec le défaut du dessin")
    void brokenSheetIsRefused() {
        LogicPen d = new LogicPen();
        Net dangling = d.net(1);
        ChallengeVerdict verdict = run("full_adder", adderWith(d, (pen, a, b, c) -> pen.or(a, dangling)));
        assertEquals(ErcIssue.Code.UNDRIVEN, failure(ChallengeFailure.Refused.class, verdict).issue().code());
    }
}
