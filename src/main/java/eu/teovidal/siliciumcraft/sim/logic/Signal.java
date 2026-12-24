package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Valeur logique d'un fil, à 4 états (sous-ensemble du {@code std_logic} de la
 * VHDL). Voir {@code docs/06-SIMULATION-LOGIQUE.md}.
 *
 * <p>{@link #X} et {@link #Z} n'ont pas le même sens : X veut dire « il y a un
 * niveau, mais on ne sait pas lequel », Z veut dire « personne ne pilote le fil ».
 * L'entrée d'une porte ne sait pas lire un fil en l'air : elle voit Z comme X.
 */
public enum Signal {

    /** Niveau bas, « 0 ». */
    LOW('0'),
    /** Niveau haut, « 1 ». */
    HIGH('1'),
    /** Indéterminé : démarrage, conflit entre deux sorties, état interdit. */
    X('X'),
    /** Haute impédance : sortie 3 états désactivée, ou entrée non branchée. */
    Z('Z');

    private final char symbol;

    Signal(char symbol) {
        this.symbol = symbol;
    }

    /**
     * @param bit valeur binaire
     * @return {@link #HIGH} si {@code bit} est vrai, sinon {@link #LOW}
     */
    public static Signal of(boolean bit) {
        return bit ? HIGH : LOW;
    }

    /** @return {@code true} pour un vrai niveau logique (0 ou 1) */
    public boolean isDefined() {
        return this == LOW || this == HIGH;
    }

    /**
     * Résolution de deux sorties reliées au même fil :
     * <ul>
     *   <li>Z s'efface devant l'autre valeur ;</li>
     *   <li>deux valeurs égales sont d'accord ;</li>
     *   <li>sinon (0 contre 1, ou X contre un niveau) : X.</li>
     * </ul>
     *
     * @param other valeur de l'autre sortie
     * @return valeur du fil
     */
    public Signal resolve(Signal other) {
        if (this == Z) {
            return other;
        }
        if (other == Z || other == this) {
            return this;
        }
        return X;
    }

    /** @return complément logique ; X si l'entrée n'est pas définie */
    public Signal not() {
        return switch (this) {
            case LOW -> HIGH;
            case HIGH -> LOW;
            case X, Z -> X;
        };
    }

    /** @return ET logique : un seul 0 suffit à imposer 0, même face à X */
    public Signal and(Signal other) {
        if (this == LOW || other == LOW) {
            return LOW;
        }
        return this == HIGH && other == HIGH ? HIGH : X;
    }

    /** @return OU logique : un seul 1 suffit à imposer 1, même face à X */
    public Signal or(Signal other) {
        if (this == HIGH || other == HIGH) {
            return HIGH;
        }
        return this == LOW && other == LOW ? LOW : X;
    }

    /** @return OU exclusif : aucune entrée ne décide seule, donc X dès qu'une entrée est inconnue */
    public Signal xor(Signal other) {
        if (!isDefined() || !other.isDefined()) {
            return X;
        }
        return of(this != other);
    }

    /** @return le symbole habituel : 0, 1, X ou Z */
    @Override
    public String toString() {
        return String.valueOf(symbol);
    }
}
