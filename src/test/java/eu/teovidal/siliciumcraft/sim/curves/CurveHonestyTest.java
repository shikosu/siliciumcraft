package eu.teovidal.siliciumcraft.sim.curves;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import eu.teovidal.siliciumcraft.sim.analog.BodeCurve;
import eu.teovidal.siliciumcraft.sim.analog.BodeMeasures;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSession;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSnapshot;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;

/** Ce que l'écran conclut d'une courbe reste vrai quand le joueur change de plage, de sonde ou de branchement. */
class CurveHonestyTest {

    private static BodeSettings from(double startHz, double stopHz) {
        BodeSettings settings = new BodeSettings();
        assertTrue(settings.setRange(startHz, stopHz));
        return settings;
    }

    // ---- Marge de phase ---------------------------------------------------------------------

    /** TL072 en suiveur, retour par 10 kΩ et 1 nF. L'ampèremètre est dans le retour, « + » du côté {@code plus}. */
    private static SchematicDesign delayedFollower(String plus, String minus) {
        return new Bench("AUDIO").volts("V1", 0.0, "IN", "0")
                .add("op_amp_audio", "U1", Map.of(), "IN", "FB", "OUT", "VCC", "VEE")
                .add("ammeter", "A1", Map.of(), plus, minus).resistor("R1", 10.0e3, "BACK", "FB")
                .add("capacitor", "C1", Map.of("farads", 1.0e-9), "FB", "0").design();
    }

    private static CurveResult.Bode loop(SchematicDesign design, double startHz) {
        BodeSettings settings = from(startHz, 1.0e7);
        settings.nextInput(design, Bench.part(design, "A1"));
        return Bench.bode(design, settings);
    }

    @ParameterizedTest(name = "plage à partir de {0} Hz")
    @ValueSource(doubles = {10.0, 1.0e3, 1.0e4, 2.0e4, 5.0e4, 1.0e5})
    @DisplayName("La marge de phase ne dépend pas du début de la plage")
    void phaseMarginIgnoresTheRange(double startHz) {
        BodeMeasures.UnityGain unity = loop(delayedFollower("OUT", "BACK"), startHz).measures().unityGain()
                .orElseThrow();
        // T = (f_GBW / jf) / (1 + jf/f_p) : f_u = 289 kHz et 3,15° ; les 30 Ω de l'AOP chargés par le retour font le reste.
        assertEquals(2.888e5, unity.hertz(), 0.01 * 2.888e5);
        assertEquals(3.15, unity.phaseMarginDeg(), 0.1);
    }

    @Test
    @DisplayName("Un ampèremètre à l'envers donne la même boucle, et le dit")
    void reversedAmmeter() {
        CurveResult.Bode right = loop(delayedFollower("OUT", "BACK"), 10.0);
        CurveResult.Bode reversed = loop(delayedFollower("BACK", "OUT"), 10.0);
        assertFalse(right.reversedMeter());
        assertTrue(reversed.reversedMeter());
        assertEquals(right.measures().unityGain().orElseThrow().phaseMarginDeg(),
                reversed.measures().unityGain().orElseThrow().phaseMarginDeg(), 0.01);
        assertEquals(right.measures().maxGainDb(), reversed.measures().maxGainDb(), 0.01);
    }

    // ---- Courbe en partie sous le plancher -----------------------------------------------------

    /** Cellules RC en cascade, chacune à cette fréquence de coupure. */
    private static SchematicDesign ladder(int stages, double cellHz) {
        double farads = 1.0 / (2.0 * Math.PI * 1.0e4 * cellHz);
        Bench bench = new Bench("CMOS").add("sine_source", "V1", Map.of(), "N0", "0");
        for (int i = 1; i <= stages; i++) {
            bench.resistor("R" + i, 1.0e4, "N" + (i - 1), "N" + i)
                    .add("capacitor", "C" + i, Map.of("farads", farads), "N" + i, "0");
        }
        return bench.probe("N" + stages).design();
    }

