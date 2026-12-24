package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Périphériques de la carte d'entrées-sorties : cinq ports de 32 broches, une liaison série vers le
 * terminal et un compteur de cycles.
 *
 * <pre>
 *   0x00  port 0 : OUT, IN, DIR, REDSTONE          0x40, 0x50, 0x60, 0x70 : ports 1 à 4
 *   0x10  TX        écrire un octet l'envoie au terminal (perdu si la file est pleine)
 *   0x14  RX        bits 0-7 : octet reçu ; bit 8 : donnée prête ; une écriture passe au suivant
 *   0x18  STATUS    bit 0 : place dans TX ; bit 1 : donnée prête dans RX
 *   0x20  CYCLES    compteur 64 bits, poids faible puis poids fort
 *   0x28  FREQUENCY fréquence de l'horloge, en hertz
 * </pre>
 *
 * <p>DIR : un bit à 1 met la broche en sortie. Tout est en entrée à la mise sous tension, comme sur un vrai
 * microcontrôleur : deux cartes neuves reliées par un bus ne se court-circuitent pas.
 */
public final class Peripherals {

    /** Taille de la zone, en octets. */
    static final int SIZE_BYTES = 0x100;
    public static final int PORT_COUNT = 5;

    private static final int OUT = 0x0;
    private static final int IN = 0x4;
    private static final int DIR = 0x8;
    private static final int REDSTONE = 0xC;
    private static final int TX = 0x10;
    private static final int RX = 0x14;
    private static final int STATUS = 0x18;
    private static final int CYCLES_LOW = 0x20;
    private static final int CYCLES_HIGH = 0x24;
    private static final int FREQUENCY = 0x28;

    private static final int RX_READY = 1 << 8;
    private static final int STATUS_TX_ROOM = 1;
    private static final int STATUS_RX_READY = 1 << 1;
    private static final int MAX_REDSTONE = 15;
    private static final int CYCLE_SHIFT = Integer.numberOfTrailingZeros(CycleCosts.ONE);

    /**
     * Débit d'une liaison à 115 200 bauds, 10 bits par octet : 576 octets par tick. La file se vide à chaque
     * tick : elle a donc cette taille.
     */
    public static final int TX_BYTES = 576;
    /** Octets reçus et pas encore lus. */
    public static final int RX_BYTES = 256;

    /**
     * État à sauvegarder. La file d'émission n'y est pas : elle est vidée à chaque tick.
     *
     * @param out        registre OUT de chaque port
     * @param directions registre DIR de chaque port
     * @param redstone   niveau émis par chaque port, de 0 à 15
     * @param received   octets reçus et pas encore lus
     */
    public record State(List<Integer> out, List<Integer> directions, List<Integer> redstone,
                        List<Byte> received) {

        public State {
            out = List.copyOf(out);
            directions = List.copyOf(directions);
            redstone = List.copyOf(redstone);
            received = List.copyOf(received);
            if (out.size() != PORT_COUNT || directions.size() != PORT_COUNT || redstone.size() != PORT_COUNT
                    || received.size() > RX_BYTES
                    || redstone.stream().anyMatch(level -> level < 0 || level > MAX_REDSTONE)) {
                throw new IllegalArgumentException("État de périphériques impossible");
            }
        }
    }

    private final int frequencyHz;
    private final int[] out = new int[PORT_COUNT];
    private final int[] in = new int[PORT_COUNT];
    private final int[] directions = new int[PORT_COUNT];
    private final int[] redstoneOut = new int[PORT_COUNT];
    private final int[] redstoneIn = new int[PORT_COUNT];
    private final byte[] tx = new byte[TX_BYTES];
    private int txCount;
    /** File circulaire : lire un octet ne décale pas les autres. */
    private final byte[] rx = new byte[RX_BYTES];
    private int rxStart;
    private int rxCount;
    private long cyclesQ8;

    public Peripherals(int frequencyHz) {
        this.frequencyHz = frequencyHz;
    }

    public void reset() {
        Arrays.fill(out, 0);
        Arrays.fill(directions, 0);
        Arrays.fill(redstoneOut, 0);
        txCount = 0;
        rxCount = 0;
        cyclesQ8 = 0;
    }

