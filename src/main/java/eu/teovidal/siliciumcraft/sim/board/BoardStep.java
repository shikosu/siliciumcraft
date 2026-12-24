package eu.teovidal.siliciumcraft.sim.board;

/**
 * Travail fait par une carte pendant un tick.
 *
 * @param simulatedPs durée réellement simulée, en picosecondes
 * @param spent       budget consommé, dans l'unité de la carte
 * @param late        {@code true} si le budget n'a pas suffi : la carte « rame »
 * @param changed     {@code true} si l'état à sauvegarder n'est plus le même
 * @param failure     raison pour laquelle cette carte ne peut plus avancer ; {@code null} si tout va
 *                    bien. Une {@code ErcException} s'explique au joueur, toute autre est un bug
 */
public record BoardStep(long simulatedPs, int spent, boolean late, boolean changed,
                        RuntimeException failure) {

    /** Carte à l'arrêt. */
    static final BoardStep IDLE = new BoardStep(0, 0, false, false, null);
    /** Carte à l'arrêt, dont les bascules viennent de perdre leur contenu. */
    static final BoardStep ERASED = new BoardStep(0, 0, false, true, null);

    static BoardStep failed(RuntimeException failure) {
        return new BoardStep(0, 0, true, false, failure);
    }
}