    @ParameterizedTest(name = "{0} cellules à {1} Hz")
    @CsvSource({"3, 10", "4, 100", "5, 1000"})
    @DisplayName("Un filtre qui atteint le plancher de calcul garde sa courbe et ses mesures")
    void deepFilterKeepsItsCurve(int stages, double cellHz) {
        SchematicDesign design = ladder(stages, cellHz);
        CurveResult.Bode bode = Bench.bode(design, from(cellHz / 1.0e3, 1.0e6));
        assertEquals(1, bode.measures().cutoffs().size());
        BodeCurve curve = bode.curve();
        int last = curve.size() - 1;
        assertEquals(BodeCurve.FLOOR_DB, curve.gainDb()[last]);
        assertTrue(Double.isNaN(curve.phaseDeg()[last]), "la phase d'un signal nul n'existe pas");
        // Bien au-dessus du plancher, la phase tend vers −90° par cellule.
        int deep = 0;
        while (curve.gainDb()[deep + 1] > -250.0) {
            deep++;
        }
        assertEquals(-90.0 * stages, curve.phaseDeg()[deep], 5.0);
        assertInstanceOf(CurveResult.Bode.class, Bench.run(design, new BodeSettings().request(design)));
    }

    // ---- Plateau hors de la plage ------------------------------------------------------------

    private static SchematicDesign lowPass(double farads) {
        return new Bench("CMOS").add("sine_source", "V1", Map.of(), "IN", "0").resistor("R1", 1.0e3, "IN", "OUT")
                .add("capacitor", "C1", Map.of("farads", farads), "OUT", "0").probe("OUT").design();
    }

    private static SchematicDesign highPass() {
        return new Bench("CMOS").add("sine_source", "V1", Map.of(), "IN", "0")
                .add("capacitor", "C1", Map.of("farads", 1.0e-7), "IN", "OUT").resistor("R1", 1.0e3, "OUT", "0")
                .probe("OUT").design();
    }

    @Test
    @DisplayName("La coupure ne dépend pas de la plage : le plateau est cherché au-delà ; hors de la plage, aucune")
    void cutoffDoesNotDependOnTheRange() {
        double cutoffHz = 1.0 / (2.0 * Math.PI * 1.0e-4);
        for (double startHz : new double[] {1.0e-3, 10.0, 100.0, 150.0, 300.0, 1.0e3, 1.5e3}) {
            BodeMeasures measures = Bench.bode(lowPass(1.0e-7), from(startHz, 1.0e6)).measures();
            assertFalse(measures.missesPlateau(), "à partir de " + startHz + " Hz");
            assertEquals(0.0, measures.plateauDb(), 0.01);
            assertEquals(1, measures.cutoffs().size());
            assertEquals(cutoffHz, measures.cutoffs().getFirst().hertz(), 1.0e-3 * cutoffHz);
        }
        for (double stopHz : new double[] {1.7e3, 5.0e3, 2.0e4, 1.0e6}) {
            BodeMeasures measures = Bench.bode(highPass(), from(10.0, stopHz)).measures();
            assertEquals(1, measures.cutoffs().size(), "jusqu'à " + stopHz + " Hz");
            assertEquals(cutoffHz, measures.cutoffs().getFirst().hertz(), 1.0e-3 * cutoffHz);
        }

        for (BodeMeasures outside : List.of(Bench.bode(lowPass(1.0e-7), from(2.0e4, 2.0e6)).measures(),
                Bench.bode(highPass(), from(10.0, 500.0)).measures())) {
            assertTrue(outside.missesPlateau());
            assertEquals(List.of(), outside.cutoffs());
        }
    }

