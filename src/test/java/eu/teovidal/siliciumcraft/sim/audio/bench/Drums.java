package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Map;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Percussions de référence des tests. */
public final class Drums {

    /** Porte ouverte, en volts. */
    static final double GATE_V = 5.0;

    static final double TANK_FARADS = 1.0e-6;
    static final double TANK_HENRYS = 1.0;

    private Drums() {
    }

    /**
     * Circuit bouchon frappé par la porte : la réponse exacte à l'échelon est un sinus amorti.
     *
     * <pre>
     *   porte ──[ R ]──┬──► suiveur ──► sortie      v(t) = V/(R·C·ω) · e^(−αt) · sin(ωt)
     *                  L ∥ C                        α = 1/(2·R·C)        ω² = 1/(L·C) − α²
     * </pre>
     *
     * @param ohms résistance totale, 1 kΩ du jack compris
     */
    public static AudioSheet tank(double ohms) {
        return Modules.out(Modules.opAmp(Modules.in(new AudioSheet(), "JG", JackSignal.GATE, "G")
                .resistor("R1", ohms - Modules.JACK_OHM, "G", "X").capacitor("C1", TANK_FARADS, "X", "0")
                .add("inductor", "L1", Map.of("henrys", TANK_HENRYS), "X", "0"), "U1", "X", "OUT", "OUT"),
                "JO", JackSignal.AUDIO, "OUT");
    }

    public static double tankDampingPerS(double ohms) {
        return 1.0 / (2.0 * ohms * TANK_FARADS);
    }

    public static double tankPulsation(double ohms) {
        double damping = tankDampingPerS(ohms);
        return Math.sqrt(1.0 / (TANK_HENRYS * TANK_FARADS) - damping * damping);
    }

    /** @return la réponse exacte du {@link #tank}, en volts */
    public static double tankV(double ohms, double timeS) {
        double pulsation = tankPulsation(ohms);
        return GATE_V / (ohms * TANK_FARADS * pulsation) * Math.exp(-tankDampingPerS(ohms) * timeS)
                * Math.sin(pulsation * timeS);
    }

