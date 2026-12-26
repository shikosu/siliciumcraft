package eu.teovidal.siliciumcraft.sim.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Tables de vérité à 4 états. Les tables attendues sont écrites à la main : une ligne
 * par valeur de la 1re entrée, une colonne par valeur de la 2e, dans l'ordre 0 1 X Z.
 */
class GateLogicTest {

    private static final String SYMBOLS = "01XZ";

    /** Signal correspondant à un symbole 0, 1, X ou Z. */
    private static Signal signal(char symbol) {
        return Signal.values()[SYMBOLS.indexOf(symbol)];
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("Tables 4 états des portes à 2 entrées")
    @CsvSource({
            "AND,       0000, 01XX, 0XXX, 0XXX",
            "NAND,      1111, 10XX, 1XXX, 1XXX",
            "OR,        01XX, 1111, X1XX, X1XX",
            "NOR,       10XX, 0000, X0XX, X0XX",
            "XOR,       01XX, 10XX, XXXX, XXXX",
            "XNOR,      10XX, 01XX, XXXX, XXXX",
            // Tampon 3 états : ligne = donnée, colonne = validation
            "TRI_STATE, Z0XX, Z1XX, ZXXX, ZXXX",
    })
    void twoInputTables(GateType type, String row0, String row1, String rowX, String rowZ) {
        String[] rows = {row0, row1, rowX, rowZ};
        for (int a = 0; a < 4; a++) {
            for (int b = 0; b < 4; b++) {
                Signal first = signal(SYMBOLS.charAt(a));
                Signal second = signal(SYMBOLS.charAt(b));
                assertEquals(signal(rows[a].charAt(b)), GateLogic.combinational(type, first, second),
                        type + "(" + first + ", " + second + ")");
            }
        }
    }

    @Test
    @DisplayName("BUFFER et NOT : une entrée en l'air donne X")
    void oneInputTables() {
        String buffer = "01XX";
        String not = "10XX";
        for (int a = 0; a < 4; a++) {
            Signal input = signal(SYMBOLS.charAt(a));
            assertEquals(signal(buffer.charAt(a)), GateLogic.combinational(GateType.BUFFER, input));
            assertEquals(signal(not.charAt(a)), GateLogic.combinational(GateType.NOT, input));
        }
    }

    /**
     * Portes à 3 et 4 entrées, contre un calcul indépendant : on remplace chaque X ou Z
     * par 0 puis par 1, de toutes les façons possibles. Si toutes donnent le même résultat
     * binaire, la porte doit donner ce résultat ; sinon, X.
     */
    @ParameterizedTest
    @EnumSource(names = {"AND", "NAND", "OR", "NOR", "XOR", "XNOR"})
    @DisplayName("Portes à 3 et 4 entrées, toutes les combinaisons 4 états")
    void wideGates(GateType type) {
        for (int size = 3; size <= 4; size++) {
            int combinations = (int) Math.pow(4, size);
            for (int code = 0; code < combinations; code++) {
                Signal[] inputs = new Signal[size];
                for (int i = 0; i < size; i++) {
                    inputs[i] = signal(SYMBOLS.charAt(code / (int) Math.pow(4, i) % 4));
                }
                assertEquals(expected(type, inputs), GateLogic.combinational(type, inputs),
                        type + Arrays.toString(inputs));
            }
        }
    }

    private static Signal expected(GateType type, Signal[] inputs) {
        boolean canBeLow = false;
        boolean canBeHigh = false;
        for (int bits = 0; bits < 1 << inputs.length; bits++) {
            boolean compatible = true;
            for (int i = 0; i < inputs.length; i++) {
                boolean bit = (bits >> i & 1) == 1;
                compatible &= !(inputs[i] == Signal.LOW && bit) && !(inputs[i] == Signal.HIGH && !bit);
            }
            if (compatible) {
                int ones = Integer.bitCount(bits);
                boolean output = switch (type) {
                    case AND -> ones == inputs.length;
                    case NAND -> ones != inputs.length;
                    case OR -> ones > 0;
                    case NOR -> ones == 0;
                    case XOR -> ones % 2 == 1;
                    case XNOR -> ones % 2 == 0;
                    default -> throw new IllegalArgumentException(type.toString());
                };
                canBeHigh |= output;
                canBeLow |= !output;
            }
        }
        return canBeHigh && canBeLow ? Signal.X : Signal.of(canBeHigh);
    }

    @ParameterizedTest(name = "S={0} R={1} Q={2} → {3}")
    @DisplayName("Verrou SR")
    @CsvSource({
            "0,0,0,0", "0,0,1,1", "0,0,X,X", // maintien
            "1,0,0,1", "1,0,1,1", "1,0,X,1", // mise à 1
            "0,1,0,0", "0,1,1,0", "0,1,X,0", // mise à 0
            "1,1,0,X", "1,1,1,X",            // état interdit
            "X,0,1,1", "X,0,0,X",            // S inconnu : sans effet si Q vaut déjà 1
            "0,X,0,0", "0,X,1,X",            // R inconnu : sans effet si Q vaut déjà 0
            "0,Z,1,X", "1,X,1,X", "X,1,0,X",
    })
    void srLatch(char set, char reset, char state, char expected) {
        assertEquals(signal(expected), GateLogic.srLatch(signal(set), signal(reset), signal(state)));
    }

    @ParameterizedTest(name = "D={0} E={1} Q={2} → {3}")
    @DisplayName("Verrou D")
    @CsvSource({
            "0,1,1,0", "1,1,0,1", "Z,1,0,X", // transparent
            "0,0,1,1", "1,0,0,0", "X,0,1,1", // maintien
            "1,X,1,1", "1,X,0,X", "0,Z,0,0", // validation inconnue
    })
    void dLatch(char data, char enable, char state, char expected) {
        assertEquals(signal(expected), GateLogic.dLatch(signal(data), signal(enable), signal(state)));
    }

    @ParameterizedTest(name = "D={0} CLK {1}→{2} Q={3} → {4}")
    @DisplayName("Bascule D")
    @CsvSource({
            "1,0,1,0,1", "0,0,1,1,0", "X,0,1,1,X", // front montant
            "1,1,0,0,0", "1,1,1,0,0", "1,0,0,0,0", // front descendant ou horloge stable
            "1,0,X,0,X", "1,X,1,0,X", "1,0,X,1,1", // front possible : connu si D = Q
            "1,X,0,0,0", "1,1,X,0,0",              // sûrement pas un front montant
    })
    void dFlipFlop(char data, char previousClock, char clock, char state, char expected) {
        assertEquals(signal(expected), GateLogic.dFlipFlop(
                signal(data), signal(previousClock), signal(clock), signal(state)));
    }

    @ParameterizedTest(name = "{0} et {1} → {2}")
    @DisplayName("Résolution de deux sorties sur un même fil")
    @CsvSource({
            "0,0,0", "1,1,1", "X,X,X", "Z,Z,Z", // d'accord
            "Z,0,0", "Z,1,1", "Z,X,X",          // Z s'efface
            "0,1,X", "0,X,X", "1,X,X",          // désaccord
    })
    void resolution(char a, char b, char expected) {
        assertEquals(signal(expected), signal(a).resolve(signal(b)));
        assertEquals(signal(expected), signal(b).resolve(signal(a)), "la résolution est symétrique");
    }

    @Test
    @DisplayName("Un élément mémoire est refusé comme porte combinatoire")
    void memoryIsNotCombinational() {
        assertThrows(IllegalArgumentException.class,
                () -> GateLogic.combinational(GateType.D_LATCH, Signal.LOW, Signal.LOW));
    }
}