    // ---- Côté processeur --------------------------------------------------------------

    static boolean isClock(int offset) {
        return offset == CYCLES_LOW || offset == CYCLES_HIGH;
    }

    /** @return le numéro du port de cette adresse, ou −1 */
    private static int port(int offset) {
        return offset < TX ? 0 : offset >= 0x40 && offset < 0x80 ? (offset >>> 4) - 3 : -1;
    }

    /** Une adresse sans registre se lit 0. */
    int read(int offset) {
        int port = port(offset);
        if (port >= 0) {
            return switch (offset & 0xC) {
                case OUT -> out[port];
                case IN -> in[port];
                case DIR -> directions[port];
                default -> redstoneIn[port];
            };
        }
        return switch (offset) {
            case RX -> rxCount == 0 ? 0 : RX_READY | rx[rxStart] & 0xFF;
            case STATUS -> (txCount < TX_BYTES ? STATUS_TX_ROOM : 0) | (rxCount > 0 ? STATUS_RX_READY : 0);
            case CYCLES_LOW -> (int) (cyclesQ8 >>> CYCLE_SHIFT);
            case CYCLES_HIGH -> (int) (cyclesQ8 >>> CYCLE_SHIFT + Integer.SIZE);
            case FREQUENCY -> frequencyHz;
            default -> 0;
        };
    }

    /** Écrire dans un registre en lecture seule, ou à une adresse sans registre, ne fait rien. */
    void write(int offset, int value, int byteEnable) {
        int mask = SystemBus.byteMask(byteEnable);
        int port = port(offset);
        if (port >= 0) {
            switch (offset & 0xC) {
                case OUT -> out[port] = out[port] & ~mask | value & mask;
                case DIR -> directions[port] = directions[port] & ~mask | value & mask;
                case REDSTONE -> redstoneOut[port] = Math.min(value & mask & 0xFF, MAX_REDSTONE);
                default -> { }
            }
        } else if (offset == TX && (byteEnable & 1) != 0 && txCount < TX_BYTES) {
            tx[txCount++] = (byte) value;
        } else if (offset == RX && rxCount > 0) {
            rxStart = (rxStart + 1) % RX_BYTES;
            rxCount--;
        }
    }

    // ---- Côté carte -------------------------------------------------------------------

    /** @param redstone niveau reçu, de 0 à 15 */
    public void setInputs(int port, int bits, int redstone) {
        in[port] = bits;
        redstoneIn[port] = redstone;
    }

    public int outputs(int port) {
        return out[port];
    }

    public int directions(int port) {
        return directions[port];
    }

    public int redstone(int port) {
        return redstoneOut[port];
    }

    /** Ajoute des octets venus du terminal ; ceux qui ne tiennent pas dans la file sont perdus. */
    public void receive(byte[] bytes) {
        for (byte value : bytes) {
            if (rxCount < RX_BYTES) {
                rx[(rxStart + rxCount++) % RX_BYTES] = value;
            }
        }
    }

    /** @return les octets envoyés au terminal depuis l'appel précédent */
    public byte[] takeSent() {
        byte[] sent = Arrays.copyOf(tx, txCount);
        txCount = 0;
        return sent;
    }

    void addCycles(long q8) {
        cyclesQ8 += q8;
    }

    long cyclesQ8() {
        return cyclesQ8;
    }

    public State save() {
        List<Byte> received = new ArrayList<>(rxCount);
        for (int i = 0; i < rxCount; i++) {
            received.add(rx[(rxStart + i) % RX_BYTES]);
        }
        return new State(boxed(out), boxed(directions), boxed(redstoneOut), received);
    }

    public void restore(State state, long savedCyclesQ8) {
        reset();
        for (int port = 0; port < PORT_COUNT; port++) {
            out[port] = state.out().get(port);
            directions[port] = state.directions().get(port);
            redstoneOut[port] = state.redstone().get(port);
        }
        state.received().forEach(value -> rx[(rxStart + rxCount++) % RX_BYTES] = value);
        cyclesQ8 = savedCyclesQ8;
    }

    private static List<Integer> boxed(int[] values) {
        return Arrays.stream(values).boxed().toList();
    }
}
