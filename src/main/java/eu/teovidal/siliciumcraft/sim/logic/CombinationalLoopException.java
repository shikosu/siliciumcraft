package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Levée par {@link TimingAnalyzer} quand le circuit contient une boucle
 * combinatoire : le « chemin le plus long » y serait infini.
 */
public class CombinationalLoopException extends RuntimeException {

    private final DesignWarning.CombinationalLoop loop;

    /** @param loop première boucle trouvée */
    public CombinationalLoopException(DesignWarning.CombinationalLoop loop) {
        super("Analyse temporelle impossible. " + loop.message());
        this.loop = loop;
    }

    /** @return la boucle en cause */
    public DesignWarning.CombinationalLoop loop() {
        return loop;
    }
}
