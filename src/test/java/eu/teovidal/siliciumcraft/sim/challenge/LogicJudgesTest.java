package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.challenge.LogicSpec.Sequential;

/** Les arbitres eux-mêmes, devant des circuits écrits en Java. */
class LogicJudgesTest {

    private static Sequential trial(String challenge) {
        LogicSpec spec = (LogicSpec) ChallengeCatalog.find(challenge).orElseThrow().spec();
        return (Sequential) spec.behaviour();
    }

    // ---- Compteur ----------------------------------------------------------------------------------

    @Test
    @DisplayName("Compteur : les 40 cas (dix états, RESET, EN) sont joués à chaque essai")
    void everyCaseOfTheCounter() {
        Sequential trial = trial("decade_counter");
        for (long seed = 0; seed < 500; seed++) {
            LogicSpec.Judge judge = trial.judge().apply(seed);
            Set<Integer> seen = new HashSet<>();
            int[] first = judge.nextInputs();
            assertEquals(1, first[0], "le premier front remet à zéro");
            int count = 0;
            for (int cycle = 1; cycle < trial.cycles(); cycle++) {
                int[] inputs = judge.nextInputs();
                seen.add(count << 2 | inputs[0] << 1 | inputs[1]);
                count = inputs[0] == 1 ? 0 : (count + inputs[1]) % 10;
            }
            assertEquals(40, seen.size(), "graine " + seed);
        }
    }

    // ---- CRC ---------------------------------------------------------------------------------------

    @Test
    @DisplayName("CRC-8 : le message « 123456789 » donne 0xF4, la valeur de contrôle publiée")
    void crcCheckValue() {
        int crc = 0;
        for (byte letter : "123456789".getBytes(StandardCharsets.US_ASCII)) {
            for (int bit = 7; bit >= 0; bit--) {
                crc = LogicJudges.Crc8.step(crc, letter >>> bit & 1);
            }
        }
        assertEquals(0xF4, crc);
    }

    // ---- Récepteur série ---------------------------------------------------------------------------

    /** Récepteur série au cycle près, avec des défauts au choix. */
    private static final class Receiver {
        /** Ce que RESET fait vraiment, d'après RESET et RX. */
        private IntBinaryOperator resetWiring = (reset, line) -> reset;
        /** Octet toujours lu de travers ; −1 pour aucun. */
        private int misread = -1;
        private final int sampleAt;
        private final boolean checksStart;
        private final boolean checksStop;
        private int count = -1;
        private int data;
        private int valid;

        Receiver(int sampleAt, boolean checksStart, boolean checksStop) {
            this.sampleAt = sampleAt;
            this.checksStart = checksStart;
            this.checksStop = checksStop;
        }

        int[] clock(int reset, int line) {
            valid = 0;
            if (resetWiring.applyAsInt(reset, line) == 1) {
                count = -1;
            } else if (count < 0) {
                count = line == 0 ? 0 : -1;
            } else {
                count++;
            }
            if (count >= 0 && count % 8 == sampleAt) {
                int bit = count / 8;
                if (bit == 0 && line == 1 && checksStart) {
                    count = -1;
                } else if (bit >= 1 && bit <= 8) {
                    data = data >>> 1 | line << 7;
                } else if (bit == 9) {
                    valid = line == 1 || !checksStop ? 1 : 0;
                    count = -1;
                }
            }
            return new int[] {data == misread ? data ^ 1 : data, valid};
        }
    }

    private static boolean accepts(Receiver receiver, long seed) {
        Sequential trial = trial("serial_receiver");
        LogicSpec.Judge judge = trial.judge().apply(seed);
        for (int cycle = 0; cycle < trial.cycles(); cycle++) {
            int[] inputs = judge.nextInputs();
            if (judge.judge(inputs, receiver.clock(inputs[0], inputs[1])).isPresent()) {
                return false;
            }
        }
        return true;
    }

    @Test
    @DisplayName("Récepteur série : lire au milieu du bit réussit, tricher sur une règle échoue")
    void serialRules() {
        for (long seed = 0; seed < 20; seed++) {
            assertTrue(accepts(new Receiver(3, true, true), seed), "au milieu, un peu tôt");
            assertTrue(accepts(new Receiver(4, true, true), seed), "au milieu");
            assertTrue(!accepts(new Receiver(0, true, true), seed), "au bord du bit");
            assertTrue(!accepts(new Receiver(7, true, true), seed), "à la fin du bit");
            assertTrue(!accepts(new Receiver(4, false, true), seed), "sans filtre des parasites");
            assertTrue(!accepts(new Receiver(4, true, false), seed), "sans contrôle du bit d'arrêt");
        }
    }

    @Test
    @DisplayName("Récepteur série : un seul octet toujours mal lu suffit à échouer")
    void everyByteIsSent() {
        for (int data = 0; data < 256; data++) {
            for (long seed = 0; seed < 4; seed++) {
                Receiver receiver = new Receiver(4, true, true);
                receiver.misread = data;
                assertTrue(!accepts(receiver, seed), "octet " + data + ", graine " + seed);
            }
        }
    }

    @Test
    @DisplayName("Récepteur série : RESET arrive au milieu d'un octet, que RX soit à 0 ou à 1")
    void resetComesInTheMiddleOfAByte() {
        for (long seed = 0; seed < 200; seed++) {
            Receiver whenHigh = new Receiver(4, true, true);
            whenHigh.resetWiring = (reset, line) -> reset & line;
            assertTrue(!accepts(whenHigh, seed), "RESET sans effet quand RX = 0, graine " + seed);
            Receiver whenLow = new Receiver(4, true, true);
            whenLow.resetWiring = (reset, line) -> reset & 1 - line;
            assertTrue(!accepts(whenLow, seed), "RESET sans effet quand RX = 1, graine " + seed);
        }
    }
}
