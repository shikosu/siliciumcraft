package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.logic.Signal;

/**
 * Port imposé par un défi.
 *
 * @param name  repère exact à donner à l'entrée ou à la sortie
 * @param width largeur, en bits ; 1 pour un défi analogique
 * @param input {@code true} pour une entrée du circuit
 * @param radix écriture de ses valeurs dans un message d'échec
 */
public record ChallengePort(String name, int width, boolean input, Radix radix) {

    /** Valeur « indifférente » : le défi n'impose rien à cette sortie dans ce cas. */
    public static final int FREE = -1;

    /** Écriture d'une valeur de bus. */
    public enum Radix {
        BINARY,
        DECIMAL,
        HEXADECIMAL
    }

    static ChallengePort in(String name, int width) {
        return new ChallengePort(name, width, true, Radix.DECIMAL);
    }

    static ChallengePort out(String name, int width) {
        return new ChallengePort(name, width, false, Radix.DECIMAL);
    }

    ChallengePort in(Radix newRadix) {
        return new ChallengePort(name, width, input, newRadix);
    }

    /** @return « A » ou « A[8] », comme dans l'énoncé */
    public String label() {
        return width == 1 ? name : name + "[" + width + "]";
    }

    public boolean matches(BoardPort port) {
        return name.equals(port.name()) && width == port.width() && input == port.input();
    }

    /** @return « A=5 », ou « A=- » si la valeur est {@link #FREE} */
    String write(int value) {
        if (value == FREE) {
            return name + "=-";
        }
        return name + "=" + switch (radix) {
            case DECIMAL -> Integer.toString(value);
            case HEXADECIMAL -> "0x" + String.format("%0" + (width + 3) / 4 + "X", value);
            case BINARY -> {
                String bits = Integer.toBinaryString(value);
                yield "0".repeat(Math.max(0, width - bits.length())) + bits;
            }
        };
    }

    /**
     * @param bits niveaux lus, bit de poids faible d'abord
     * @return comme {@link #write(int)} si tout est défini ; sinon les niveaux un par un, « S=01X1 »
     */
    String write(List<Signal> bits) {
        StringBuilder text = new StringBuilder(name).append('=');
        int value = 0;
        boolean defined = true;
        for (int bit = bits.size() - 1; bit >= 0; bit--) {
            Signal signal = bits.get(bit);
            text.append(signal);
            defined &= signal.isDefined();
            value = value << 1 | (signal == Signal.HIGH ? 1 : 0);
        }
        return defined ? write(value) : text.toString();
    }
}