    @Test
    @DisplayName("Un sommet au-delà de la plage sert de référence ; un gain qui monte sans fin n'en a pas")
    void plateauBeyondTheRange() {
        SchematicDesign resonant = new Bench("CMOS").add("sine_source", "V1", Map.of(), "IN", "0")
                .resistor("R1", 100.0, "IN", "X").add("inductor", "L1", Map.of("henries", 1.0e-2), "X", "OUT")
                .add("capacitor", "C1", Map.of("farads", 1.0e-6), "OUT", "0").probe("OUT").design();
        double whole = Bench.bode(resonant, from(10.0, 1.0e5)).measures().cutoffs().getLast().hertz();
        BodeMeasures falling = Bench.bode(resonant, from(1.7e3, 1.0e5)).measures();
        assertEquals(whole, falling.cutoffs().getLast().hertz(), 1.0e-3 * whole);

        SchematicDesign differentiator = new Bench("CMOS").add("current_source", "I1", Map.of("amps", 1.0e-3), "OUT", "0")
                .add("inductor", "L1", Map.of("henries", 1.0e-3), "OUT", "0").probe("OUT").design();
        BodeMeasures endless = Bench.bode(differentiator, new BodeSettings()).measures();
        assertTrue(Double.isNaN(endless.plateauDb()));
        assertTrue(endless.missesPlateau());
        assertEquals(List.of(), endless.cutoffs());
    }

    @Test
    @DisplayName("Un gain de 1 tout du long ne franchit pas 0 dB, même arrondi")
    void flatUnityGainHasNoCrossing() {
        assertEquals(Optional.empty(), Bench.bode(lowPass(1.0e-13), new BodeSettings()).measures().unityGain());
    }

    // ---- État affiché, quand on mesure un courant ------------------------------------------------

    /** Trigger de Schmitt inverseur ; il garde à 0 V l'état où il a été poussé. */
    private static SchematicDesign trigger(double volts) {
        return new Bench("AUDIO").volts("V1", volts, "IN", "0")
                .add("op_amp_audio", "U1", Map.of(), "P", "IN", "OUT", "VCC", "VEE").resistor("R1", 10.0e3, "OUT", "P")
                .resistor("R2", 10.0e3, "P", "0").add("capacitor", "C1", Map.of("farads", 1.0e-10), "P", "0")
                .resistor("R3", 10.0e3, "OUT", "0").volts("V2", 1.0, "Y", "0").resistor("R4", 1.0e6, "Y", "0")
                .probe("OUT").design();
    }

    /** Deux inverseurs CMOS croisés, poussés par V1 à travers R1, puis lâchés. */
    private static SchematicDesign latch(double volts, double ohms) {
        return new Bench("CMOS").volts("V1", volts, "X", "0").resistor("R1", ohms, "X", "A")
                .add("nmos", "M1", Map.of(), "A", "OUT", "0").add("pmos", "M2", Map.of(), "A", "OUT", "VCC")
                .add("nmos", "M3", Map.of(), "OUT", "A", "0").add("pmos", "M4", Map.of(), "OUT", "A", "VCC")
                .resistor("R3", 1.0e5, "OUT", "0").volts("V2", 1.0, "Y", "0").resistor("R4", 1.0e6, "Y", "0")
                .probe("OUT").design();
    }

    @ParameterizedTest(name = "V1 poussé à {0} V")
    @ValueSource(doubles = {-6.0, 6.0})
    @DisplayName("Trigger : mesurer un courant part du même état que la sonde")
    void meteredTriggerKeepsItsState(double pushV) throws InterruptedException {
        assertMeteredLikeProbed(trigger(pushV), trigger(0.0), 1.0e4, List.of("R3", "R1", "U1"));
    }

    @ParameterizedTest(name = "V1 poussé à {0} V")
    @ValueSource(doubles = {0.0, 5.0})
    @DisplayName("Bascule CMOS : mesurer un courant part du même état que la sonde")
    void meteredLatchKeepsItsState(double pushV) throws InterruptedException {
        assertMeteredLikeProbed(latch(pushV, 100.0), latch(pushV, 1.0e9), 1.0e5, List.of("R3", "M1", "M4"));
    }

