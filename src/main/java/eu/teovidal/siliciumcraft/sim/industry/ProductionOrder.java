package eu.teovidal.siliciumcraft.sim.industry;

/**
 * Commande d'un poste de supervision : « tant de cartes de ce plan ». On lance par panneaux entiers : la
 * quantité obtenue peut donc dépasser un peu la quantité demandée.
 *
 * @param requested cartes demandées
 * @param started   cartes déjà lancées, comptées à l'entrée de la ligne
 * @param finished  cartes sorties de la ligne
 * @param active    vrai tant que la commande est en cours
 */
public record ProductionOrder(int requested, int started, int finished, boolean active) {

    public static final int MAX_BOARDS = 9_999;

    public static final ProductionOrder NONE = new ProductionOrder(0, 0, 0, false);

    public ProductionOrder {
        requested = Math.clamp(requested, 0, MAX_BOARDS);
        started = Math.max(0, started);
        finished = Math.max(0, finished);
        active = active && finished < requested;
    }

    /** Lance la commande. Les cartes d'une commande arrêtée encore sur la ligne comptent pour celle-ci. */
    public ProductionOrder start() {
        return new ProductionOrder(requested, onLine(), 0, true);
    }

    /** Arrête la commande et oublie les cartes lancées qui ne sont pas sorties : elles ont été perdues ou retirées. */
    public ProductionOrder abandon() {
        return new ProductionOrder(requested, finished, finished, false);
    }

    /** @return cartes lancées qui ne sont pas encore sorties */
    public int onLine() {
        return Math.max(0, started - finished);
    }

    public ProductionOrder stop() {
        return new ProductionOrder(requested, started, finished, false);
    }

    public ProductionOrder withRequested(int boards) {
        return new ProductionOrder(boards, started, finished, active);
    }

    /** @return vrai s'il reste des cartes à lancer */
    public boolean mayStart() {
        return active && started < requested;
    }

    public ProductionOrder withStarted(int boards) {
        return active ? new ProductionOrder(requested, started + boards, finished, true) : this;
    }

    /** Des cartes sortent de la ligne ; à la dernière, la commande se termine. Arrêtée, elle les compte encore. */
    public ProductionOrder withFinished(int boards) {
        return active || onLine() > 0 ? new ProductionOrder(requested, started, finished + boards, active) : this;
    }

    /** @return vrai si tout ce qui était demandé est sorti */
    public boolean isDone() {
        return requested > 0 && finished >= requested;
    }
}