    /**
     * Grosse caisse analogique, avec accent et chute de la note réglable (voir {@code docs/16-MODULES-AUDIO.md} §9).
     *
     * <pre>
     *   porte ─► dérivateur ─► comparateur U2 ─► ampli d'accent Q4, Q1 ─┬─► résonateur en T ponté U1 ─► U4 ─► sortie
     *                                                                   └─► C4 : chute de la note (Q3, Q2, Q5)
     * </pre>
     *
     * @param tune  RV1, de 0 (aigu) à 1 (grave)
     * @param damp  RV2, de 0 (le résonateur oscille seul) à 1 (coup très bref)
     * @param sweep RV5, de 0 (l'entrée de hauteur agit en entier) à 1 (elle n'agit pas)
     * @param drive RV7, de 0 (faible) à 1 (écrêté)
     */
    public static AudioSheet kick(double tune, double damp, double sweep, double drive) {
        AudioSheet sheet = Modules.in(new AudioSheet(), "J2", JackSignal.GATE, "TRIG");
        Modules.in(Modules.in(sheet, "J3", JackSignal.CONTROL, "ACC"), "J4", JackSignal.PITCH, "CV");
        // Un front montant de la porte devient une impulsion d'environ 0,2 ms.
        sheet.resistor("R22", 1.0e5, "TRIG", "0").capacitor("C3", 1.0e-8, "TRIG", "P2")
                .resistor("R7", 3.9e4, "P2", "0").add("diode", "D1", Map.of(), "0", "P2")
                .resistor("R5", 1.0e5, "VCC", "REF").resistor("R6", 3.3e4, "REF", "0");
        Modules.opAmp(sheet, "U2", "P2", "REF", "CMP");
        // Accent : Q4 limite la hauteur de l'impulsion, Q1 la donne avec du courant.
        sheet.add("diode", "D9", Map.of(), "CMP", "CMPD").resistor("R15", 1.0e5, "CMPD", "B1")
                .resistor("R18", 2.2e4, "B1", "E2").resistor("R17", 1.0e5, "B1", "0")
                .add("pnp", "Q4", Map.of(), "B2", "0", "E2").add("diode", "D7", Map.of(), "0", "B2")
                .resistor("R12", 1.0e3, "ACC", "B2").add("npn", "Q1", Map.of(), "B1", "VCC", "ENV")
                .resistor("R3", 1.0e5, "ENV", "P1").resistor("R4", 1.4e4, "P1", "0");
        // C4 se charge avec l'impulsion, puis se vide à travers Q3 : la note descend avec sa tension.
        sheet.add("diode", "D2", Map.of(), "ENV", "C4N").capacitor("C4", 2.2e-7, "C4N", "0")
                .resistor("R13", 1.0e4, "C4N", "RVA").resistor("R25", 1.0e5, "RVA", "E3")
                .add("pnp", "Q3", Map.of(), "B3", "0", "E3").add("diode", "D4", Map.of(), "0", "B3")
                .resistor("R20", 1.0e3, "CV", "CV2")
                .add("potentiometer", "RV5", Map.of("ohms", 1.0e5, "position", sweep), "CV2", "0", "B3")
                .add("npn", "Q2", Map.of(), "C4N", "VCC", "S4").resistor("R16", 1.0e5, "S4", "B5")
                .add("diode", "D8", Map.of(), "0", "B5").capacitor("C5", 5.6e-9, "S4", "D3N")
                .add("diode", "D3", Map.of(), "0", "D3N").resistor("R14", 1.0e6, "D3N", "MID")
                .add("npn", "Q5", Map.of(), "B5", "MID", "E5").resistor("R11", 1.0e3, "E5", "E5B")
                .resistor("R24", 1.0e4, "E5B", "0");
        // Résonateur : f = 1 / (2π·C·√(R_bas·R1)), R_bas de MID à la masse. U3 lui rend une part de ses pertes.
        sheet.add("potentiometer", "RV1", Map.of("ohms", 1.0e5, "position", tune), "MID", "RG", "RG")
                .resistor("R2", 1.0e4, "RG", "0").capacitor("C1", 1.5e-8, "M1", "MID")
                .capacitor("C2", 1.5e-8, "MID", "O1").resistor("R1", 1.0e6, "M1", "O1");
        Modules.opAmp(sheet, "U1", "P1", "M1", "O1");
        sheet.resistor("R8", 4.7e4, "O1", "M3").resistor("R9", 4.7e4, "M3", "O3")
                .add("potentiometer", "RV2", Map.of("ohms", 1.0e6, "position", damp), "M3", "O3", "M3")
                .resistor("R10", 4.7e5, "O3", "MID");
        Modules.opAmp(sheet, "U3", "0", "M3", "O3");
        // Filtre, puis ampli à diodes : il arrondit les crêtes.
        sheet.resistor("R23", 5.0e4, "O1", "P4").capacitor("C6", 1.5e-8, "P4", "0").resistor("R21", 3.3e4, "M4", "0")
                .add("potentiometer", "RV7", Map.of("ohms", 1.0e5, "position", drive), "M4", "O4", "O4")
                .capacitor("C7", 3.3e-9, "M4", "O4").add("diode", "D5", Map.of(), "M4", "O4")
                .add("diode", "D6", Map.of(), "O4", "M4");
        Modules.opAmp(sheet, "U4", "P4", "M4", "O4");
        return Modules.out(sheet.resistor("R19", 1.0e3, "O4", "OUT"), "J1", JackSignal.AUDIO, "OUT");
    }

    /** @return ce que le banc mesure sur ce schéma */
    public static AudioModule.Percussion measured(AudioSheet sheet) {
        return Reports.accepted(AudioModule.Percussion.class, sheet);
    }
}
