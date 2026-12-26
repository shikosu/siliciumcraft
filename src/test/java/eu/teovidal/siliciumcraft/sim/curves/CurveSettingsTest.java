package eu.teovidal.siliciumcraft.sim.curves;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.sim.curves.CurveRequest.Missing;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/** Ce que proposent les boutons de Bode et des courbes, sans rien calculer. */
class CurveSettingsTest {

    private static final Optional<Part> NOTHING = Optional.empty();

    private static List<String> names(List<Stimulus> all) {
        return all.stream().map(Stimulus::name).toList();
    }

    /** Un étage à transistor : tout ce qu'un schéma ordinaire peut contenir. */
    private static Bench stage() {
        return new Bench("CMOS").add("potentiometer", "RV1", Map.of(), "VCC", "0", "W").resistor("R1", 4.7e3, "VCC", "C")
                .volts("V1", 3.0, "D", "0").add("sine_source", "V2", Map.of("offset", 1.0, "amplitude", 0.5), "S", "0")
                .add("current_source", "I1", Map.of("amps", 2.0e-3), "C", "0")
                .add("ammeter", "A1", Map.of(), "C", "Q").resistor("R2", 1.0e3, "Q", ">IN");
    }

    @Test
    @DisplayName("Bode : le signal d'abord, puis l'alimentation, puis les boucles")
    void bodeInputs() {
        assertEquals(List.of("V2", "IN", "V1", "I1", "VCC", "A1"), names(Stimulus.inputs(stage().design())));
    }

    @Test
    @DisplayName("Balayage : les générateurs, puis les courants, les résistances et les potentiomètres")
    void sweepVariables() {
        assertEquals(List.of("V1", "V2", "IN", "VCC", "I1", "R1", "R2", "RV1"),
                names(Stimulus.variables(stage().design())));
    }

    @Test
    @DisplayName("Les rails d'une carte audio et un jack de sortie ne se règlent pas ; un jack d'entrée, si")
    void audioSources() {
        SchematicDesign design = new Bench("AUDIO").add("jack", "J1", Map.of("jack_input", 1.0), "IN", "0")
                .add("jack", "J2", Map.of(), "OUT", "0").resistor("R1", 1.0e3, "IN", "OUT")
                .resistor("R2", 1.0e3, "VCC", "OUT").design();
        assertEquals(List.of("J1"), names(Stimulus.inputs(design)));
        assertEquals(List.of("J1", "R1", "R2"), names(Stimulus.variables(design)));
        // Le générateur d'essai du jack : ± 5 V.
        assertEquals(new Range(-5.0, 5.0), new SweepSettings().range(design).orElseThrow());
    }

    @Test
    @DisplayName("Plages proposées : celle que le composant couvre déjà")
    void defaultRanges() {
        SchematicDesign design = stage().design();
        SweepSettings settings = new SweepSettings();
        Map<String, Range> expected = Map.of("V1", new Range(0.0, 3.0), "V2", new Range(0.5, 1.5),
                "IN", new Range(0.0, 5.0), "VCC", new Range(0.0, 5.0), "I1", new Range(0.0, 2.0e-3),
                "R1", new Range(470.0, 47.0e3), "R2", new Range(100.0, 10.0e3), "RV1", new Range(0.0, 1.0));
        for (int i = 0; i < expected.size(); i++) {
            String name = settings.variable(design).orElseThrow().name();
            Range range = settings.range(design).orElseThrow();
            assertEquals(expected.get(name).from(), range.from(), 1.0e-9, name);
            assertEquals(expected.get(name).to(), range.to(), 1.0e-9, name);
            settings.nextVariable(design, NOTHING);
        }
        assertEquals("V1", settings.variable(design).orElseThrow().name()); // la liste a fait le tour
    }

    @Test
    @DisplayName("Source réglée à 0 : une plage non vide quand même")
    void zeroSourceStillSweeps() {
        SchematicDesign design = new Bench("RELAY").volts("V1", 0.0, "A", "0").resistor("R1", 1.0e3, "A", "0").design();
        assertEquals(new Range(0.0, 12.0), new SweepSettings().range(design).orElseThrow());
    }

    @Test
    @DisplayName("Un clic prend le composant sélectionné, sinon le suivant")
    void selectionWins() {
        SchematicDesign design = stage().design();
        SweepSettings settings = new SweepSettings();
        settings.nextVariable(design, Bench.part(design, "R2"));
        assertEquals("R2", settings.variable(design).orElseThrow().name());
        settings.nextVariable(design, Bench.part(design, "R2")); // déjà choisi : le suivant
        assertEquals("RV1", settings.variable(design).orElseThrow().name());
        settings.nextVariable(design, Bench.part(design, "A1")); // un ampèremètre ne varie pas : le suivant
        assertEquals("V1", settings.variable(design).orElseThrow().name());
        settings.nextY(design, Bench.part(design, "R1"));
        assertEquals(Optional.of(new Reading.Through("R1")), settings.y(design));

        BodeSettings bode = new BodeSettings();
        bode.nextInput(design, design.parts().stream().filter(part -> part.kind().equals("supply")).findFirst());
        assertEquals("VCC", bode.input(design).orElseThrow().name());
    }

