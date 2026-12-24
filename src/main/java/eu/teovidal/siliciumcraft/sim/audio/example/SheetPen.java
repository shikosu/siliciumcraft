package eu.teovidal.siliciumcraft.sim.audio.example;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/**
 * Crayon des plans d'exemple : pose des composants et des fils sur une feuille audio. Les coordonnées sont en pas de
 * grille, y vers le bas, à partir de l'origine choisie par {@link #from}.
 *
 * <pre>
 *   couché :  1 ──▭── 2        debout :  1 en haut, 2 en bas
 * </pre>
 */
final class SheetPen {

    private static final Orientation LYING = Orientation.R0;
    private static final Orientation STANDING = Orientation.R90;
    /** Diode debout, cathode en haut. */
    private static final Orientation CATHODE_UP = Orientation.R270;
    /** Symbole retourné de gauche à droite. */
    private static final Orientation MIRRORED = Orientation.M0;

    private final List<Part> parts = new ArrayList<>();
    private final List<WireSegment> wires = new ArrayList<>();
    private int originX;
    private int originY;

    /** Choisit l'origine de tout ce qui suit. */
    SheetPen from(int x, int y) {
        originX = x;
        originY = y;
        return this;
    }

    private SheetPen part(String kind, String ref, int x, int y, Orientation orientation, Map<String, Double> values) {
        parts.add(new Part(kind, originX + x, originY + y, orientation, ref, values));
        return this;
    }

    /** Fil passant par ces points : {@code x1, y1, x2, y2…}, chaque tronçon étant horizontal ou vertical. */
    SheetPen wire(int... path) {
        for (int i = 2; i < path.length; i += 2) {
            wires.add(new WireSegment(originX + path[i - 2], originY + path[i - 1],
                    originX + path[i], originY + path[i + 1]));
        }
        return this;
    }

    // ---- Masse et rails -----------------------------------------------------------------------------------

    SheetPen ground(int x, int y) {
        return part("ground", "GND", x, y, LYING, Map.of());
    }

    SheetPen vcc(int x, int y) {
        return part("supply", "VCC", x, y, LYING, Map.of());
    }

    SheetPen vee(int x, int y) {
        return part("supply_negative", "VEE", x, y, LYING, Map.of());
    }

    // ---- Résistances, condensateurs, diodes ---------------------------------------------------------------

    /** Résistance couchée : broches en (x − 2, y) et (x + 2, y). */
    SheetPen resistor(String ref, double ohms, int x, int y) {
        return part("resistor", ref, x, y, LYING, Map.of("ohms", ohms));
    }

    /** Résistance debout : broches en (x, y − 2) et (x, y + 2). */
    SheetPen standingResistor(String ref, double ohms, int x, int y) {
        return part("resistor", ref, x, y, STANDING, Map.of("ohms", ohms));
    }

    /** Condensateur polarisé couché, + à gauche. */
    SheetPen polarizedCapacitor(String ref, double farads, int x, int y) {
        return part("capacitor_polarized", ref, x, y, LYING, Map.of("farads", farads));
    }

    SheetPen capacitor(String ref, double farads, int x, int y) {
        return part("capacitor", ref, x, y, LYING, Map.of("farads", farads));
    }

    SheetPen standingCapacitor(String ref, double farads, int x, int y) {
        return part("capacitor", ref, x, y, STANDING, Map.of("farads", farads));
    }

    /** Diode couchée, anode à gauche. */
    SheetPen diode(String ref, int x, int y) {
        return part("diode", ref, x, y, LYING, Map.of());
    }

    /** Diode debout de protection : cathode en (x, y − 2), anode à la masse en (x, y + 2). */
    SheetPen clampDiode(String ref, int x, int y) {
        return part("diode", ref, x, y, CATHODE_UP, Map.of()).ground(x, y + 2);
    }

    // ---- Transistors --------------------------------------------------------------------------------------

    /** NPN : base en (x − 2, y), collecteur en (x + 1, y − 2), émetteur en (x + 1, y + 2). */
    SheetPen npn(String ref, int x, int y) {
        return part("npn", ref, x, y, LYING, Map.of());
    }

