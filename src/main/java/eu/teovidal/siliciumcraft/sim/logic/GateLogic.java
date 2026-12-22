package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Tables de vérité à 4 états des portes : que vaut la sortie en fonction des
 * entrées (et de l'état mémorisé) ? Aucune notion de temps ici, les retards sont
 * gérés par {@link EventSimulator}.
 *
 * <p>Règle commune : la sortie est X <b>seulement si</b> les entrées inconnues
 * peuvent la changer. Une NAND avec une entrée à 0 donne 1, quoi que vaille l'autre.
 */
public final class GateLogic {

    private GateLogic() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Sortie d'une porte sans mémoire.
     *
     * @param type   type de porte, tel que {@code type.isMemory()} soit faux
     * @param inputs valeurs des entrées, dans l'ordre fixé par {@link GateType}
     * @return valeur de la sortie
     */
    public static Signal combinational(GateType type, Signal... inputs) {
        return switch (type) {
            case BUFFER -> read(inputs[0]);
            case NOT -> inputs[0].not();
            case AND -> andAll(inputs);
            case NAND -> andAll(inputs).not();
            case OR -> orAll(inputs);
            case NOR -> orAll(inputs).not();
            case XOR -> xorAll(inputs);
            case XNOR -> xorAll(inputs).not();
            case TRI_STATE -> triState(inputs[0], inputs[1]);
            case SR_LATCH, D_LATCH, D_FLIP_FLOP -> throw new IllegalArgumentException(
                    type + " est un élément mémoire : sa sortie ne dépend pas que de ses entrées");
        };
    }

    /**
     * Verrou SR actif à 1.
     * <pre>
     *   S R | Q
     *   0 0 | maintien
     *   1 0 | 1
     *   0 1 | 0
     *   1 1 | X  (état interdit)
     * </pre>
     *
     * @param set   entrée S (mise à 1)
     * @param reset entrée R (mise à 0)
     * @param state valeur mémorisée
     * @return nouvelle valeur mémorisée
     */
    public static Signal srLatch(Signal set, Signal reset, Signal state) {
        if (reset == Signal.LOW) {
            // Q passe à 1 ou se maintient : c'est un OU entre S et l'état.
            return set.or(state);
        }
        if (set == Signal.LOW) {
            // Q passe à 0 ou se maintient : Q = état ET (NON R).
            return state.and(reset.not());
        }
        return Signal.X; // S et R tous deux à 1, ou l'un à 1 et l'autre inconnu
    }

    /**
     * Verrou D : recopie D tant que E = 1, mémorise quand E = 0.
     *
     * @param data   entrée D
     * @param enable entrée E
     * @param state  valeur mémorisée
     * @return nouvelle valeur mémorisée
     */
    public static Signal dLatch(Signal data, Signal enable, Signal state) {
        return switch (enable) {
            case HIGH -> read(data);
            case LOW -> state;
            case X, Z -> captureMaybe(data, state);
        };
    }

    /**
     * Bascule D : capture D sur le front montant de l'horloge (0 → 1), mémorise le
     * reste du temps. Un passage par X (0 → X ou X → 1) est <b>peut-être</b> un front.
     *
     * @param data          entrée D
     * @param previousClock valeur de l'horloge à l'évaluation précédente
     * @param clock         valeur actuelle de l'horloge
     * @param state         valeur mémorisée
     * @return nouvelle valeur mémorisée
     */
    public static Signal dFlipFlop(Signal data, Signal previousClock, Signal clock, Signal state) {
        Signal before = read(previousClock);
        Signal now = read(clock);
        if (before == now || before == Signal.HIGH || now == Signal.LOW) {
            return state; // horloge stable, ou front descendant
        }
        if (before == Signal.LOW && now == Signal.HIGH) {
            return read(data); // équivalent de rising_edge(clk) en VHDL
        }
        return captureMaybe(data, state);
    }

    /** Tampon 3 états : la donnée si E = 1, déconnecté si E = 0. */
    private static Signal triState(Signal data, Signal enable) {
        return switch (enable) {
            case HIGH -> read(data);
            case LOW -> Signal.Z;
            case X, Z -> Signal.X;
        };
    }

    /** On ignore si D est capturé : le résultat n'est connu que si D égale déjà l'état. */
    private static Signal captureMaybe(Signal data, Signal state) {
        return data == state ? state : Signal.X;
    }

    /** Ce que voit l'entrée d'une porte : un fil en l'air (Z) est lu comme X. */
    private static Signal read(Signal input) {
        return input == Signal.Z ? Signal.X : input;
    }

    private static Signal andAll(Signal[] inputs) {
        Signal result = Signal.HIGH; // élément neutre du ET
        for (Signal input : inputs) {
            result = result.and(input);
        }
        return result;
    }

    private static Signal orAll(Signal[] inputs) {
        Signal result = Signal.LOW; // élément neutre du OU
        for (Signal input : inputs) {
            result = result.or(input);
        }
        return result;
    }

    private static Signal xorAll(Signal[] inputs) {
        Signal result = Signal.LOW; // élément neutre du OU exclusif
        for (Signal input : inputs) {
            result = result.xor(input);
        }
        return result;
    }
}
