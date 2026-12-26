package eu.teovidal.siliciumcraft.sim.schematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.invention.InventionBench;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.invention.LogicFamily;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue.Code;
import eu.teovidal.siliciumcraft.sim.scope.Measurements;
import eu.teovidal.siliciumcraft.sim.scope.ScopeCapture;
import eu.teovidal.siliciumcraft.sim.scope.TriggerSettings;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Tests du chemin complet : dessin → circuit → simulation, banc d'invention et contrôles. */
class SchematicTest {

    private static Part part(String kind, String ref, int x, int y, Map<String, Double> values) {
        return new Part(kind, x, y, Orientation.R0, ref, values);
    }

    private static Part part(String kind, String ref, int x, int y) {
        return part(kind, ref, x, y, Map.of());
    }

    private static SchematicDesign design(List<Part> parts, List<WireSegment> wires,
                                          GridPoint... probes) {
        return new SchematicDesign("test", "CMOS", parts, wires, List.of(probes));
    }

    /*
     *   V1 (5 V)     R1 = 1 kΩ       R2 = 2 kΩ
     *    + ●──────────▭──────●────────▭────┐
     *      │             (6,0)             ⏚        V(6,0) = 5 × 2/3 = 3,333 V
     *    - ⏚
     */
    private static SchematicDesign divider(GridPoint... probes) {
        return design(List.of(
                part("dc_source", "V1", 0, 2),            // + en (0,0), − en (0,4)
                part("ground", "GND", 0, 4),
                part("resistor", "R1", 3, 0),             // broches (1,0) et (5,0)
                part("resistor", "R2", 9, 0, Map.of("ohms", 2_000.0)), // broches (7,0) et (11,0)
                part("ground", "GND", 11, 0)),
                List.of(new WireSegment(0, 0, 1, 0), new WireSegment(5, 0, 7, 0)), probes);
    }

    /** Inverseur CMOS : PMOS (source en haut) au-dessus du NMOS. */
    private static SchematicDesign inverter() {
        return design(List.of(
                part("pmos", "M1", 0, 0),   // G (−2,0), S (1,−2), D (1,2)
                part("nmos", "M2", 0, 4),   // G (−2,4), D (1,2), S (1,6) : drains déjà en contact
                part("supply", "VCC", 1, -2),
                part("ground", "GND", 1, 6),
                part("input", "A", -4, 2),
                part("output", "Y", 3, 2)),
                List.of(new WireSegment(-2, 0, -2, 4), new WireSegment(-4, 2, -2, 2),
                        new WireSegment(1, 2, 3, 2)));
    }

    /** Attend une photo de la simulation qui remplit la condition (5 s au plus). */
    private static PreviewSnapshot await(PreviewSession session,
                                         java.util.function.Predicate<PreviewSnapshot> condition)
            throws InterruptedException {
        long deadlineNs = System.nanoTime() + 5_000_000_000L;
        while (System.nanoTime() < deadlineNs) {
            PreviewSnapshot snapshot = session.latest();
            if (condition.test(snapshot)) {
                return snapshot;
            }
            Thread.sleep(5);
        }
        throw new AssertionError("Rien après 5 s ; dernière photo : " + session.latest());
    }

    @Test
    @DisplayName("Chaque type du catalogue se pose, se valide et se dessine")
    void everyKindIsUsable() {
        for (ComponentKind kind : ComponentCatalog.all()) {
            Part part = kind.create("X1");
            assertEquals(List.of(), DesignValidator.validate(design(List.of(part), List.of())),
                    kind.id());
            assertTrue(!kind.symbol().apply(part).isEmpty(), kind.id());
            assertTrue(kind.params().size() <= SchematicLimits.MAX_VALUES, kind.id());
        }
    }

