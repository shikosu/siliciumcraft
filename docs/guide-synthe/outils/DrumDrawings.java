package eu.teovidal.siliciumcraft.sim.audio.example;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;

/**
 * Les deux percussions du guide, dessinées avec le crayon des montages d'exemple (d'où ce paquetage). Elles ne sont pas
 * dans le jeu : le joueur les dessine lui-même.
 */
public final class DrumDrawings {

    private DrumDrawings() {
    }

    /** Tambour à un seul AOP : le front de la porte frappe un résonateur en T ponté. */
    public static SchematicDesign tom() {
        return new SheetPen()
                .input("JG", JackSignal.GATE, 0, 0).wire(0, 0, 2, 0).capacitor("C3", 4.7e-8, 4, 0).wire(6, 0, 11, 0)
                .standingResistor("R3", 1.0e4, 8, 2).ground(8, 4).diode("D1", 13, 0).wire(15, 0, 21, 0)
                .standingResistor("R2", 220.0, 17, 2).ground(17, 4)
                // Le T : C1 vers l'entrée −, C2 et R1 vers la sortie.
                .capacitor("C1", 4.7e-8, 23, 0).wire(25, 0, 25, 7, 27, 7)
                .wire(19, 0, 19, -5, 27, -5).capacitor("C2", 4.7e-8, 29, -5).wire(31, -5, 35, -5, 35, 8)
                .wire(25, 0, 27, 0).resistor("R1", 2.2e6, 29, 0).wire(31, 0, 35, 0)
                .opAmp("U1", 29, 8).ground(27, 9).wire(31, 8, 39, 8)
                .output("JO", JackSignal.AUDIO, 39, 8).finish(39, 8);
    }

    /**
     * Grosse caisse à accent et chute de note : même circuit que {@code Drums.kick} dans les tests.
     *
     * @param tune  RV1, accord ; @param damp RV2, durée ; @param sweep RV5, effet de la hauteur ; @param drive RV7
     */
    public static SchematicDesign kick(double tune, double damp, double sweep, double drive) {
        SheetPen pen = new SheetPen();
        trigger(pen);
        noteFall(pen);
        resonator(pen);
        output(pen);
        SchematicDesign design = pen.finish(79, 29);
        List<Part> parts = new ArrayList<>(design.parts());
        parts.add(pot("RV1", 1.0e5, tune, 69, -22, Orientation.R90));
        parts.add(pot("RV2", 1.0e6, damp, 70, -43, Orientation.M0));
        parts.add(pot("RV5", 1.0e5, sweep, 28, -24, Orientation.M270));
        parts.add(pot("RV7", 1.0e5, drive, 65, 13, Orientation.R0));
        parts.add(new Part("diode", 65, 17, Orientation.M0, "D6", Map.of())); // tête-bêche avec D5
        parts.add(new Part("op_amp_audio", 70, -34, Orientation.M0, "U3", Map.of()));
        parts.add(new Part("jack", 39, -26, Orientation.R0, "J4", // entrée hauteur, tournée vers la gauche
                Map.of("jack_input", 1.0, "jack_signal", (double) JackSignal.PITCH.ordinal(), "amplitude", 0.0)));
        return design.withParts(parts);
    }

    private static Part pot(String ref, double ohms, double position, int x, int y, Orientation orientation) {
        return new Part("potentiometer", x, y, orientation, ref, Map.of("ohms", ohms, "position", position));
    }

    /** Porte → dérivateur → comparateur → ampli d'accent. Le coup sort en (47, 1). */
    private static void trigger(SheetPen pen) {
        pen.input("J2", JackSignal.GATE, 0, 0).wire(0, 0, 5, 0).standingResistor("R22", 1.0e5, 2, 2).ground(2, 4)
                .capacitor("C3", 1.0e-8, 7, 0).wire(9, 0, 18, 0)
                .standingResistor("R7", 3.9e4, 10, 2).ground(10, 4).clampDiode("D1", 15, 2)
                .resistor("R6", 3.3e4, 12, -7).ground(10, -7).wire(14, -7, 18, -7).resistor("R5", 1.0e5, 20, -7)
                .vcc(22, -7).wire(16, -7, 16, -2, 18, -2)
                .opAmp("U2", 20, -1).diode("D9", 25, -1).wire(22, -1, 23, -1)
                .resistor("R15", 1.0e5, 30, -1).wire(27, -1, 28, -1).wire(32, -1, 41, -1)
                .standingResistor("R17", 1.0e5, 33, 1).ground(33, 3).standingResistor("R18", 2.2e4, 38, 1)
                .input("J3", JackSignal.CONTROL, 23, 8).wire(23, 8, 25, 8).resistor("R12", 1.0e3, 27, 8)
                .wire(29, 8, 35, 8).clampDiode("D7", 32, 10).pnp("Q4", 37, 8).wire(38, 3, 38, 6).ground(38, 10)
                .npn("Q1", 43, -1).vcc(44, -3).wire(44, 1, 49, 1);
    }

