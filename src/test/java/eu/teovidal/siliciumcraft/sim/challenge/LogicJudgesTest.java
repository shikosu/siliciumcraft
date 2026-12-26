package eu.teovidal.siliciumcraft.sim.challenge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Les arbitres eux-mêmes, devant des circuits écrits en Java. */
class LogicJudgesTest {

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

    /** Récepteur série au cycle près, avec des défauts au choix. */
    private static final class Receiver {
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
            if (reset == 1) {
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
            return new int[] {data, valid};
        }
    }

    private static boolean accepts(Receiver receiver, long seed) {
        LogicSpec.Judge judge = new LogicJudges.SerialReceiver(seed);
        for (int cycle = 0; cycle < 40_000; cycle++) {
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
}