    @Test
    @DisplayName("Diviseur dessiné : 3,333 V et 1,667 mA à l'aperçu")
    void previewSimulatesTheDrawing() throws InterruptedException {
        SchematicDesign divider = divider(new GridPoint(6, 0));
        ExtractedCircuit circuit = CircuitExtractor.forPreview(divider);
        try (PreviewSession session = new PreviewSession()) {
            session.start(7, circuit, divider.probes(), TimeBase.DEFAULT);
            PreviewSnapshot snapshot = await(session, s -> s.revision() == 7 && s.scope().timesS().length > 0);

            assertTrue(snapshot.issue().isEmpty(), snapshot.toString());
            double[] samples = snapshot.scope().values()[0];
            assertEquals(5.0 * 2.0 / 3.0, samples[samples.length - 1], 1.0e-3);
            int net = circuit.nets().netAt(new GridPoint(6, 0)).orElseThrow();
            assertEquals(5.0 * 2.0 / 3.0, snapshot.netVolts()[net], 1.0e-3);
        }
    }

    @Test
    @DisplayName("Ampèremètre : une sonde posée dessus mesure un courant")
    void ammeterProbeMeasuresCurrent() throws InterruptedException {
        // R2 de 2 kΩ, puis un ampèremètre vers la masse : 5 V / 3 kΩ = 1,667 mA.
        SchematicDesign divider = divider();
        List<Part> parts = new ArrayList<>(divider.parts());
        parts.set(4, part("ammeter", "A1", 13, 0)); // + en (11,0), − en (15,0)
        parts.add(part("ground", "GND", 15, 0));
        GridPoint center = new GridPoint(13, 0);
        SchematicDesign measured = design(parts, divider.wires(), center);
        try (PreviewSession session = new PreviewSession()) {
            session.start(1, CircuitExtractor.forPreview(measured), measured.probes(), TimeBase.DEFAULT);
            ScopeCapture scope = await(session, s -> s.revision() == 1 && s.scope().timesS().length > 0).scope();

            assertTrue(scope.current()[0]);
            assertEquals(5.0 / 3_000.0, scope.values()[0][0], 1.0e-6);
        }
    }

    /* V1 (5 V), R1, puis C1 vers la masse : la sonde est sur le condensateur. */
    private static SchematicDesign charge(double ohms, double volts) {
        return design(List.of(
                part("dc_source", "V1", 0, 2, Map.of("volts", volts)),
                part("ground", "GND", 0, 4),
                part("resistor", "R1", 3, 0, Map.of("ohms", ohms)),
                part("capacitor", "C1", 9, 0),            // broches (7,0) et (11,0), 1 µF
                part("ground", "GND", 11, 0)),
                List.of(new WireSegment(0, 0, 1, 0), new WireSegment(5, 0, 7, 0)), new GridPoint(6, 0));
    }

    private static boolean adjust(PreviewSession session, int revision, SchematicDesign design,
                                  TimeBase timeBase) {
        return session.adjust(revision, CircuitExtractor.forPreview(design), design.probes(), timeBase);
    }

    @Test
    @DisplayName("Réglage en direct : le condensateur garde sa charge quand R, puis la source, changent")
    void adjustingKeepsTheCapacitorCharge() throws InterruptedException {
        SchematicDesign fast = charge(1.0e3, 5.0); // τ = 1 ms
        try (PreviewSession session = new PreviewSession()) {
            assertTrue(!adjust(session, 1, fast, TimeBase.DEFAULT), "rien ne tourne encore");
            session.start(1, CircuitExtractor.forPreview(fast), fast.probes(), TimeBase.DEFAULT);
            double chargedS = await(session, s -> s.scope().last(0) > 4.99).timeS();

            // τ = 1 s : relancé à zéro, le condensateur resterait près de 0 V.
            assertTrue(adjust(session, 2, charge(1.0e6, 5.0), TimeBase.DEFAULT));
            PreviewSnapshot slow = await(session, s -> s.revision() == 2);
            assertTrue(slow.timeS() > chargedS, "le temps continue");
            assertEquals(5.0, slow.scope().last(0), 0.01);

            // Source à 0 V : décharge lente, à partir de 5 V.
            assertTrue(adjust(session, 3, charge(1.0e6, 0.0), TimeBase.DEFAULT));
            PreviewSnapshot off = await(session, s -> s.revision() == 3 && s.timeS() > slow.timeS() + 2.0e-3);
            double expectedV = slow.scope().last(0) * Math.exp(-(off.timeS() - slow.timeS()) / 1.0);
            assertEquals(expectedV, off.scope().last(0), 0.05);

            // La base de temps se change aussi sans relancer.
            assertTrue(adjust(session, 4, charge(1.0e6, 0.0), TimeBase.DEFAULT.faster()));
            PreviewSnapshot zoomed = await(session, s -> s.revision() == 4 && s.scope().timesS().length > 0);
            assertTrue(zoomed.timeS() > off.timeS());
            assertEquals(off.scope().last(0), zoomed.scope().last(0), 0.1);

            // Un composant de plus change la forme du circuit : il faut relancer.
            assertTrue(!adjust(session, 5, divider(new GridPoint(6, 0)), TimeBase.DEFAULT));
        }
    }

