package eu.teovidal.siliciumcraft.sim.invention;

import java.util.Optional;

import eu.teovidal.siliciumcraft.sim.logic.GateType;

/**
 * Table de vérité mesurée. La ligne {@code c} correspond à la combinaison où l'entrée
 * {@code i} vaut le bit {@code i} de {@code c}. Les sorties sont rangées dans deux entiers,
 * un bit par ligne (une table à 4 entrées tient dans 16 bits).
 *
 * @param inputCount    nombre d'entrées
 * @param ones          bit {@code c} à 1 si la sortie vaut 1 sur la ligne {@code c}
 * @param highImpedance bit {@code c} à 1 si la sortie est déconnectée (Z) sur la ligne {@code c}
 */
public record TruthTable(int inputCount, int ones, int highImpedance) {

    /** Portes simples, reconnues par leur seule table de vérité. */
    private static final GateType[] SIMPLE_GATES = {GateType.BUFFER, GateType.NOT, GateType.NAND,
            GateType.NOR, GateType.AND, GateType.OR, GateType.XOR, GateType.XNOR};

    /** Tampon 3 états : entrée 0 = donnée, entrée 1 = validation (active à 1). */
    private static final TruthTable TRI_STATE = new TruthTable(2, 0b1000, 0b0011);
    /** Le même, avec les deux broches dans l'autre ordre. */
    private static final TruthTable TRI_STATE_SWAPPED = new TruthTable(2, 0b1000, 0b0101);

    /** @return le nombre de lignes, 2ⁿ */
    public int rows() {
        return 1 << inputCount;
    }

    public boolean isHigh(int row) {
        return (ones >> row & 1) != 0;
    }

    public boolean isHighImpedance(int row) {
        return (highImpedance >> row & 1) != 0;
    }

    /** @return la porte qui a exactement cette table, s'il y en a une */
    public Optional<GateType> recognize() {
        for (GateType type : SIMPLE_GATES) {
            if (inputCount >= type.minInputs() && inputCount <= type.maxInputs()
                    && equals(ofSimpleGate(type, inputCount))) {
                return Optional.of(type);
            }
        }
        if (equals(TRI_STATE) || equals(TRI_STATE_SWAPPED)) {
            return Optional.of(GateType.TRI_STATE);
        }
        return Optional.empty();
    }

    /** Table théorique d'une porte simple à {@code inputCount} entrées. */
    static TruthTable ofSimpleGate(GateType type, int inputCount) {
        int ones = 0;
        for (int row = 0; row < 1 << inputCount; row++) {
            int highInputs = Integer.bitCount(row);
            boolean output = switch (type) {
                case BUFFER -> highInputs == 1;
                case NOT -> highInputs == 0;
                case AND -> highInputs == inputCount;
                case NAND -> highInputs < inputCount;
                case OR -> highInputs > 0;
                case NOR -> highInputs == 0;
                case XOR -> highInputs % 2 == 1; // à plus de 2 entrées : parité impaire
                case XNOR -> highInputs % 2 == 0;
                case TRI_STATE, SR_LATCH, D_LATCH, D_FLIP_FLOP ->
                        throw new IllegalArgumentException(type + " n'est pas une porte simple");
            };
            if (output) {
                ones |= 1 << row;
            }
        }
        return new TruthTable(inputCount, ones, 0);
    }

    /** Une ligne par combinaison, par exemple « 01 → 1 » (entrée 0 à droite). */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < rows(); row++) {
            if (row > 0) {
                text.append(", ");
            }
            text.append(rowName(row)).append(" → ")
                    .append(isHighImpedance(row) ? "Z" : isHigh(row) ? "1" : "0");
        }
        return text.toString();
    }

    /** @return les entrées de la ligne en binaire, entrée 0 à droite */
    String rowName(int row) {
        String bits = Integer.toBinaryString(row);
        return "0".repeat(inputCount - bits.length()) + bits;
    }
}
