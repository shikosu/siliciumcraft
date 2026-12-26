package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Portes que le joueur peut inventer (voir {@code docs/05-INVENTION.md}).
 *
 * <p>Chaque porte a <b>une seule sortie</b>. L'ordre des entrées est fixe et
 * précisé ci-dessous quand il compte. Le calcul est dans {@link GateLogic}.
 */
public enum GateType {

    BUFFER(1, 1, false),
    NOT(1, 1, false),
    NAND(2, 4, false),
    NOR(2, 4, false),
    AND(2, 4, false),
    OR(2, 4, false),
    /** À 3 ou 4 entrées : parité, donc 1 si le nombre d'entrées à 1 est impair. */
    XOR(2, 4, false),
    /** Complément de {@link #XOR}. */
    XNOR(2, 4, false),
    /** Tampon 3 états. Entrées : donnée, validation (active à 1). */
    TRI_STATE(2, 2, false),
    /** Verrou SR actif à 1. Entrées : S, R. Sortie : Q. */
    SR_LATCH(2, 2, true),
    /** Verrou D, transparent quand E = 1. Entrées : D, E. Sortie : Q. */
    D_LATCH(2, 2, true),
    /** Bascule D sur front montant. Entrées : D, CLK. Sortie : Q. */
    D_FLIP_FLOP(2, 2, true);

    private final int minInputs;
    private final int maxInputs;
    private final boolean memory;

    GateType(int minInputs, int maxInputs, boolean memory) {
        this.minInputs = minInputs;
        this.maxInputs = maxInputs;
        this.memory = memory;
    }

    /** @return nombre minimal d'entrées */
    public int minInputs() {
        return minInputs;
    }

    /** @return nombre maximal d'entrées */
    public int maxInputs() {
        return maxInputs;
    }

    /**
     * @return {@code true} pour un élément mémoire : sa sortie dépend du passé. Il
     *         coupe les chemins combinatoires (recherche de boucles, chemin critique).
     */
    public boolean isMemory() {
        return memory;
    }
}
