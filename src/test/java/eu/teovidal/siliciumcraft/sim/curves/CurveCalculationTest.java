package eu.teovidal.siliciumcraft.sim.curves;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import eu.teovidal.siliciumcraft.sim.analog.Component;
import eu.teovidal.siliciumcraft.sim.analog.OpAmpModel;
import eu.teovidal.siliciumcraft.sim.analog.VoltageSource;
import eu.teovidal.siliciumcraft.sim.analog.Waveform;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult.Reason;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ExtractedCircuit;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSession;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSnapshot;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/** Des schémas entiers, des réglages d'office à la courbe. */
class CurveCalculationTest {

    private static final Optional<Part> NOTHING = Optional.empty();

    // ---- Bode ------------------------------------------------------------------------------

    @Test
    @DisplayName("Passe-bas RC : coupure à 1/(2πRC), sans aucun réglage")
    void lowPass() {
        SchematicDesign design = new Bench("CMOS").add("sine_source", "V1", Map.of("offset", 2.0), "IN", "0")
                .resistor("R1", 1.0e3, "IN", "OUT").add("capacitor", "C1", Map.of("farads", 1.0e-7), "OUT", "0")
                .probe("IN", "OUT").design();
        CurveResult.Bode bode = Bench.bode(design, new BodeSettings());
        double cutoffHz = 1.0 / (2.0 * Math.PI * 1.0e3 * 1.0e-7);
        assertEquals(cutoffHz, bode.measures().cutoffs().getFirst().hertz(), cutoffHz * 5.0e-3);
        assertEquals("", bode.ratioUnit());
        assertFalse(bode.severalStates());
        assertFalse(bode.loop());
    }

    @Test
    @DisplayName("Unité du gain : volts par ampère, ampères par volt")
    void ratioUnits() {
        SchematicDesign design = new Bench("CMOS").add("current_source", "I1", Map.of(), "A", "0")
                .resistor("R1", 1.0e3, "A", "B").add("ammeter", "A1", Map.of(), "B", "0").probe("A", "A1").design();
        BodeSettings settings = new BodeSettings();
        CurveResult.Bode ohms = Bench.bode(design, settings);
        assertEquals("Ω", ohms.ratioUnit());
        assertEquals(60.0, ohms.measures().maxGainDb(), 1.0e-3);
        settings.nextProbe(design);
        CurveResult.Bode plain = Bench.bode(design, settings);
        assertEquals("", plain.ratioUnit());
        assertEquals(0.0, plain.measures().maxGainDb(), 1.0e-3);

        SchematicDesign driven = new Bench("CMOS").volts("V1", 5.0, "A", "0").resistor("R1", 1.0e3, "A", "B")
                .add("ammeter", "A1", Map.of(), "B", "0").probe("A1").design();
        CurveResult.Bode siemens = Bench.bode(driven, new BodeSettings());
        assertEquals("S", siemens.ratioUnit());
        assertEquals(-60.0, siemens.measures().maxGainDb(), 1.0e-3);
    }

    /** Étage à triode : R_a 100 kΩ sous 250 V, R_k 1,5 kΩ découplée. */
    private static SchematicDesign triodeStage() {
        return new Bench("TUBE").add("sine_source", "V1", Map.of("amplitude", 0.1), "G", "0")
                .add("triode", "V2", Map.of(), "P", "G", "K").resistor("R1", 100.0e3, "VCC", "P")
                .resistor("R2", 1.5e3, "K", "0").add("capacitor", "C1", Map.of("farads", 1.0e-4), "K", "0")
                .probe("P").design();
    }

    @Test
    @DisplayName("Carte à tubes : la haute tension est établie, elle ne vaut pas 0 V comme à t = 0")
    void tubeStageIsPowered() {
        double gainDb = Bench.bode(triodeStage(), new BodeSettings()).measures().maxGainDb();
        assertTrue(gainDb > 30.0 && gainDb < 40.0, gainDb + " dB");
    }

    @Test
    @DisplayName("Un sinus est figé à sa moyenne, même si un réglage en direct a décalé sa phase")
    void shiftedSineRestsAtItsMean() {
        SchematicDesign design = new Bench("CMOS").add("sine_source", "V1", Map.of("offset", 0.7), "B", "0")
                .add("npn", "Q1", Map.of(), "B", "C", "0").resistor("R1", 1.0e3, "VCC", "C").probe("C").design();
        CurveRequest request = new BodeSettings().request(design);
        CurveResult.Bode neat = assertInstanceOf(CurveResult.Bode.class, Bench.run(design, request));
        CurveResult.Bode shifted = assertInstanceOf(CurveResult.Bode.class,
                new CurveCalculation(design, request, circuit -> circuit.circuit().components().stream()
                        .map(CurveCalculationTest::quarterTurn).toList()).run());
        assertArrayEquals(neat.curve().gainDb(), shifted.curve().gainDb(), 1.0e-9);
    }

