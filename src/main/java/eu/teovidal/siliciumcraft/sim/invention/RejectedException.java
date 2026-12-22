package eu.teovidal.siliciumcraft.sim.invention;

/**
 * Interrompt le banc dès qu'une étape échoue. Interne au paquetage : {@link InventionBench}
 * l'attrape et la convertit en {@link InventionReport.Rejected}.
 */
final class RejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient InventionReport.Rejected report;

    RejectedException(InventionReport.Reason reason, String message) {
        super(message);
        this.report = new InventionReport.Rejected(reason, message);
    }

    InventionReport.Rejected report() {
        return report;
    }
}