    /** Le coup charge C4 ; Q2 et Q5 tiennent la note en haut tant qu'il est chargé. */
    private static void noteFall(SheetPen pen) {
        pen.wire(47, 1, 47, -12, 1, -12, 1, -34, 3, -34).diode("D2", 5, -34).wire(7, -34, 28, -34)
                .standingCapacitor("C4", 2.2e-7, 10, -32).ground(10, -30)
                .standingResistor("R13", 1.0e4, 17, -32).standingResistor("R25", 1.0e5, 17, -28)
                .mirroredPnp("Q3", 18, -24).ground(17, -22).wire(20, -24, 26, -24).clampDiode("D4", 23, -22)
                .ground(28, -22).wire(28, -26, 28, -27, 31, -27).resistor("R20", 1.0e3, 33, -27).wire(35, -27, 37, -27)
                .ground(37, -25)
                .npn("Q2", 30, -34).vcc(31, -36).wire(31, -32, 45, -32).wire(47, -34, 45, -34, 45, -21, 47, -21)
                .capacitor("C5", 5.6e-9, 49, -34).wire(51, -34, 56, -34).clampDiode("D3", 53, -32)
                .resistor("R14", 1.0e6, 58, -34).wire(60, -34, 62, -34, 62, -25)
                .resistor("R16", 1.0e5, 49, -21).wire(51, -21, 61, -21).clampDiode("D8", 53, -19)
                .npn("Q5", 63, -21).wire(64, -23, 64, -25)
                .standingResistor("R11", 1.0e3, 64, -17).standingResistor("R24", 1.0e4, 64, -13).ground(64, -11);
    }

    /** Le T ponté autour de U1, sa résistance d'accord, et U3 qui lui rend une part de ses pertes. */
    private static void resonator(SheetPen pen) {
        pen.resistor("R3", 1.0e5, 51, 1).wire(53, 1, 59, 1).standingResistor("R4", 1.4e4, 55, 3).ground(55, 5)
                .opAmp("U1", 61, 0).wire(59, -1, 57, -1, 57, -25, 58, -25).wire(63, 0, 81, 0)
                .resistor("R1", 1.0e6, 69, -7).wire(57, -7, 67, -7).wire(71, -7, 81, -7)
                .capacitor("C1", 1.5e-8, 60, -25).wire(62, -25, 73, -25).capacitor("C2", 1.5e-8, 75, -25)
                .wire(77, -25, 81, -25)
                .wire(69, -25, 69, -24).wire(71, -22, 71, -20, 69, -20, 69, -19)
                .standingResistor("R2", 1.0e4, 69, -17).ground(69, -15)
                .wire(81, 0, 81, -35, 79, -35).resistor("R8", 4.7e4, 77, -35).wire(75, -35, 72, -35);
        // U3, retourné : ses entrées sont à droite. Il est ajouté par kick().
        pen.wire(70, -36, 72, -36).vcc(72, -36).vee(70, -32).wire(72, -33, 74, -33).ground(74, -33)
                .wire(68, -34, 64, -34, 64, -32).standingResistor("R10", 4.7e5, 64, -30).wire(64, -28, 64, -25)
                .resistor("R9", 4.7e4, 70, -39).wire(74, -35, 74, -45, 70, -45).wire(74, -43, 72, -43).wire(74, -39, 72, -39)
                .wire(66, -34, 66, -43, 68, -43).wire(66, -39, 68, -39);
    }

    /** Passe-bas R23-C6, puis ampli dont les diodes arrondissent les crêtes. */
    private static void output(SheetPen pen) {
        pen.wire(81, 0, 81, 9, 48, 9, 48, 30, 50, 30).resistor("R23", 5.0e4, 52, 30).wire(54, 30, 63, 30)
                .standingCapacitor("C6", 1.5e-8, 57, 32).ground(57, 34)
                .opAmp("U4", 65, 29).wire(63, 28, 61, 28, 61, 13, 63, 13)
                .resistor("R21", 3.3e4, 57, 25).ground(55, 25).wire(59, 25, 61, 25)
                .capacitor("C7", 3.3e-9, 65, 23).wire(61, 23, 63, 23).wire(67, 23, 70, 23)
                .diode("D5", 65, 20).wire(61, 20, 63, 20).wire(67, 20, 70, 20).wire(61, 17, 63, 17).wire(67, 17, 70, 17)
                .wire(67, 13, 70, 13).wire(65, 11, 70, 11, 70, 29).wire(67, 29, 72, 29)
                .resistor("R19", 1.0e3, 74, 29).wire(76, 29, 79, 29).output("J1", JackSignal.AUDIO, 79, 29);
    }
}
