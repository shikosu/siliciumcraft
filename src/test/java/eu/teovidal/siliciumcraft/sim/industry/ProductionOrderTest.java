package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProductionOrderTest {

    /** Dix cartes par panneaux de huit : on en lance deux, et la commande finit avec le second. */
    @Test
    void roundsUpToWholePanels() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(10).start();
        assertTrue(order.mayStart());
        order = order.withStarted(8);
        assertTrue(order.mayStart(), "il en manque deux");
        order = order.withStarted(8);
        assertFalse(order.mayStart(), "seize cartes sont en route");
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
        ProductionOrder order = ProductionOrder.NONE.withRequested(24).start().withStarted(24).withFinished(8).stop();
        assertFalse(order.mayStart());
        assertEquals(order, order.withStarted(8), "rien ne se lance à l'arrêt");
        order = order.start();
        assertEquals(16, order.onLine());
        order = order.withStarted(8);
        assertFalse(order.mayStart(), "un seul panneau de plus suffit");
        order = order.withFinished(8).withFinished(8);
        assertTrue(order.active());
        assertFalse(order.withFinished(8).active());
    }

    @Test
    void aStoppedOrderStillCountsWhatComesOut() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(10).start().withStarted(8).stop().withFinished(8);
        assertEquals(new ProductionOrder(10, 8, 8, false), order);
        assertEquals(order, order.withFinished(8), "ces cartes-là ne sont pas à elle");
        assertEquals(new ProductionOrder(10, 0, 0, true), order.start());
    }

    @Test
    void lostBoardsAreForgotten() {
        ProductionOrder order = ProductionOrder.NONE.withRequested(24).start().withStarted(24).withFinished(8).abandon();
        assertFalse(order.active());
        assertEquals(0, order.onLine());
        assertEquals(new ProductionOrder(24, 0, 0, true), order.start());
    }

    @Test
    void staysWithinItsBounds() {
        assertFalse(ProductionOrder.NONE.start().active(), "zéro carte");
        assertEquals(0, ProductionOrder.NONE.withRequested(-5).requested());
        assertEquals(ProductionOrder.MAX_BOARDS, ProductionOrder.NONE.withRequested(1_000_000).requested());
        ProductionOrder order = ProductionOrder.NONE.withRequested(20).start().withStarted(16).withFinished(8);
        assertFalse(order.withRequested(8).active(), "réduite sous ce qui est déjà fini");
    }
}
