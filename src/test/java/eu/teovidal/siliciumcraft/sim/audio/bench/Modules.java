package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Map;

import eu.teovidal.siliciumcraft.sim.audio.AudioSheet;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/** Modules de synthé dessinés avec les composants du catalogue, et les formules de leurs grandeurs. */
final class Modules {

    /** V_T du mod, en volts (300 K). */
    static final double THERMAL_V = 25.85e-3;
    /** Résistance de la source voisine, dans chaque jack d'entrée, en ohms. */
    static final double JACK_OHM = 1.0e3;

    private Modules() {
    }

    static AudioSheet in(AudioSheet sheet, String ref, JackSignal signal, String net) {
        return sheet.add("jack", ref, Map.of("jack_input", 1.0, "jack_signal", (double) signal.ordinal()), net, "0");
    }

    static AudioSheet out(AudioSheet sheet, String ref, JackSignal signal, String net) {
        return sheet.add("jack", ref, Map.of("jack_signal", (double) signal.ordinal()), net, "0");
    }

    static AudioSheet opAmp(AudioSheet sheet, String ref, String plus, String minus, String output) {
        return sheet.add("op_amp_audio", ref, Map.of(), plus, minus, output, "VCC", "VEE");
    }

    // ---- Oscillateurs ----------------------------------------------------------------------------------

    /** Oscillateur à relaxation à un AOP : f = 1 / (2·R·C·ln 3) = 455,1 Hz pour un AOP parfait. */
    static AudioSheet relaxation() {
        return out(new AudioSheet().oscillator(), "JO", JackSignal.AUDIO, "OSC");
    }

    /** Courant de référence et condensateur du {@link #vco}. */
    static final double VCO_REFERENCE_A = 2.0e-6;
    static final double VCO_FARADS = 1.5e-9;
    /** Bas du diviseur de hauteur, en ohms. Avec le 1 kΩ du jack, 1 V y donne V_T·ln 2 : le double de courant. */
    static final double VCO_BASE_OHM = 100.0;
    static final double VCO_DIVIDER_OHM = VCO_BASE_OHM * (1.0 / (Math.log(2.0) * THERMAL_V) - 1.0) - JACK_OHM;

    /**
     * Dent de scie commandée en 1 V/octave.
     *
     * <pre>
     *   convertisseur exponentiel : U1 force 2 µA dans Q1 ; Q2 en tire 2 µA · exp(V_b / V_T)
     *   intégrateur : U2 et C1 ; la sortie SAW monte de I/C1
     *   remise à zéro : le comparateur U3 ferme M1 quand SAW atteint environ 5 V
     * </pre>
     *
     * @param dividerOhm haut du diviseur de hauteur
     * @return le circuit sans son jack de sortie ; le signal est sur « SAW »
     */
    private static AudioSheet vcoCircuit(double dividerOhm) {
        AudioSheet sheet = in(new AudioSheet(), "JP", JackSignal.PITCH, "CV")
                .resistor("R1", dividerOhm, "CV", "B").resistor("R2", VCO_BASE_OHM, "B", "0")
                .resistor("R3", 12.0 / VCO_REFERENCE_A, "VCC", "K1").capacitor("C2", 1.0e-10, "K1", "D1")
                .resistor("R4", 1.0e4, "D1", "E")
                .add("npn", "Q1", Map.of(), "0", "K1", "E").add("npn", "Q2", Map.of(), "B", "SUM", "E")
                .capacitor("C1", VCO_FARADS, "SUM", "SAW").add("nmos", "M1", Map.of(), "G", "SAW", "SUM")
                .resistor("R5", 1.0e4, "SAW", "X").resistor("R6", 4.4e4, "CMP", "X")
                .resistor("R7", 1.0e5, "VCC", "REF").resistor("R8", 2.5e4, "REF", "0")
                .resistor("R9", 1.0e3, "CMP", "G");
        opAmp(sheet, "U1", "0", "K1", "D1");
        opAmp(sheet, "U2", "0", "SUM", "SAW");
        return opAmp(sheet, "U3", "X", "REF", "CMP");
    }