    @Test
    @DisplayName("Même disposition : une valeur ne relance pas, un composant déplacé ou un fil si")
    void sameLayoutIgnoresValues() {
        SchematicDesign base = charge(1.0e3, 5.0);
        assertTrue(SchematicEditor.sameLayout(base, charge(2.0e3, 0.0).withProbes(List.of())));
        List<Part> moved = new ArrayList<>(base.parts());
        moved.set(2, moved.get(2).movedBy(1, 0));
        assertTrue(!SchematicEditor.sameLayout(base, base.withParts(moved)));
        assertTrue(!SchematicEditor.sameLayout(base, divider()));
    }

    /* V1 (5 V) sur une résistance de 1/4 W. */
    private static SchematicDesign load(double ohms) {
        return design(List.of(
                part("dc_source", "V1", 0, 2),
                part("ground", "GND", 0, 4),
                part("resistor", "R1", 3, 0, Map.of("ohms", ohms)),
                part("ground", "GND", 5, 0)),
                List.of(new WireSegment(0, 0, 1, 0)));
    }

    @Test
    @DisplayName("Claquage : une simulation arrêtée refuse les réglages")
    void burntSessionRefusesAdjustments() throws InterruptedException {
        SchematicDesign overload = load(2.5); // 10 W
        try (PreviewSession session = new PreviewSession()) {
            session.start(1, CircuitExtractor.forPreview(overload), List.of(), TimeBase.DEFAULT);
            await(session, s -> s.burn().isPresent());
            assertTrue(!adjust(session, 2, load(2.6), TimeBase.DEFAULT));
        }
    }

    @Test
    @DisplayName("Claquage : changer tôt la base de temps n'empêche pas de griller")
    void timeBaseChangeKeepsHeating() throws InterruptedException {
        SchematicDesign overload = load(25.0); // 1 W : grille en 10 s environ
        try (PreviewSession session = new PreviewSession()) {
            session.start(1, CircuitExtractor.forPreview(overload), List.of(), TimeBase.DEFAULT);
            Thread.sleep(300);
            assertTrue(adjust(session, 2, overload, new TimeBase(9))); // 1 µs/div
            long deadlineNs = System.nanoTime() + 30_000_000_000L;
            while (session.latest().burn().isEmpty() && System.nanoTime() < deadlineNs) {
                Thread.sleep(20);
            }
            assertEquals("R1", session.latest().burn().orElseThrow().part().ref());
        }
    }

    @Test
    @DisplayName("Monocoup : le front du démarrage est pris, au premier départ comme après une relance")
    void singleShotCatchesTheStartup() throws InterruptedException {
        SchematicDesign fast = charge(50.0, 5.0); // τ = 50 µs
        TriggerSettings single = TriggerSettings.DEFAULT.withMode(TriggerSettings.Mode.SINGLE).withLevel(2.5);
        try (PreviewSession session = new PreviewSession()) {
            for (int revision = 1; revision <= 2; revision++) {
                session.setTrigger(revision == 1 ? single : single.rearmed());
                session.start(revision, CircuitExtractor.forPreview(fast), fast.probes(), TimeBase.DEFAULT);
                int wanted = revision;
                ScopeCapture scope = await(session, s -> s.revision() == wanted
                        && s.scope().state() == ScopeCapture.State.STOPPED).scope();
                assertEquals(50.0e-6 * Math.log(2.0), scope.triggerS(), 3.0e-6);
            }
        }
    }

