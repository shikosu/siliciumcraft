package eu.teovidal.siliciumcraft.sim.logic;

import java.util.List;
import java.util.Optional;

/**
 * Résultat de l'analyse temporelle : le chemin critique et la fréquence maximale.
 *
 * <pre>
 *   [ launch ] ──► porte ──► porte ──► … ──► [ capture ]
 *     t_clk→q          t_critique             t_setup
 *
 *   f_max = 1 / (t_clk→q + t_critique + t_setup)
 * </pre>
 *
 * <p>{@code Optional} est le « peut-être absent » de Java (proche de {@code T?} en C#).
 *
 * @param launch       élément mémoire d'où part le chemin ; vide s'il part d'une
 *                     entrée ou d'une constante (t_clk→q = 0)
 * @param criticalPath portes combinatoires traversées, dans l'ordre du signal ; vide
 *                     si deux bascules sont reliées directement
 * @param capture      élément mémoire où arrive le chemin ; vide s'il arrive sur un
 *                     port de sortie (t_setup = 0)
 */
public record TimingReport(Optional<Gate> launch, List<Gate> criticalPath, Optional<Gate> capture) {

    private static final double PS_PER_SECOND = 1.0e12;

    public TimingReport {
        criticalPath = List.copyOf(criticalPath);
    }

    /** @return t_clk→q de l'élément de départ, en picosecondes */
    public long clockToOutputPs() {
        return launch.map(Gate::delayPs).orElse(0L);
    }

    /** @return t_critique : somme des retards des portes traversées, en picosecondes */
    public long criticalPs() {
        return criticalPath.stream().mapToLong(Gate::delayPs).sum();
    }

    /** @return t_setup de l'élément d'arrivée, en picosecondes */
    public long setupPs() {
        return capture.map(gate -> gate.specs().setupTimePs()).orElse(0L);
    }

    /** @return plus petite période d'horloge utilisable, en picosecondes */
    public long minPeriodPs() {
        return clockToOutputPs() + criticalPs() + setupPs();
    }

    /** @return f_max en hertz ; infini si aucun chemin ne limite le circuit */
    public double maxFrequencyHz() {
        return PS_PER_SECOND / minPeriodPs();
    }
}