    private static Component quarterTurn(Component component) {
        return component instanceof VoltageSource source
                && source.waveform() instanceof Waveform.Sine sine
                ? new VoltageSource(source.plus(), source.minus(),
                new Waveform.Sine(sine.offsetV(), sine.amplitudeV(),
                        sine.frequencyHz(), Math.PI / 2.0)) : component;
    }

    @Test
    @DisplayName("Boucle d'un AOP : gain unité au produit gain-bande × taux de retour, sans ouvrir la boucle")
    void loopGain() {
        SchematicDesign design = new Bench("AUDIO").volts("V1", 0.0, "IN", "0")
                .add("op_amp_audio", "U1", Map.of(), "IN", "FB", "OUT", "VCC", "VEE")
                .add("ammeter", "A1", Map.of(), "OUT", "BACK").resistor("R1", 9.0e3, "BACK", "FB")
                .resistor("R2", 1.0e3, "FB", "0").design();
        BodeSettings settings = new BodeSettings();
        settings.nextInput(design, Bench.part(design, "A1"));
        assertTrue(settings.setRange(1.0, 1.0e7));
        CurveResult.Bode bode = Bench.bode(design, settings);
        assertTrue(bode.loop());
        double expectedHz = 0.1 * OpAmpModel.TL072.gainBandwidthHz();
        assertEquals(expectedHz, bode.measures().unityGain().orElseThrow().hertz(), expectedHz * 5.0e-3);
        assertEquals(90.0, bode.measures().unityGain().orElseThrow().phaseMarginDeg(), 3.0);
    }

    @Test
    @DisplayName("Refus : oscillateur, défaut du schéma, sortie qui ne dépend pas de l'entrée, sonde en l'air")
    void refusals() {
        // Astable à AOP : le condensateur charge et décharge entre les deux seuils.
        SchematicDesign astable = new Bench("AUDIO").add("op_amp_audio", "U1", Map.of(), "P", "N", "OUT", "VCC", "VEE")
                .resistor("R1", 1.0e4, "OUT", "P").resistor("R2", 1.0e4, "P", "0").resistor("R3", 1.0e4, "OUT", "N")
                .add("capacitor", "C1", Map.of("farads", 1.0e-7), "N", "0").volts("V1", 1.0, "X", "0")
                .resistor("R4", 1.0e6, "X", "N").probe("OUT").design();
        assertEquals(Reason.OSCILLATES, refused(astable).reason());

        SchematicDesign floating = new Bench("CMOS").volts("V1", 1.0, "A", "0").resistor("R1", 1.0e3, "A", "0")
                .resistor("R2", 1.0e3, "X", "Y").probe("A").design();
        CurveResult.Refused defect = refused(floating);
        assertEquals(Reason.DEFECT, defect.reason());
        assertEquals(ErcIssue.Code.FLOATING_NODE, defect.issue().orElseThrow().code());

        SchematicDesign apart = new Bench("CMOS").volts("V1", 1.0, "A", "0").resistor("R1", 1.0e3, "A", "0")
                .resistor("R2", 1.0e3, "VCC", "B").resistor("R3", 1.0e3, "B", "0").probe("B").design();
        assertEquals(Reason.NO_SIGNAL, refused(apart).reason());

        SchematicDesign design = new Bench("CMOS").volts("V1", 1.0, "A", "0").resistor("R1", 1.0e3, "A", "0").design();
        SchematicDesign nowhere = design.withProbes(List.of(
                new GridPoint(-40, -40)));
        assertEquals(Reason.LOOSE_PROBE, refused(nowhere).reason());
        SweepSettings sweep = new SweepSettings();
        sweep.nextY(nowhere, NOTHING);
        assertEquals(Reason.LOOSE_PROBE, assertInstanceOf(CurveResult.Refused.class,
                Bench.run(nowhere, sweep.request(nowhere))).reason());
    }

    private static CurveResult.Refused refused(SchematicDesign design) {
        return assertInstanceOf(CurveResult.Refused.class, Bench.run(design, new BodeSettings().request(design)));
    }

    // ---- Balayage --------------------------------------------------------------------------