    /** PNP : base en (x − 2, y), émetteur en (x + 1, y − 2), collecteur en (x + 1, y + 2). */
    SheetPen pnp(String ref, int x, int y) {
        return part("pnp", ref, x, y, LYING, Map.of());
    }

    /** PNP retourné : base en (x + 2, y), émetteur en (x − 1, y − 2), collecteur en (x − 1, y + 2). */
    SheetPen mirroredPnp(String ref, int x, int y) {
        return part("pnp", ref, x, y, MIRRORED, Map.of());
    }

    /** JFET canal N : grille en (x − 2, y), drain en (x + 1, y − 2), source en (x + 1, y + 2). */
    SheetPen jfet(String ref, int x, int y) {
        return part("jfet_n", ref, x, y, LYING, Map.of());
    }

    // ---- Puces --------------------------------------------------------------------------------------------

    /** AOP audio avec ses rails : « − » en (x − 2, y − 1), « + » en (x − 2, y + 1), sortie en (x + 2, y). */
    SheetPen opAmp(String ref, int x, int y) {
        // VCC est écarté à droite : le repère de l'AOP s'écrit juste au-dessus de lui.
        return part("op_amp_audio", ref, x, y, LYING, Map.of()).wire(x, y - 2, x + 2, y - 2).vcc(x + 2, y - 2)
                .vee(x, y + 2);
    }

    /** AOP monté en suiveur : entrée en (x − 2, y + 1), sortie en (x + 4, y), retour par-dessus en y − 4. */
    SheetPen follower(String ref, int x, int y) {
        return opAmp(ref, x, y).wire(x + 2, y, x + 4, y, x + 4, y - 4, x - 3, y - 4, x - 3, y - 1, x - 2, y - 1);
    }

    /** OTA avec ses rails : comme un AOP, plus la commande I_ABC en (x + 1, y + 2). */
    SheetPen ota(String ref, int x, int y) {
        return part("ota", ref, x, y, LYING, Map.of()).wire(x, y - 2, x + 2, y - 2).vcc(x + 2, y - 2)
                .wire(x, y + 2, x, y + 3, x - 1, y + 3).vee(x - 1, y + 3);
    }

    // ---- Prises -------------------------------------------------------------------------------------------

    /**
     * Jack d'entrée, corps à la masse ; sa pointe est en (x, y). Son signal d'essai, qui ne sert qu'à l'aperçu, convient
     * à ce qu'il transporte : le do du milieu, une commande à fond, ou une porte qui bat chaque seconde.
     */
    SheetPen input(String ref, JackSignal signal, int x, int y) {
        Map<String, Double> values = new HashMap<>(Map.of("jack_input", 1.0, "jack_signal", (double) signal.ordinal()));
        switch (signal) {
            case AUDIO -> { } // par défaut : un la de ±5 V
            case PITCH -> values.put("amplitude", 0.0);
            case CONTROL -> values.putAll(Map.of("offset", 5.0, "amplitude", 0.0));
            case GATE -> values.putAll(Map.of("offset", 2.5, "amplitude", 2.5, "frequency", 1.0));
        }
        return part("jack", ref, x - 2, y + 1, MIRRORED, values).ground(x, y + 2);
    }

    /** Jack de sortie, corps à la masse ; sa pointe est en (x, y). */
    SheetPen output(String ref, JackSignal signal, int x, int y) {
        return part("jack", ref, x + 2, y + 1, LYING, Map.of("jack_signal", (double) signal.ordinal()))
                .ground(x, y + 2);
    }

    /** Broche d'entrée de la carte, sous le point (x, y). */
    SheetPen boardInput(String name, int x, int y) {
        return part("input", name, x, y, CATHODE_UP, Map.of());
    }

    /**
     * @param probeX abscisse du point à montrer à l'oscilloscope
     * @param probeY son ordonnée
     */
    SchematicDesign finish(int probeX, int probeY) {
        return new SchematicDesign("", Technology.AUDIO.name(), parts, wires,
                List.of(new GridPoint(originX + probeX, originY + probeY)));
    }
}
