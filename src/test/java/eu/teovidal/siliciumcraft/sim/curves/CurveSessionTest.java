package eu.teovidal.siliciumcraft.sim.curves;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/** Le fil des tracés : une nouvelle demande, une retouche ou la fermeture de l'écran arrêtent le calcul en cours. */
@Timeout(60)
class CurveSessionTest {

    /** Une chaîne d'étages à transistors : assez longue pour qu'on ait le temps d'interrompre son tracé. */
    private static SchematicDesign heavy() {
        Bench bench = new Bench("CMOS").volts("V1", 5.0, "N0", "0");
        for (int i = 0; i < 40; i++) {
            String in = "N" + i;
            String out = "N" + (i + 1);
            bench.resistor("RB" + i, 10.0e3, in, "B" + i).add("npn", "Q" + i, Map.of(), "B" + i, out, "E" + i)
                    .resistor("RC" + i, 1.0e3, "VCC", out).resistor("RE" + i, 100.0, "E" + i, "0");
        }
        return bench.probe("N40").design();
    }

    private static CurveCalculation heavyCalculation() {
        SchematicDesign design = heavy();
        SweepSettings settings = new SweepSettings();
        settings.nextFamily(design, Bench.part(design, "RB3"));
        settings.nextCount(); // huit courbes, aller et retour
        return new CurveCalculation(design, settings.request(design), circuit -> circuit.circuit().components());
    }

    private static CurveCalculation light(double volts) {
        SchematicDesign design = new Bench("CMOS").volts("V1", volts, "A", "0").resistor("R1", 1.0e3, "A", "0").design();
        return new CurveCalculation(design, new SweepSettings().request(design), circuit -> circuit.circuit()
                .components());
    }

    private static CurveResult await(CurveSession session) throws InterruptedException {
        while (true) {
            Optional<CurveResult> result = session.poll();
            if (result.isPresent()) {
                return result.get();
            }
            assertTrue(session.isRunning());
            Thread.sleep(2);
        }
    }

    private static void awaitProgress(CurveSession session) throws InterruptedException {
        while (session.progress() == 0.0) {
            assertTrue(session.isRunning());
            Thread.sleep(1);
        }
    }

    @Test
    @DisplayName("Une nouvelle demande remplace le calcul en cours, dont le résultat n'arrive jamais")
    void newRequestReplacesTheOldOne() throws InterruptedException {
        try (CurveSession session = new CurveSession()) {
            session.start(heavyCalculation());
            awaitProgress(session);
            assertTrue(session.progress() < 1.0);
            session.start(light(3.0));
            CurveResult.Sweep sweep = assertInstanceOf(CurveResult.Sweep.class, await(session));
            assertEquals(3.0, sweep.traces().getFirst().x()[300], 1.0e-12);
            assertFalse(session.isRunning());
            assertEquals(Optional.empty(), session.poll()); // rendu une seule fois
        }
    }

    @Test
    @DisplayName("Abandonner arrête le calcul, et la session resert")
    void cancelThenRestart() throws InterruptedException {
        try (CurveSession session = new CurveSession()) {
            session.start(heavyCalculation());
            awaitProgress(session);
            session.cancel();
            assertFalse(session.isRunning());
            assertEquals(0.0, session.progress());
            assertEquals(Optional.empty(), session.poll());
            session.start(light(1.0)); // attend son tour derrière le calcul abandonné, qui doit donc finir
            assertInstanceOf(CurveResult.Sweep.class, await(session));
        }
    }

    @Test
    @DisplayName("Le calcul s'arrête dès que son fil est interrompu, au point de repos comme pendant le tracé")
    void interruptedThreadStops() {
        SchematicDesign design = heavy();
        CurveCalculation bode = new CurveCalculation(design, new BodeSettings().request(design),
                circuit -> circuit.circuit().components());
        for (CurveCalculation calculation : new CurveCalculation[] {bode, heavyCalculation()}) {
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class, calculation::run);
            } finally {
                assertTrue(Thread.interrupted()); // la demande d'arrêt n'est pas avalée
            }
        }
    }
}
