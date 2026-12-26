package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.SplittableRandom;

/** Arbitres des défis séquentiels : le modèle de chaque circuit, écrit en Java. */
final class LogicJudges {

    private LogicJudges() {
    }

    /** Compare toutes les sorties. */
    private static Optional<int[]> compare(int[] outputs, int... expected) {
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] != ChallengePort.FREE && expected[i] != outputs[i]) {
                return Optional.of(expected);
            }
        }
        return Optional.empty();
    }

    /** Compteur de 0 à 9. Entrées : RESET, EN ; sorties : Q, CO. */
    static final class DecadeCounter implements LogicSpec.Judge {
        /** Une remise à zéro tous les 40 cycles en moyenne : le compteur a le temps de faire plusieurs tours. */
        private static final int CYCLES_PER_RESET = 40;
        /** Il compte trois cycles sur quatre. */
        private static final int ENABLE_CHANCES = 4;

        private final SplittableRandom random;
        private boolean started;
        private int count;

        DecadeCounter(long seed) {
            random = new SplittableRandom(seed);
        }

        @Override
        public int[] nextInputs() {
            boolean reset = !started || random.nextInt(CYCLES_PER_RESET) == 0;
            started = true;
            return new int[] {reset ? 1 : 0, random.nextInt(ENABLE_CHANCES) == 0 ? 0 : 1};
        }

        @Override
        public Optional<int[]> judge(int[] inputs, int[] outputs) {
            count = inputs[0] == 1 ? 0 : (count + inputs[1]) % 10;
            return compare(outputs, count, count == 9 ? 1 : 0);
        }
    }

    /** CRC-8, x⁸ + x² + x + 1, bit de poids fort d'abord, départ à 0. Entrées : RESET, D ; sortie : CRC. */
    static final class Crc8 implements LogicSpec.Judge {
        private static final int POLYNOMIAL = 0x07;
        /** Longueur moyenne d'un message, en bits. */
        private static final int BITS_PER_MESSAGE = 64;

        private final SplittableRandom random;
        private boolean started;
        private int crc;

        Crc8(long seed) {
            random = new SplittableRandom(seed);
        }

        @Override
        public int[] nextInputs() {
            boolean reset = !started || random.nextInt(BITS_PER_MESSAGE) == 0;
            started = true;
            return new int[] {reset ? 1 : 0, random.nextInt(2)};
        }

        @Override
        public Optional<int[]> judge(int[] inputs, int[] outputs) {
            crc = inputs[0] == 1 ? 0 : step(crc, inputs[1]);
            return compare(outputs, crc);
        }

        static int step(int crc, int bit) {
            int shifted = crc << 1 & 0xFF;
            return (crc >>> 7 ^ bit) == 1 ? shifted ^ POLYNOMIAL : shifted;
        }
    }

    /**
     * Récepteur série 8N1 : 8 cycles d'horloge par bit, bit de poids faible d'abord. Entrées : RESET, RX ;
     * sorties : DATA, VALID.
     *
     * <pre>
     *   RX    ──┐start┌─d0─┬─d1─┬ … ┬─d7─┬─stop─────
     *           └─────┘    │    │   │    │
     *   VALID              seul cycle à 1 : ici ▲ … ▲  (du début du bit d'arrêt à 8 cycles après sa fin)
     * </pre>
     *
     * L'horloge de l'émetteur s'écarte de celle du récepteur de 2 % au plus. Le banc glisse aussi des
     * parasites d'un cycle, et des octets sans bit d'arrêt, suivis d'une remise à zéro : aucun des deux ne
     * doit donner de VALID.
     */
    static final class SerialReceiver implements LogicSpec.Judge {
        private static final int CYCLES_PER_BIT = 8;
        private static final int DATA_BITS = 8;
        private static final double MAX_DRIFT = 0.02;
        /** Silence après une remise à zéro ou un parasite, en cycles. */
        private static final int QUIET_CYCLES = 16;
        /** Plus long silence entre deux octets, en cycles ; il est nul une fois sur deux. */
        private static final int MAX_GAP_CYCLES = 30;
        /** Une trame sur huit est remplacée par un parasite, une sur huit perd son bit d'arrêt. */
        private static final int TROUBLE_CHANCES = 8;

        /** Octet attendu entre deux cycles, bornes comprises. */
        private record Awaited(int data, int from, int to) {
        }

        private final SplittableRandom random;
        /** Entrées à venir, « RESET·2 + RX ». */
        private final Deque<Integer> stimulus = new ArrayDeque<>();
        private final Deque<Awaited> awaited = new ArrayDeque<>();
        /** Cycle de la prochaine entrée tirée, et du prochain front jugé. */
        private int written;
        private int judged;

        SerialReceiver(long seed) {
            random = new SplittableRandom(seed);
            reset();
        }

        private void put(int reset, int line, int cycles) {
            for (int i = 0; i < cycles; i++) {
                stimulus.add(reset << 1 | line);
            }
            written += cycles;
        }

        private void reset() {
            put(1, 1, 2);
            put(0, 1, QUIET_CYCLES);
        }

        @Override
        public int[] nextInputs() {
            if (stimulus.isEmpty()) {
                int kind = random.nextInt(TROUBLE_CHANCES);
                if (kind == 0) {
                    put(0, 0, 1);
                    put(0, 1, QUIET_CYCLES);
                } else {
                    frame(kind == 1);
                }
            }
            int next = stimulus.remove();
            return new int[] {next >>> 1, next & 1};
        }

        private void frame(boolean broken) {
            int data = random.nextInt(1 << DATA_BITS);
            int start = written;
            double bitCycles = CYCLES_PER_BIT * (1.0 + MAX_DRIFT * (2.0 * random.nextDouble() - 1.0));
            int levels = data << 1 | (broken ? 0 : 1 << DATA_BITS + 1); // départ à 0, données, arrêt
            for (int bit = 0; bit < DATA_BITS + 2; bit++) {
                int end = start + (int) Math.round(bitCycles * (bit + 1));
                put(0, levels >>> bit & 1, end - written);
            }
            if (broken) {
                reset();
                return;
            }
            int stop = start + (int) Math.round(bitCycles * (DATA_BITS + 1));
            awaited.add(new Awaited(data, stop, written + CYCLES_PER_BIT));
            put(0, 1, random.nextBoolean() ? 0 : random.nextInt(MAX_GAP_CYCLES));
        }

        @Override
        public Optional<int[]> judge(int[] inputs, int[] outputs) {
            int now = judged++;
            Awaited next = awaited.peek();
            if (next == null || now < next.from()) {
                return compare(outputs, ChallengePort.FREE, 0);
            }
            if (outputs[1] == 1) {
                awaited.remove();
                return compare(outputs, next.data(), 1);
            }
            return outputs[1] != 0 || now == next.to()
                    ? Optional.of(new int[] {next.data(), 1}) : Optional.empty();
        }
    }
}