    @Test
    @DisplayName("I_C(V_CE) pour cinq I_B : un seul geste, choisir la famille")
    void transistorFamily() {
        SchematicDesign design = new Bench("CMOS").volts("V1", 10.0, "C", "0")
                .add("current_source", "I1", Map.of("amps", 50.0e-6), "B", "0")
                .add("npn", "Q1", Map.of(), "B", "C", "0").design();
        SweepSettings settings = new SweepSettings();
        settings.nextFamily(design, NOTHING);
        CurveResult.Sweep sweep = Bench.sweep(design, settings);
        assertEquals("V", sweep.xUnit());
        assertEquals("A", sweep.yUnit());
        assertEquals(0, sweep.missing());
        List<CurveResult.Trace> forward = sweep.traces().stream().filter(trace -> !trace.back()).toList();
        assertEquals(5, forward.size());
        for (int i = 0; i < 5; i++) {
            assertEquals(10.0e-6 * (i + 1), forward.get(i).familyValue(), 1.0e-12);
            double collectorA = Bench.at(forward.get(i), 5.0);
            assertEquals(1.0, collectorA / (100.0 * forward.get(i).familyValue()), 0.6, collectorA + " A");
            assertTrue(collectorA > 0.0); // débité par la source, donc positif
        }
        // Le courant du collecteur, mesuré dans le transistor lui-même, est le même.
        settings.nextY(design, Bench.part(design, "Q1"));
        CurveResult.Sweep inside = Bench.sweep(design, settings);
        assertEquals(new Reading.Through("Q1"), settings.y(design).orElseThrow());
        for (int i = 0; i < 5; i++) {
            assertEquals(Bench.at(forward.get(i), 5.0), Bench.at(inside.traces().get(2 * i), 5.0), 1.0e-9);
        }
    }

    @Test
    @DisplayName("Courant d'un composant : un ampèremètre caché ne change rien au circuit")
    void hiddenAmmeter() {
        SchematicDesign design = new Bench("CMOS").volts("V1", 10.0, "A", "0").resistor("R1", 1.0e3, "A", "B")
                .resistor("R2", 1.0e3, "B", "0").resistor("R3", 1.0e3, "B", "0").design();
        for (Map.Entry<String, Double> expected : Map.of("R1", 6.6667e-3, "R2", 3.3333e-3, "V1", 6.6667e-3).entrySet()) {
            SweepSettings settings = new SweepSettings();
            if (!expected.getKey().equals("V1")) {
                settings.nextY(design, Bench.part(design, expected.getKey()));
            }
            assertEquals(expected.getValue(), Bench.at(Bench.sweep(design, settings).traces().getFirst(), 10.0), 1.0e-6,
                    expected.getKey());
        }
    }

    @Test
    @DisplayName("Zener : elle bloque, puis tient sa tension")
    void zener() {
        SchematicDesign design = new Bench("CMOS").volts("V1", 12.0, "IN", "0").resistor("R1", 1.0e3, "IN", "Z")
                .add("zener", "DZ1", Map.of("volts", 5.1), "0", "Z").probe("Z").design();
        SweepSettings settings = new SweepSettings();
        CurveResult.Trace volts = Bench.sweep(design, settings).traces().getFirst();
        assertEquals(3.0, Bench.at(volts, 3.0), 0.05);
        assertEquals(5.1, Bench.at(volts, 12.0), 0.2);
        // Sa caractéristique : son courant en fonction de sa tension.
        settings.nextY(design, Bench.part(design, "DZ1"));
        settings.nextX(design);
        CurveResult.Sweep own = Bench.sweep(design, settings);
        CurveResult.Trace trace = own.traces().getFirst();
        assertEquals("V", own.xUnit());
        int last = trace.x().length - 1;
        assertEquals(volts.y()[last], trace.x()[last], 1.0e-9);
        assertEquals(-(12.0 - trace.x()[last]) / 1.0e3, trace.y()[last], 1.0e-8); // il sort par l'anode
    }

    @Test
    @DisplayName("Trigger de Schmitt : l'hystérésis se voit sans aucun réglage")
    void schmitt() {
        SchematicDesign design = new Bench("AUDIO").add("sine_source", "V1", Map.of("amplitude", 10.0), "IN", "0")
                .add("op_amp_audio", "U1", Map.of(), "P", "IN", "OUT", "VCC", "VEE").resistor("R1", 10.0e3, "OUT", "P")
                .resistor("R2", 10.0e3, "P", "0").probe("IN", "OUT").design();
        CurveResult.Sweep sweep = Bench.sweep(design, new SweepSettings());
        assertEquals(2, sweep.traces().size());
        CurveResult.Trace forward = sweep.traces().get(0);
        CurveResult.Trace back = sweep.traces().get(1);
        assertTrue(back.back());
        // Au milieu, la sortie est haute à l'aller et basse au retour.
        assertTrue(Bench.at(forward, 0.0) > 9.0);
        assertTrue(Bench.at(back, 0.0) < -9.0);
        for (double inputV : new double[] {-9.0, 9.0}) {
            assertEquals(Bench.at(forward, inputV), Bench.at(back, inputV), 1.0e-3);
        }
    }