    /**
     * Pousse la bascule, la lâche, puis balaie V2, qui ne la touche pas : la sortie lue par la sonde, et celle déduite
     * du courant de chaque composant, sont celles que montre l'aperçu.
     */
    private static void assertMeteredLikeProbed(SchematicDesign pushed, SchematicDesign released, double loadOhm,
                                                List<String> metered) throws InterruptedException {
        try (PreviewSession session = new PreviewSession()) {
            session.start(1, CircuitExtractor.forPreview(pushed), pushed.probes(), TimeBase.DEFAULT);
            settledOutput(session, pushed, 1);
            assertTrue(session.adjust(2, CircuitExtractor.forPreview(released), released.probes(), TimeBase.DEFAULT));
            double shownV = settledOutput(session, released, 2);
            CurveResult.Trace probed = sweepV2(session, released, null);
            assertEquals(shownV, probed.y()[0], 0.01);
            for (String part : metered) {
                CurveResult.Trace current = sweepV2(session, released, part);
                assertTrue(Arrays.stream(current.y()).allMatch(Double::isFinite), part);
                if (part.equals("R3")) {
                    assertEquals(shownV / loadOhm, current.y()[0], Math.abs(shownV / loadOhm) * 1.0e-3 + 1.0e-9);
                }
                // La sortie, placée en abscisse, est la même qu'à la sonde : l'ampèremètre ne retourne rien.
                assertEquals(probed.y()[0], outputWhileMetering(session, released, part), 0.01, part);
            }
        }
    }

    private static CurveResult.Trace sweepV2(PreviewSession session, SchematicDesign design, String metered) {
        SweepSettings settings = overV2(design, metered);
        return run(session, design, settings);
    }

    private static double outputWhileMetering(PreviewSession session, SchematicDesign design, String metered) {
        SweepSettings settings = overV2(design, metered);
        settings.nextX(design);
        return run(session, design, settings).x()[0];
    }

    private static SweepSettings overV2(SchematicDesign design, String metered) {
        SweepSettings settings = new SweepSettings();
        settings.nextVariable(design, Bench.part(design, "V2"));
        assertEquals("V2", settings.variable(design).orElseThrow().name());
        if (metered != null) {
            settings.nextY(design, Bench.part(design, metered));
            assertEquals(new Reading.Through(metered), settings.y(design).orElseThrow());
        }
        return settings;
    }

    private static CurveResult.Trace run(PreviewSession session, SchematicDesign design, SweepSettings settings) {
        return assertInstanceOf(CurveResult.Sweep.class, new CurveCalculation(design, settings.request(design),
                circuit -> session.inPresentState(circuit, 1)).run()).traces().getFirst();
    }

    /** @return la tension de sortie, une fois qu'elle ne bouge plus d'une photo à l'autre */
    private static double settledOutput(PreviewSession session, SchematicDesign design, int revision)
            throws InterruptedException {
        int output = CircuitExtractor.netsOf(design).netAt(design.probes().getFirst()).orElseThrow();
        long deadlineNs = System.nanoTime() + 20_000_000_000L;
        double beforeV = Double.NaN;
        double beforeS = Double.NaN;
        while (System.nanoTime() < deadlineNs) {
            PreviewSnapshot shown = session.latest();
            if (shown.revision() == revision && shown.timeS() != beforeS) {
                double volts = shown.netVolts()[output];
                if (Math.abs(volts - beforeV) < 1.0e-4) {
                    return volts;
                }
                beforeV = volts;
                beforeS = shown.timeS();
            }
            Thread.sleep(5);
        }
        throw new AssertionError("L'aperçu ne se pose pas");
    }

    // ---- Réglages ------------------------------------------------------------------------------

    @Test
    @DisplayName("Une plage presque nulle est refusée")
    void tinyRangesAreRefused() {
        SchematicDesign design = lowPass(1.0e-7);
        BodeSettings bode = new BodeSettings();
        assertFalse(bode.setRange(1000.0, 1000.0000001));
        assertFalse(bode.setRange(1000.0, 1050.0));
        assertTrue(bode.setRange(1000.0, 1100.0));
        assertTrue(Bench.bode(design, bode).curve().size() >= 5);

        SchematicDesign divider = new Bench("CMOS").volts("V1", 5.0, "A", "0").resistor("R1", 1.0e3, "A", "B")
                .resistor("R2", 1.0e3, "B", "0").probe("B").design();
        SweepSettings sweep = new SweepSettings();
        assertFalse(sweep.setRange(divider, new Range(5.0, 5.0000001)));
        assertFalse(sweep.setRange(divider, new Range(-5.0, -5.0000001)));
        assertTrue(sweep.setRange(divider, new Range(5.0, 5.01)));
        assertTrue(sweep.setRange(divider, new Range(1.0e-3, -1.0e-3))); // petite plage, mais autour de zéro
        sweep.nextVariable(divider, Bench.part(divider, "R1"));
        assertFalse(sweep.setRange(divider, new Range(1.0e3, 1.0e3 + 1.0e-6)));
    }

