package eu.teovidal.siliciumcraft.sim.logic;

/**
 * Compte rendu d'un appel à {@link EventSimulator#runUntil} ou
 * {@link EventSimulator#runUntilStable}.
 *
 * @param timePs          date simulée atteinte, en picosecondes
 * @param processedEvents nombre d'événements traités pendant cet appel
 * @param late            {@code true} si le budget était épuisé avant la fin : la
 *                        simulation est en retard, il suffit de rappeler la méthode
 *                        pour qu'elle reprenne où elle s'est arrêtée
 */
public record RunResult(long timePs, int processedEvents, boolean late) {
}