    @Test
    @DisplayName("Aperçu : un défaut est placé sur le schéma, et close() arrête le fil")
    void previewReportsFailuresAndStops() throws InterruptedException {
        // Deux sources de 5 V en parallèle.
        SchematicDesign loop = design(List.of(part("dc_source", "V1", 0, 2),
                part("dc_source", "V2", 4, 2), part("ground", "GND", 0, 4)),
                List.of(new WireSegment(0, 0, 4, 0), new WireSegment(0, 4, 4, 4)));
        PreviewSession session = new PreviewSession();
        session.start(1, CircuitExtractor.forPreview(loop), List.of(), TimeBase.DEFAULT);
        ErcIssue issue = await(session, s -> s.issue().isPresent()).issue().orElseThrow();
        assertEquals(Code.SOURCE_LOOP, issue.code());
        assertEquals(new GridPoint(0, 2), issue.at());

        session.start(2, CircuitExtractor.forPreview(divider()), List.of(), TimeBase.DEFAULT);
        await(session, s -> s.revision() == 2);
        session.close();
        Thread.sleep(100);
        double stoppedS = session.latest().timeS();
        Thread.sleep(100);
        assertEquals(stoppedS, session.latest().timeS(), "le temps simulé n'avance plus");
    }

    /*
     * 1 Ω sous 5 V : 25 W, cent fois la limite. L'aperçu à 1 ms/div tourne 100 fois au ralenti : sans
     * la chaleur du temps réel, il faudrait attendre 28 s ; avec elle, un peu plus d'une seconde.
     */
    @Test
    @DisplayName("Aperçu : une résistance de 1 Ω sous 5 V grille, et l'aperçu dit laquelle")
    void previewBurnsOverloadedResistor() throws InterruptedException {
        SchematicDesign design = design(List.of(part("dc_source", "V1", 0, 0),
                part("resistor", "R1", 2, -2, Map.of("ohms", 1.0)), part("ground", "GND", 4, -2),
                part("ground", "GND", 0, 2)), List.of());
        try (PreviewSession session = new PreviewSession()) {
            session.start(1, CircuitExtractor.forPreview(design), List.of(), TimeBase.DEFAULT);
            PreviewSnapshot photo = await(session, snapshot -> snapshot.burn().isPresent());

            PreviewSnapshot.Burn burn = photo.burn().orElseThrow();
            assertEquals("R1", burn.part().ref());
            assertEquals(Ratings.Quantity.POWER, burn.excess().quantity());
            assertEquals(25.0, burn.excess().value(), 0.01);
            assertTrue(photo.heat().get(burn.part()) >= Ratings.DESTRUCTION);
        }
    }

    /*
     * 5 V → 1 mH → 1 µF : la tension du condensateur oscille entre 0 et 10 V, avec T = 2π·√(L·C) = 199 µs.
     * Seules les résistances de 10 mΩ l'amortissent : 0,2 % par période. Euler implicite, au même pas,
     * en perdait 10 %.
     */
    @Test
    @DisplayName("Aperçu : un circuit LC oscille sans s'éteindre")
    void previewKeepsAnOscillatorAlive() throws InterruptedException {
        SchematicDesign design = design(List.of(part("dc_source", "V1", 0, 2),
                part("inductor", "L1", 2, 0, Map.of("henrys", 1.0e-3)),
                part("capacitor", "C1", 6, 0, Map.of("farads", 1.0e-6)),
                part("ground", "GND", 8, 0), part("ground", "GND", 0, 4)), List.of(), new GridPoint(4, 0));
        TimeBase timeBase = new TimeBase(16); // 200 µs/div
        try (PreviewSession session = new PreviewSession()) {
            session.start(1, CircuitExtractor.forPreview(design), design.probes(), timeBase);
            ScopeCapture scope = await(session, s -> s.timeS() >= 10 * timeBase.divisionS()).scope();

            double peak = Measurements.of(scope.timesS(), scope.values()[0], scope.endS() - 2 * timeBase.divisionS(),
                    scope.endS()).max();
            assertEquals(9.9, peak, 0.1);
        }
    }

