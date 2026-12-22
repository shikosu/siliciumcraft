package eu.teovidal.siliciumcraft.sim.board;

/**
 * Travail fait par une carte pendant un tick.
 *
 * @param simulatedPs durée réellement simulée, en picosecondes
 * @param spent       budget consommé, en événements
 * @param late        {@code true} si le budget n'a pas suffi : la carte « rame »
 */
public record BoardStep(long simulatedPs, int spent, boolean late) {

    /** Carte à l'arrêt. */
    static final BoardStep IDLE = new BoardStep(0, 0, false);
}
