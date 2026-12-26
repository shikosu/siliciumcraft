package eu.teovidal.siliciumcraft.sim.challenge;

import java.util.List;
import java.util.Set;

/**
 * Un défi : un cahier des charges, et les grandeurs sur lesquelles se comparent les circuits qui le remplissent.
 *
 * @param id         identifiant, dans les traductions et la sauvegarde : ne jamais le changer
 * @param version    à augmenter quand le banc ou l'énoncé change : les anciennes mesures ne se comparent plus
 * @param level      difficulté
 * @param spec       cahier des charges
 * @param metrics    grandeurs classées, trois au plus, dans l'ordre d'affichage
 * @param reference  mesures du circuit de référence, l'adversaire du joueur seul
 * @param experience points d'expérience de la première réussite
 */
public record Challenge(String id, int version, Level level, ChallengeSpec spec, List<Metric> metrics,
                        Measures reference, int experience) {

    /** Grandeurs d'un défi : au-delà, l'écran ne les montrerait pas toutes. */
    public static final int MAX_METRICS = 3;

    /** Difficulté, de la première carte à la fin du jeu. */
    public enum Level {
        STARTER,
        CONFIRMED,
        EXPERT
    }

    public Challenge {
        metrics = List.copyOf(metrics);
        if (metrics.isEmpty() || metrics.size() > MAX_METRICS || !reference.values().keySet().equals(Set.copyOf(metrics))) {
            throw new IllegalArgumentException("Grandeurs incohérentes : " + id);
        }
    }

    /** @return {@code true} si le plan à présenter est un plan logique, {@code false} si c'est un schéma électronique */
    public boolean isLogic() {
        return spec instanceof LogicSpec;
    }

    @Override
    public String toString() {
        return id;
    }
}
