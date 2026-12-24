package eu.teovidal.siliciumcraft.sim.industry;

import java.util.UUID;

/**
 * Commande d'un poste de supervision : « tant de cartes de ce plan ». On lance par panneaux entiers : la
 * quantité obtenue peut donc dépasser un peu la quantité demandée.
 *
 * @param id        identité de cette commande, que portent ses panneaux ; {@link #NO_ID} si elle n'a jamais été lancée
 * @param requested cartes demandées
 * @param started   cartes déjà lancées, comptées à l'entrée de la ligne
 * @param finished  cartes sorties de la ligne
 * @param active    vrai tant que la commande est en cours
 */
public record ProductionOrder(UUID id, int requested, int started, int finished, boolean active) {

    public static final int MAX_BOARDS = 9_999;
    public static final UUID NO_ID = new UUID(0, 0);

    public static final ProductionOrder NONE = new ProductionOrder(NO_ID, 0, 0, 0, false);

    public ProductionOrder {
        requested = Math.clamp(requested, 0, MAX_BOARDS);
        started = Math.max(0, started);
        finished = Math.max(0, finished);
        active = active && finished < requested;
    }

    /**
     * Lance la commande. Les cartes d'une commande arrêtée encore sur la ligne comptent pour celle-ci, qui garde alors
     * son identité.
     */
    public ProductionOrder start(UUID newId) {
        return new ProductionOrder(onLine() > 0 ? id : newId, requested, onLine(), 0, true);
    }

    /** Arrête la commande et oublie les cartes lancées qui ne sont pas sorties : elles ont été perdues ou retirées. */
    public ProductionOrder abandon() {
        return new ProductionOrder(id, requested, finished, finished, false);
    }

    /** @return cartes lancées qui ne sont pas encore sorties */
    public int onLine() {
        return Math.max(0, started - finished);
    }

    public ProductionOrder stop() {
        return new ProductionOrder(id, requested, started, finished, false);
    }

    public ProductionOrder withRequested(int boards) {
        return new ProductionOrder(id, boards, started, finished, active);
    }

    /** @return vrai s'il reste des cartes à lancer */
    public boolean mayStart() {
        return active && started < requested;
    }

    /** @return le nombre de cartes à lancer encore */
    public int boardsToStart() {
        return mayStart() ? requested - started : 0;
    }

    public ProductionOrder withStarted(int boards) {
        return active ? new ProductionOrder(id, requested, started + boards, finished, true) : this;
    }

    /** Des cartes lancées reviennent à l'état de matière première : il faudra les relancer. */
    public ProductionOrder withReturned(int boards) {
        return new ProductionOrder(id, requested, Math.max(finished, started - boards), finished, active);
    }

    /** Des cartes sortent de la ligne ; à la dernière, la commande se termine. Arrêtée, elle les compte encore. */
    public ProductionOrder withFinished(int boards) {
        return active || onLine() > 0 ? new ProductionOrder(id, requested, started, finished + boards, active)
                : this;
    }

    /** @return vrai si tout ce qui était demandé est sorti */
    public boolean isDone() {
        return requested > 0 && finished >= requested;
    }

    /** @return vrai si les cartes déjà lancées peuvent avancer ; terminée, elle laisse passer celles en trop */
    public boolean letsThrough() {
        return active || isDone();
    }
}
