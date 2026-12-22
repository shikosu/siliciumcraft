package eu.teovidal.siliciumcraft.sim.invention;

/** Le circuit oscille pendant un essai. Refus définitif, sauf quand on cherche une limite. */
final class UnstableException extends RejectedException {

    UnstableException(String message) {
        super(InventionReport.Reason.TOO_SLOW, message);
    }
}
