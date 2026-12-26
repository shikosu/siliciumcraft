package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;

/** Arbitres des défis séquentiels : le modèle de chaque circuit, écrit en Java. */
final class LogicJudges {

    private LogicJudges() {
    }

    /** @return les nombres de 0 à {@code count} − 1, mélangés */
    private static Deque<Integer> shuffled(int count, SplittableRandom random) {
        List<Integer> numbers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) { // mélange de Fisher et Yates
            numbers.add(random.nextInt(i + 1), i);
        }
        return new ArrayDeque<>(numbers);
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

    /**
     * Compteur de 0 à 9. Entrées : RESET, EN ; sorties : Q, CO.
     *
     * <p>L'essai commence par une tournée des 40 cas, dans le désordre : chacun des dix états avec chaque valeur de
     * RESET et de EN. La suite est tirée au hasard.
     */
    static final class DecadeCounter implements LogicSpec.Judge {
        /** Une remise à zéro tous les 40 cycles en moyenne : le compteur a le temps de faire plusieurs tours. */
        private static final int CYCLES_PER_RESET = 40;
        /** Il compte trois cycles sur quatre. */
        private static final int ENABLE_CHANCES = 4;
        private static final int STATES = 10;
        /** Entrées possibles dans un état : RESET et EN, à 0 ou à 1. */
        private static final int INPUTS = 4;

        private final SplittableRandom random;
        /** Cas de la tournée qui restent à jouer, « état·4 + RESET·2 + EN ». */
        private final Deque<Integer> cases;
        private boolean started;
        /** État où sera le compteur quand il recevra la prochaine entrée, et celui du dernier front jugé. */
        private int planned;
        private int count;

        DecadeCounter(long seed) {
            random = new SplittableRandom(seed);
            cases = shuffled(STATES * INPUTS, random);
        }

        @Override
        public int[] nextInputs() {
            int[] inputs = {0, 1}; // un pas vers l'état du prochain cas : dix au plus, donc 400 pour la tournée
            if (!started) {
                inputs[0] = 1;
                started = true;
            } else if (cases.isEmpty()) {
                inputs[0] = random.nextInt(CYCLES_PER_RESET) == 0 ? 1 : 0;
                inputs[1] = random.nextInt(ENABLE_CHANCES) == 0 ? 0 : 1;
            } else if (cases.peek() / INPUTS == planned) {
                int inputCase = cases.remove() % INPUTS;
                inputs[0] = inputCase >>> 1;
                inputs[1] = inputCase & 1;
            }
            planned = after(planned, inputs);
            return inputs;
        }

        private static int after(int count, int[] inputs) {
            return inputs[0] == 1 ? 0 : (count + inputs[1]) % STATES;
        }

        @Override
        public Optional<int[]> judge(int[] inputs, int[] outputs) {
            count = after(count, inputs);
            return compare(outputs, count, count == STATES - 1 ? 1 : 0);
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
     * L'horloge de l'émetteur s'écarte de celle du récepteur de 2 % au plus. Les 256 octets passent dans le désordre,
     * puis de nouveau : un essai de 40 000 cycles en envoie environ 360. Le banc glisse aussi trois ennuis, dont aucun
     * ne doit donner de VALID : un parasite d'un cycle, un octet sans bit d'arrêt, suivi d'une remise à zéro, et un octet interrompu
     * par une remise à zéro, que RX soit alors à 0 ou à 1.
     */
    static final class SerialReceiver implements LogicSpec.Judge {
        private static final int CYCLES_PER_BIT = 8;
        private static final int DATA_BITS = 8;
        private static final double MAX_DRIFT = 0.02;
        /** Silence après une remise à zéro ou un parasite, en cycles. */
        private static final int QUIET_CYCLES = 16;
        /** Plus long silence entre deux octets, en cycles ; il est nul une fois sur deux. */
        private static final int MAX_GAP_CYCLES = 30;
        /** Une trame sur douze pour chacun des trois ennuis. */
        private static final int TROUBLE_CHANCES = 12;
        private static final int GLITCH = 0;
        private static final int BROKEN = 1;
        private static final int INTERRUPTED = 2;
        /** Silence après un octet interrompu : un récepteur qui ignore RESET a le temps d'annoncer le sien. */
        private static final int FRAME_CYCLES = CYCLES_PER_BIT * (DATA_BITS + 2);

        /** Octet attendu entre deux cycles, bornes comprises. */
        private record Awaited(int data, int from, int to) {
        }

        private final SplittableRandom random;
        /** Entrées à venir, « RESET·2 + RX ». */
        private final Deque<Integer> stimulus = new ArrayDeque<>();
        private final Deque<Awaited> awaited = new ArrayDeque<>();
        /** Octets de la tournée en cours qui restent à envoyer. */
        private Deque<Integer> bytes = new ArrayDeque<>();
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
                switch (random.nextInt(TROUBLE_CHANCES)) {
                    case GLITCH -> {
                        put(0, 0, 1);
                        put(0, 1, QUIET_CYCLES);
                    }
                    case BROKEN -> {
                        send(random.nextInt(1 << DATA_BITS) << 1, DATA_BITS + 2); // arrêt à 0
                        reset();
                    }
                    case INTERRUPTED -> interrupted();
                    default -> frame();
                }
            }
            int next = stimulus.remove();
            return new int[] {next >>> 1, next & 1};
        }

        /**
         * Envoie des bits à la vitesse d'un émetteur tirée au hasard.
         *
         * @param levels bits à envoyer, le premier en poids faible ; le bit de départ est un 0
         * @return cycle où commence le dernier bit
         */
        private int send(int levels, int bits) {
            int start = written;
            int last = start;
            double bitCycles = CYCLES_PER_BIT * (1.0 + MAX_DRIFT * (2.0 * random.nextDouble() - 1.0));
            for (int bit = 0; bit < bits; bit++) {
                last = written;
                int end = start + (int) Math.round(bitCycles * (bit + 1));
                put(0, levels >>> bit & 1, end - written);
            }
            return last;
        }

        private void frame() {
            if (bytes.isEmpty()) {
                bytes = shuffled(1 << DATA_BITS, random);
            }
            int data = bytes.remove();
            int stop = send(data << 1 | 1 << DATA_BITS + 1, DATA_BITS + 2);
            awaited.add(new Awaited(data, stop, written + CYCLES_PER_BIT));
            put(0, 1, random.nextBoolean() ? 0 : random.nextInt(MAX_GAP_CYCLES));
        }

        /**
         * Un octet coupé par RESET après un bit à 1. RESET ne dure qu'un cycle, et RX est de nouveau à 1 juste après :
         * un récepteur qui échantillonne RX sans le remettre à zéro n'y voit qu'un parasite d'un cycle.
         */
        private void interrupted() {
            int sent = 1 + random.nextInt(DATA_BITS);
            send((random.nextInt(1 << DATA_BITS) | 1 << sent - 1) << 1, 1 + sent);
            put(1, random.nextInt(2), 1);
            put(0, 1, FRAME_CYCLES);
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