    @Test
    @DisplayName("Inverseur dessiné : inventé par le banc")
    void drawnInverterIsInvented() {
        assertEquals(List.of(), DesignValidator.validate(inverter()));
        assertEquals(List.of(), ErcChecker.check(inverter()));

        InventionReport report =
                InventionBench.test(CircuitExtractor.forBench(inverter()), LogicFamily.CMOS_5V);

        assertEquals(GateType.NOT, assertInstanceOf(InventionReport.Accepted.class, report,
                report::toString).type());
    }

    @Test
    @DisplayName("Banc : broche manquante ou reliée à une autre")
    void benchRejectsBadPins() {
        List<Part> parts = inverter().parts();
        SchematicDesign noOutput = inverter().withParts(parts.subList(0, 5));
        assertEquals(Code.BENCH_PINS, assertThrows(ErcException.class,
                () -> CircuitExtractor.forBench(noOutput)).issue().code());

        List<WireSegment> wires = new ArrayList<>(inverter().wires());
        wires.add(new WireSegment(-2, 2, 1, 2)); // l'entrée touche la sortie
        assertEquals(Code.SHORTED_PORTS, assertThrows(ErcException.class,
                () -> CircuitExtractor.forBench(inverter().withWires(wires))).issue().code());
    }

    @Test
    @DisplayName("ERC : broche en l'air et masse absente, à la bonne position")
    void ercFindsDrawingMistakes() {
        List<ErcIssue> issues = ErcChecker.check(design(List.of(part("resistor", "R1", 0, 0)),
                List.of()));

        assertEquals(List.of(new ErcIssue(Code.NO_GROUND, new GridPoint(0, 0), ""),
                new ErcIssue(Code.UNCONNECTED_PIN, new GridPoint(-2, 0), "R1.1"),
                new ErcIssue(Code.UNCONNECTED_PIN, new GridPoint(2, 0), "R1.2")), issues);
    }

    @Test
    @DisplayName("Validation : tout ce qu'un client modifié pourrait envoyer est refusé")
    void validatorRejectsForgedDesigns() {
        Part r1 = part("resistor", "R1", 0, 0);
        assertRefused(Code.UNKNOWN_KIND, part("flux_capacitor", "F1", 0, 0));
        assertRefused(Code.OUT_OF_SHEET, part("resistor", "R1", 0, 100_000));
        assertRefused(Code.BAD_REF, part("resistor", "", 0, 0));
        assertRefused(Code.BAD_REF, part("resistor", "R1\n", 0, 0));
        assertRefused(Code.DUPLICATE_REF, r1, part("capacitor", "R1", 5, 5));
        assertRefused(Code.DUPLICATE_REF, part("input", "A", 0, 0), part("output", "A", 5, 5));
        assertRefused(Code.BAD_VALUE, part("resistor", "R1", 0, 0, Map.of("ohms", Double.NaN)));
        assertRefused(Code.BAD_VALUE, part("resistor", "R1", 0, 0, Map.of("ohms", 0.0)));
        assertRefused(Code.BAD_VALUE, part("resistor", "R1", 0, 0, Map.of("volts", 5.0)));
        // Chaque durée est permise, mais leur somme dépasse la période.
        assertRefused(Code.BAD_VALUE, part("pulse_source", "V1", 0, 0, Map.of("width", 1.0)));

        // Période infime mais non nulle : l'entrée est traitée comme fixe, sans planter.
        assertEquals(List.of(), DesignValidator.validate(design(
                List.of(part("input", "A", 0, 0, Map.of("period", 1.0e-322))), List.of())));

        List<Part> tooMany = new ArrayList<>();
        for (int i = 0; i <= SchematicLimits.MAX_PARTS; i++) {
            tooMany.add(part("ground", "GND", i, 0));
        }
        assertRefused(Code.TOO_LARGE, tooMany.toArray(Part[]::new));

        // Une même entrée posée deux fois est permise : c'est le même fil.
        assertEquals(List.of(), DesignValidator.validate(
                design(List.of(part("input", "A", 0, 0), part("input", "A", 5, 5)), List.of())));
    }

    private static void assertRefused(Code expected, Part... parts) {
        List<ErcIssue> issues = DesignValidator.validate(design(List.of(parts), List.of()));
        assertEquals(List.of(expected), issues.stream().map(ErcIssue::code).toList());
    }
}
