package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProductionOrderTest {

    private static final UUID ID = new UUID(0, 1);
    private static final UUID OTHER_ID = new UUID(0, 2);

    /** Dix cartes par panneaux de huit : on en lance deux, et la commande finit avec le second. */
    @Test
    void roundsUpToWholePanels() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(10).start(ID);
        assertTrue(order.mayStart());
        assertEquals(10, order.boardsToStart());
        order = order.withStarted(8);
        assertTrue(order.mayStart(), "il en manque deux");
        assertEquals(2, order.boardsToStart());
        order = order.withStarted(8);
        assertFalse(order.mayStart(), "seize cartes sont en route");
        assertEquals(0, order.boardsToStart(), "jamais négatif");
        order = order.withFinished(8);
        assertTrue(order.active());
        order = order.withFinished(8);
        assertFalse(order.active());
        assertTrue(order.isDone());
        assertEquals(16, order.finished());
    }

    /** Trois panneaux lancés, un sorti, arrêt puis relance : les deux restants servent à la nouvelle commande. */
    @Test
    void restartingKeepsWhatIsOnTheLine() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(24).start(ID).withStarted(24).withFinished(8).stop();
        assertFalse(order.mayStart());
        assertEquals(order, order.withStarted(8), "rien ne se lance à l'arrêt");
        order = order.start(OTHER_ID);
        assertEquals(ID, order.id(), "ses panneaux portent encore cette identité");
        assertEquals(16, order.onLine());
        order = order.withStarted(8);
        assertFalse(order.mayStart(), "un seul panneau de plus suffit");
        order = order.withFinished(8).withFinished(8);
        assertTrue(order.active());
        assertFalse(order.withFinished(8).active());
    }

    @Test
    void aStoppedOrderStillCountsWhatComesOut() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(10).start(ID).withStarted(8).stop().withFinished(8);
        assertEquals(new ProductionOrder(ID, 10, 8, 8, false), order);
        assertEquals(order, order.withFinished(8), "ces cartes-là ne sont pas à elle");
        assertEquals(new ProductionOrder(ID, 10, 0, 0, true), order.start(ID));
        assertEquals(OTHER_ID, order.start(OTHER_ID).id(), "plus rien sur la ligne : nouvelle commande");
    }

    @Test
    void lostBoardsAreForgotten() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(24).start(ID)
                .withStarted(24).withFinished(8).abandon();
        assertFalse(order.active());
        assertEquals(0, order.onLine());
        assertEquals(new ProductionOrder(ID, 24, 0, 0, true), order.start(ID));
    }

    /** Un panneau lancé redevient du cuivre : la commande en relance un. */
    @Test
    void returnedBoardsAreStartedAgain() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(16).start(ID).withStarted(16).withReturned(8);
        assertTrue(order.mayStart());
        assertEquals(8, order.boardsToStart());
        assertEquals(8, order.withFinished(8).withReturned(100).started(), "jamais moins que ce qui est sorti");
    }

    /** Réduite en cours de route, elle est finie ; ses panneaux de trop ne bloquent pas la ligne. */
    @Test
    void aFinishedOrderLetsItsLastPanelsThrough() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(24).start(ID).withStarted(24).withFinished(8);
        assertTrue(order.letsThrough());
        assertFalse(order.stop().letsThrough(), "arrêtée par le joueur");
        order = order.withRequested(8);
        assertFalse(order.active());
        assertTrue(order.letsThrough());
        assertEquals(16, order.withFinished(8).finished());
    }

    @Test
    void staysWithinItsBounds() {
        assertFalse(ProductionOrder.NONE.start(ID).active(), "zéro carte");
        assertEquals(0, ProductionOrder.NONE.withRequested(-5).requested());
        assertEquals(ProductionOrder.MAX_BOARDS, ProductionOrder.NONE.withRequested(1_000_000).requested());
        ProductionOrder order = ProductionOrder.NONE.withRequested(20).start(ID).withStarted(16).withFinished(8);
        assertFalse(order.withRequested(8).active(), "réduite sous ce qui est déjà fini");
    }
}