    @ParameterizedTest
    @EnumSource(names = {"VCF", "VCF_RESONANT", "VCF_JFET", "VCA"})
    @DisplayName("Module audio : l'entrée d'office est celle qui porte le son, pas une commande à 0 V")
    void audioInputComesFirst(ModuleExample example) {
        SchematicDesign design = example.design();
        assertEquals("JA", new BodeSettings().input(design).orElseThrow().name());
    }

    @Test
    @DisplayName("Sur ±12 V, une source à 0 V balaie des deux côtés : un trigger centré bascule d'office")
    void symmetricSupplySweepsBothWays() {
        SchematicDesign design = trigger(0.0);
        SweepSettings settings = new SweepSettings();
        assertEquals(Optional.of(new Range(-12.0, 12.0)), settings.range(design));
        CurveResult.Sweep sweep = Bench.sweep(design, settings);
        assertTrue(Bench.at(sweep.traces().get(0), 0.0) > 9.0);
        assertTrue(Bench.at(sweep.traces().get(1), 0.0) < -9.0);
        // Une source déjà réglée garde sa plage, et une carte sans rail négatif part de zéro.
        assertEquals(Optional.of(new Range(0.0, 3.0)), settings.range(trigger(3.0)));
        SchematicDesign cmos = new Bench("CMOS").volts("V1", 0.0, "A", "0").resistor("R1", 1.0e3, "A", "0").design();
        assertEquals(Optional.of(new Range(0.0, 5.0)), new SweepSettings().range(cmos));
    }

    @Test
    @DisplayName("Le courant d'un jack d'entrée est positif quand il débite, comme celui d'une source")
    void jackCurrentIsDelivered() {
        SchematicDesign design = new Bench("AUDIO")
                .add("jack", "J1", Map.of("jack_input", 1.0, "offset", 5.0, "amplitude", 0.0), "A", "0")
                .resistor("R1", 1.0e3, "A", "0").design();
        SweepSettings settings = new SweepSettings();
        assertEquals(new Reading.Through("J1"), settings.y(design).orElseThrow());
        // 5 V à travers le 1 kΩ du module voisin, puis 1 kΩ.
        assertEquals(2.5e-3, Bench.at(Bench.sweep(design, settings).traces().getFirst(), 5.0), 1.0e-6);

        // Un jack de sortie, lui, est une charge : le courant y entre.
        SchematicDesign output = new Bench("AUDIO").volts("V1", 5.0, "A", "0")
                .add("jack", "J1", Map.of("jack_input", 0.0), "A", "0").design();
        SweepSettings load = new SweepSettings();
        load.nextY(output, Bench.part(output, "J1"));
        assertEquals(5.0e-5, Bench.at(Bench.sweep(output, load).traces().getFirst(), 5.0), 1.0e-8);
    }

    @Test
    @DisplayName("Les choix d'office suivent chaque retouche du dessin")
    void defaultsFollowTheDrawing() {
        SchematicDesign before = lowPass(1.0e-8);
        SchematicDesign after = highPass();
        BodeSettings bode = new BodeSettings();
        SweepSettings sweep = new SweepSettings();
        for (SchematicDesign design : List.of(before, after, before)) {
            assertEquals(new BodeSettings().input(design), bode.input(design));
            assertEquals(new BodeSettings().probe(design), bode.probe(design));
            assertEquals(new SweepSettings().variable(design), sweep.variable(design));
            assertEquals(new SweepSettings().y(design), sweep.y(design));
        }
        SchematicDesign silent = new Bench("CMOS").resistor("R1", 1.0e3, "A", "0").design();
        assertEquals(Optional.empty(), bode.input(silent));
        assertEquals(Optional.empty(), bode.probe(silent));
    }
}