    @Test
    @DisplayName("Potentiomètre : la position change les deux résistances, et la famille s'espace en rapports égaux")
    void potentiometer() {
        SchematicDesign design = new Bench("CMOS").add("potentiometer", "RV1", Map.of("ohms", 1.0e4), "0", "VCC", "W")
                .resistor("R1", 1.0e6, "W", "0").probe("W").design();
        SweepSettings settings = new SweepSettings();
        settings.nextVariable(design, Bench.part(design, "RV1"));
        CurveResult.Sweep sweep = Bench.sweep(design, settings);
        assertEquals("", sweep.xUnit());
        assertEquals(2.5, Bench.at(sweep.traces().getFirst(), 0.5), 0.01);
        assertEquals(1.25, Bench.at(sweep.traces().getFirst(), 0.25), 0.01);
        assertTrue(settings.setRange(design, new Range(1.0, 0.0))); // en descendant
        assertEquals(1.25, Bench.at(Bench.sweep(design, settings).traces().getFirst(), 0.25), 0.01);

        settings.nextFamily(design, Bench.part(design, "R1"));
        assertTrue(settings.setFamilyRange(design, new Range(1.0e2, 1.0e6)));
        List<Double> values = Bench.sweep(design, settings).traces().stream().filter(trace -> !trace.back())
                .map(CurveResult.Trace::familyValue).toList();
        for (int i = 0; i < 5; i++) {
            assertEquals(Math.pow(10.0, 2 + i), values.get(i), values.get(i) * 1.0e-9);
        }
    }

    // ---- État affiché ----------------------------------------------------------------------

    @ParameterizedTest(name = "sortie poussée vers {0} V")
    @ValueSource(doubles = {-6.0, 6.0})
    @DisplayName("Une bascule est analysée dans l'état que montre l'aperçu")
    void latchInItsPresentState(double pushV) throws InterruptedException {
        SchematicDesign pushed = trigger(pushV);
        SchematicDesign released = trigger(0.0);
        double sign = -Math.signum(pushV);
        try (PreviewSession session = new PreviewSession()) {
            session.start(1, CircuitExtractor.forPreview(pushed), pushed.probes(), TimeBase.DEFAULT);
            awaitOutput(session, 1, sign);
            assertTrue(session.adjust(2, CircuitExtractor.forPreview(released), released.probes(),
                    TimeBase.DEFAULT));
            awaitOutput(session, 2, sign);
            CurveResult.Bode bode = assertInstanceOf(CurveResult.Bode.class, new CurveCalculation(released,
                    new BodeSettings().request(released), circuit -> session.inPresentState(circuit, 1)).run());
            assertTrue(bode.severalStates());
            // La sortie saturée se lit dans un balayage qui part de l'état présent.
            SweepSettings sweep = new SweepSettings();
            assertTrue(sweep.setRange(released, new Range(0.0, 1.0)));
            CurveResult.Sweep swept = assertInstanceOf(CurveResult.Sweep.class, new CurveCalculation(released,
                    sweep.request(released), circuit -> session.inPresentState(circuit, 1)).run());
            assertEquals(sign, Math.signum(swept.traces().getFirst().y()[0]));
            // Une simulation relancée depuis (révision 3) ne donne plus son état.
            ExtractedCircuit fresh = CircuitExtractor.forPreview(released);
            assertEquals(fresh.circuit().components(), session.inPresentState(fresh, 3));
        }
    }

    /** Trigger de Schmitt inverseur : à 0 V, il garde l'état où il a été poussé. */
    private static SchematicDesign trigger(double volts) {
        return new Bench("AUDIO").volts("V1", volts, "IN", "0")
                .add("op_amp_audio", "U1", Map.of(), "P", "IN", "OUT", "VCC", "VEE").resistor("R1", 10.0e3, "OUT", "P")
                .resistor("R2", 10.0e3, "P", "0").add("capacitor", "C1", Map.of("farads", 1.0e-10), "P", "0")
                .probe("OUT").design();
    }

    private static void awaitOutput(PreviewSession session, int revision, double sign) throws InterruptedException {
        SchematicDesign design = trigger(0.0);
        int output = CircuitExtractor.netsOf(design).netAt(design.probes().getFirst()).orElseThrow();
        long deadlineNs = System.nanoTime() + 20_000_000_000L;
        while (System.nanoTime() < deadlineNs) {
            PreviewSnapshot shown = session.latest();
            if (shown.revision() == revision && shown.netVolts()[output] * sign > 9.0) {
                return;
            }
            Thread.sleep(5);
        }
        throw new AssertionError("L'aperçu n'a pas atteint l'état attendu");
    }
}