    @Test
    @DisplayName("Sonde proposée : pas celle posée sur la source")
    void probeAwayFromTheSource() {
        Bench bench = new Bench("CMOS").volts("V1", 5.0, "IN", "0").resistor("R1", 1.0e3, "IN", "OUT")
                .resistor("R2", 1.0e3, "OUT", "0").probe("IN", "OUT");
        SchematicDesign design = bench.design();
        BodeSettings bode = new BodeSettings();
        assertEquals(Optional.of(bench.at("OUT")), bode.probe(design));
        assertEquals(Optional.of(new Reading.AtProbe(bench.at("OUT"))), new SweepSettings().y(design));
        bode.nextProbe(design);
        assertEquals(Optional.of(bench.at("IN")), bode.probe(design));
        // Sans autre sonde que celle de la source, Bode s'en contente ; un balayage montre plutôt le courant.
        SchematicDesign alone = design.withProbes(List.of(bench.at("IN")));
        assertEquals(Optional.of(bench.at("IN")), new BodeSettings().probe(alone));
        assertEquals(Optional.of(new Reading.Through("V1")), new SweepSettings().y(alone));
    }

    @Test
    @DisplayName("Ce qui manque est nommé")
    void missingPieces() {
        SchematicDesign passive = new Bench("CMOS").add("capacitor", "C1", Map.of(), "A", "0").design();
        assertEquals(Optional.of(Missing.INPUT), new BodeSettings().missing(passive));
        assertEquals(Optional.of(Missing.VARIABLE), new SweepSettings().missing(passive));
        Bench bench = new Bench("CMOS").add("current_source", "I1", Map.of(), "A", "0").add("diode", "D1", Map.of(), "A", "0");
        assertEquals(Optional.of(Missing.PROBE), new BodeSettings().missing(bench.design()));
        assertEquals(Optional.of(Missing.PROBE), new SweepSettings().missing(bench.design()));
        assertEquals(Optional.empty(), new BodeSettings().missing(bench.probe("A").design()));
        // Une boucle se mesure des deux côtés de l'ampèremètre : pas besoin de sonde.
        SchematicDesign loop = new Bench("CMOS").add("ammeter", "A1", Map.of(), "A", "B").resistor("R1", 1.0, "A", "B")
                .design();
        assertEquals(Optional.empty(), new BodeSettings().missing(loop));
    }

    @Test
    @DisplayName("Un choix disparu revient quand le composant revient")
    void choiceSurvivesUndo() {
        SchematicDesign design = stage().design();
        SweepSettings settings = new SweepSettings();
        settings.nextVariable(design, Bench.part(design, "R2"));
        assertTrue(settings.setRange(design, new Range(1.0, 10.0)));
        SchematicDesign erased = design.withParts(design.parts().stream().filter(part -> !part.ref().equals("R2"))
                .toList());
        assertEquals("V1", settings.variable(erased).orElseThrow().name());
        assertEquals("R2", settings.variable(design).orElseThrow().name());
        assertEquals(new Range(1.0, 10.0), settings.range(design).orElseThrow());
    }

    @Test
    @DisplayName("Plages refusées : résistance nulle, position hors de 0 à 1, plage vide, NaN")
    void badRanges() {
        SchematicDesign design = stage().design();
        SweepSettings settings = new SweepSettings();
        assertFalse(settings.setRange(design, new Range(3.0, 3.0)));
        assertFalse(settings.setRange(design, new Range(0.0, Double.NaN)));
        assertFalse(settings.setRange(design, new Range(0.0, 1.0e6)));
        assertTrue(settings.setRange(design, new Range(3.0, -3.0))); // en descendant : permis
        settings.nextVariable(design, Bench.part(design, "R1"));
        assertFalse(settings.setRange(design, new Range(0.0, 1.0e3)));
        settings.nextVariable(design, Bench.part(design, "RV1"));
        assertFalse(settings.setRange(design, new Range(0.0, 1.5)));

        BodeSettings bode = new BodeSettings();
        assertFalse(bode.setRange(1.0e3, 1.0e3));
        assertFalse(bode.setRange(0.0, 1.0e3));
        assertFalse(bode.setRange(1.0, Double.NaN));
        assertFalse(bode.setRange(1.0, 1.0e10));
        assertTrue(bode.setRange(1.0, 1.0e9));
        assertEquals(1.0, bode.startHz());
    }

    @Test
    @DisplayName("Famille : le courant de base d'abord, et jamais 0")
    void familyStartsWithTheCurrent() {
        SchematicDesign design = stage().design();
        SweepSettings settings = new SweepSettings();
        assertEquals(Optional.empty(), settings.family(design));
        settings.nextFamily(design, NOTHING);
        assertEquals("I1", settings.family(design).orElseThrow().name());
        assertEquals(new Range(4.0e-4, 2.0e-3), settings.familyRange(design).orElseThrow()); // cinq courbes
        settings.nextCount();
        assertEquals(8, settings.count());
        assertEquals(new Range(2.5e-4, 2.0e-3), settings.familyRange(design).orElseThrow());
        // La grandeur balayée ne peut pas être aussi celle de la famille.
        settings.nextVariable(design, Bench.part(design, "I1"));
        assertEquals(Optional.empty(), settings.family(design));
        // La liste finit par « aucune ».
        SweepSettings cycle = new SweepSettings();
        for (int i = 0; i < Stimulus.variables(design).size(); i++) {
            cycle.nextFamily(design, NOTHING);
        }
        assertEquals(Optional.empty(), cycle.family(design));
    }

    @Test
    @DisplayName("Limites des modèles : seulement celles du schéma")
    void modelLimits() {
        assertEquals(List.of(), ModelLimit.of(stage().design()));
        assertEquals(List.of(ModelLimit.TRANSISTOR),
                ModelLimit.of(stage().add("npn", "Q1", Map.of(), "A", "B", "0").design()));
        assertEquals(List.of(ModelLimit.OP_AMP), ModelLimit.of(stage()
                .add("op_amp", "U1", Map.of(), "A", "B", "O", "VCC", "0").design()));
    }
}