    static AudioSheet vco(double dividerOhm) {
        return out(vcoCircuit(dividerOhm), "JO", JackSignal.AUDIO, "SAW");
    }

    static AudioSheet vcoCore() {
        return vcoCircuit(VCO_DIVIDER_OHM);
    }

    static AudioSheet vco() {
        return vco(VCO_DIVIDER_OHM);
    }

    /** Résistances du pont de Wien, en ohms. */
    static final double WIEN_OHM = 1.0e4;

    /**
     * Oscillateur à pont de Wien : f = 1 / (2π·R·C). Il démarre si le gain de l'AOP dépasse 3, d'autant plus lentement
     * que le gain en est proche.
     */
    static AudioSheet wien(double gain, double farads) {
        AudioSheet sheet = new AudioSheet().resistor("R1", WIEN_OHM, "W", "OUT").capacitor("C1", farads, "P", "W")
                .resistor("R2", WIEN_OHM, "P", "0").capacitor("C2", farads, "P", "0")
                .resistor("R3", 1.0e4 * (gain - 1.0), "OUT", "N").resistor("R4", 1.0e4, "N", "0");
        return out(opAmp(sheet, "U1", "P", "N", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    static AudioSheet wien(double gain) {
        return wien(gain, 1.0e-8);
    }

    // ---- Filtres ------------------------------------------------------------------------------------------

    /** Résistances et condensateurs du {@link #sallenKey}. */
    static final double SK_OHM = 1.0e4;
    static final double SK_FEEDBACK_F = 2.0e-8;
    static final double SK_GROUND_F = 5.0e-9;

    /** Passe-bas du deuxième ordre, après un suiveur qui isole le 1 kΩ du jack. */
    static AudioSheet sallenKey() {
        AudioSheet sheet = in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN").resistor("R1", SK_OHM, "BUF", "A")
                .resistor("R2", SK_OHM, "A", "B").capacitor("C1", SK_FEEDBACK_F, "A", "OUT")
                .capacitor("C2", SK_GROUND_F, "B", "0");
        opAmp(sheet, "U1", "IN", "BUF", "BUF");
        return out(opAmp(sheet, "U2", "B", "OUT", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    static final double MOS_FILTER_F = 1.0e-7;

    /** Passe-bas dont la résistance est un NMOS à la conductance K·(V_G − V_th), commandé par sa grille. */
    static AudioSheet mosfetFilter() {
        AudioSheet sheet = in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN");
        in(sheet, "JC", JackSignal.CONTROL, "G").add("nmos", "M1", Map.of(), "G", "BUF", "C")
                .capacitor("C1", MOS_FILTER_F, "C", "0");
        opAmp(sheet, "U1", "IN", "BUF", "BUF");
        return out(opAmp(sheet, "U2", "C", "OUT", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    // ---- Ampli commandé -------------------------------------------------------------------------------------

    static final double VCA_CONTROL_OHM = 4.9e4;
    static final double VCA_TOP_OHM = 4.6e4;
    static final double VCA_BASE_OHM = 220.0;
    static final double VCA_LOAD_OHM = 4.7e4;
    static final double VCA_RA_OHM = 1.0e5;
    static final double VCA_RF_OHM = 3.3e5;

    /**
     * Paire différentielle Q1-Q2, dont le courant vient d'un miroir Q3-Q4 : I = V_C / 50 kΩ. U2 soustrait les deux
     * collecteurs. À commande nulle, U1 part en butée haute : D1 protège les jonctions base-émetteur du miroir, qui
     * claquent à 6 V.
     *
     * @param protectedMirror faux pour oublier D1
     */
    static AudioSheet differentialVca(boolean protectedMirror) {
        AudioSheet sheet = in(new AudioSheet(), "JA", JackSignal.AUDIO, "IN");
        in(sheet, "JC", JackSignal.CONTROL, "CV").resistor("R1", VCA_TOP_OHM, "IN", "B1")
                .resistor("R2", VCA_BASE_OHM, "B1", "0").resistor("R3", VCA_BASE_OHM, "B2", "0")
                .add("npn", "Q1", Map.of(), "B1", "K1", "T").add("npn", "Q2", Map.of(), "B2", "K2", "T")
                .resistor("R4", VCA_LOAD_OHM, "VCC", "K1").resistor("R5", VCA_LOAD_OHM, "VCC", "K2")
                .resistor("R6", VCA_CONTROL_OHM, "CV", "X").capacitor("C1", 1.0e-10, "X", "D")
                .resistor("R7", 1.0e4, "D", "E").resistor("R8", 1.0e3, "BB", "0").resistor("R9", 1.4e3, "BB", "VEE")
                .add("npn", "Q3", Map.of(), "BB", "X", "E").add("npn", "Q4", Map.of(), "BB", "T", "E")
                .resistor("R10", VCA_RA_OHM, "K1", "M").resistor("R11", VCA_RF_OHM, "OUT", "M")
                .resistor("R12", VCA_RA_OHM, "K2", "P").resistor("R13", VCA_RF_OHM, "P", "0");
        if (protectedMirror) {
            sheet.add("diode", "D1", Map.of(), "E", "BB");
        }
        opAmp(sheet, "U1", "0", "X", "D");
        return out(opAmp(sheet, "U2", "P", "M", "OUT"), "JO", JackSignal.AUDIO, "OUT");
    }

    // ---- Enveloppe ----------------------------------------------------------------------------------------------

    static final double ENVELOPE_F = 1.0e-6;
    static final double ATTACK_OHM = 1.0e5;
    static final double RELEASE_OHM = 4.7e5;

    /** Attaque par une diode et 100 kΩ, relâchement par 470 kΩ, vers la porte. */
    static AudioSheet attackRelease() {
        AudioSheet sheet = in(new AudioSheet(), "JG", JackSignal.GATE, "GATE").add("diode", "D1", Map.of(), "GATE", "A")
                .resistor("R1", ATTACK_OHM, "A", "C").resistor("R2", RELEASE_OHM, "C", "GATE")
                .capacitor("C1", ENVELOPE_F, "C", "0");
        return out(opAmp(sheet, "U1", "C", "OUT", "OUT"), "JO", JackSignal.CONTROL, "OUT");
    }

    // ---- Convertisseur ------------------------------------------------------------------------------------------

    /**
     * Réseau R-2R suivi d'un suiveur.
     *
     * @param ohms    R, en ohms
     * @param crossed vrai pour croiser les bits 3 et 4
     */
    static AudioSheet ladder(int bits, double ohms, boolean crossed) {
        AudioSheet sheet = rungs(bits, ohms, crossed);
        return out(opAmp(sheet, "U1", "L" + (bits - 1), "OUT", "OUT"), "JO", JackSignal.PITCH, "OUT");
    }

    /** Le même, dont l'AOP multiplie la sortie par 1 + feedbackOhm / groundOhm. */
    static AudioSheet ladder(int bits, double ohms, boolean crossed, double feedbackOhm, double groundOhm) {
        AudioSheet sheet = rungs(bits, ohms, crossed).resistor("RF", feedbackOhm, "OUT", "N")
                .resistor("RG", groundOhm, "N", "0");
        return out(opAmp(sheet, "U1", "L" + (bits - 1), "N", "OUT"), "JO", JackSignal.PITCH, "OUT");
    }

    private static AudioSheet rungs(int bits, double ohms, boolean crossed) {
        AudioSheet sheet = new AudioSheet().resistor("RT", 2.0 * ohms, "L0", "0");
        for (int bit = 0; bit < bits; bit++) {
            int rung = crossed && (bit == 3 || bit == 4) ? 7 - bit : bit;
            sheet.add("input", "D" + bit, Map.of(), "B" + bit).resistor("RA" + bit, 2.0 * ohms, "B" + bit, "L" + rung);
            if (bit > 0) {
                sheet.resistor("RB" + bit, ohms, "L" + (bit - 1), "L" + bit);
            }
        }
        return sheet;
    }
}
