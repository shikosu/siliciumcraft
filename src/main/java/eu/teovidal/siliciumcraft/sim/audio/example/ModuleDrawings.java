package eu.teovidal.siliciumcraft.sim.audio.example;

import static eu.teovidal.siliciumcraft.sim.schematic.JackSignal.AUDIO;
import static eu.teovidal.siliciumcraft.sim.schematic.JackSignal.CONTROL;
import static eu.teovidal.siliciumcraft.sim.schematic.JackSignal.GATE;
import static eu.teovidal.siliciumcraft.sim.schematic.JackSignal.PITCH;

import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;

/**
 * Dessins des {@link ModuleExample}. Les repères, les valeurs et leurs équations sont ceux de
 * {@code docs/16-MODULES-AUDIO.md}. On lit de gauche à droite : l'entrée, le traitement, la sortie. Dans les modules à
 * OTA, le son passe en haut et la commande vient d'en bas.
 */
final class ModuleDrawings {

    /** Abscisse de la commande d'un OTA posé par {@link #amplifierInput}. */
    private static final int CELL_BIAS_X = 13;
    /** Largeur d'une cellule : la suivante commence là où celle-ci sort. */
    private static final int CELL_WIDTH = 27;
    /** Colonne par où sort le premier courant de {@link #exponential}, et l'écart jusqu'au second. */
    private static final int BIAS_X = 40;
    private static final int BIAS_SPACING = 7;

    /** Haut des ponts d'une cellule de filtre, en ohms ; dans la version résonante, l'entrée et l'amortissement. */
    private static final double CELL_OHM = 5.6e4;
    private static final double RESONANT_OHM = 2.7e5;

    private ModuleDrawings() {
        // Classe utilitaire : pas d'instance.
    }

    // ---- Oscillateurs ---------------------------------------------------------------------------------------

    /** R1-R2 fixent les seuils, R3-C1 la durée ; R4-R5 ramènent ±10,6 V aux ±5 V d'un signal audio. */
    static SchematicDesign relaxationOscillator() {
        return new SheetPen()
                .standingCapacitor("C1", 1.0e-7, 2, 1).ground(2, 3).wire(2, -1, 8, -1)
                .opAmp("U1", 10, 0).wire(12, 0, 16, 0)
                .resistor("R3", 1.0e4, 10, -5).wire(6, -1, 6, -5, 8, -5).wire(12, -5, 14, -5, 14, 0)
                .resistor("R1", 1.0e5, 10, 6).wire(14, 0, 14, 6, 12, 6).wire(8, 6, 6, 6, 6, 1, 8, 1)
                .standingResistor("R2", 1.0e5, 6, 9).wire(6, 6, 6, 7).ground(6, 11)
                .resistor("R4", 1.0e4, 18, 0).wire(20, 0, 26, 0)
                .standingResistor("R5", 1.0e4, 21, 3).wire(21, 0, 21, 1).ground(21, 5)
                .output("JO", AUDIO, 26, 0)
                .finish(26, 0);
    }

    static SchematicDesign vco() {
        return exponential(0, 1).from(0, 0)
                // L'OTA sert d'inverseur de courant : + ou − I_ABC dans C1.
                .ota("U1", 39, -9).wire(BIAS_X, -1, BIAS_X, -7)
                .resistor("R8", 470.0, 34, -10).wire(36, -10, 37, -10).wire(32, -10, 31, -10).ground(31, -10)
                .standingResistor("R7", 470.0, 28, -5).wire(28, -7, 28, -8).ground(28, -3)
                .resistor("R6", 2.2e4, 25, -8).wire(27, -8, 37, -8)
                .standingCapacitor("C1", 3.9e-9, 44, -6).wire(44, -8, 44, -9).ground(44, -4)
                .wire(41, -9, 48, -9).follower("U2", 50, -10)
                // La bascule : ses seuils sont ±10/21 de sa propre sortie.
                .opAmp("U3", 61, -5).wire(56, -10, 56, -6, 59, -6)
                .resistor("R9", 1.1e4, 62, 1).wire(63, -5, 66, -5, 66, 1, 64, 1).wire(60, 1, 58, 1, 58, -4, 59, -4)
                .standingResistor("R10", 1.0e4, 58, 4).wire(58, 1, 58, 2).ground(58, 6)
                .wire(66, -5, 66, -16, 21, -16, 21, -8, 23, -8)
                .wire(54, -10, 69, -10).output("JO", AUDIO, 69, -10)
                .finish(69, -10);
    }

    // ---- Convertisseur exponentiel ----------------------------------------------------------------------------

    /**
     * Une tension de hauteur, un ou deux courants qui doublent à chaque volt. Ligne des émetteurs en y = 1. Chaque
     * courant sort par le haut, en y = −1, à {@link #BIAS_X} du bord gauche, plus {@link #BIAS_SPACING} pour le second.
     */
    private static SheetPen exponential(int left, int biases) {
        SheetPen pen = new SheetPen().from(left, 1)
                .input("JP", PITCH, 4, 4).wire(4, 4, 5, 4).resistor("R1", 1.1e4, 7, 4).wire(9, 4, 13, 4)
                .standingResistor("R2", 220.0, 10, 7).wire(10, 4, 10, 5).ground(10, 9)
                .pnp("Q1", 15, 4).wire(16, 2, 16, 0).wire(16, 6, 16, 9).wire(16, 8, 21, 8)
                .standingResistor("R3", 5.6e5, 16, 11).wire(16, 13, 16, 14, 17, 14).resistor("R4", 2.4e4, 19, 14).vee(21, 14)
                // U9 règle les émetteurs pour que Q1 prenne exactement le courant de R3-R4.
                .opAmp("U9", 23, 9).ground(21, 10).wire(25, 9, 27, 9, 27, 4, 25, 4)
                .capacitor("C9", 1.0e-9, 23, 4).wire(21, 4, 19, 4, 19, 8)
                .standingResistor("R5", 4.7e3, 27, 2)
                .clampDiode("D9", 32, 2)
                .wire(16, 0, 35 + (biases - 1) * BIAS_SPACING, 0);
        for (int i = 0; i < biases; i++) {
            pen.from(left + i * BIAS_SPACING, 1)
                    .mirroredPnp("Q" + (2 + i), 36, 4).wire(35, 0, 35, 2).wire(38, 4, 38, 6).ground(38, 6)
                    .wire(35, 6, 35, 7).standingResistor("RL" + i, 1.0e4, 35, 9)
                    .wire(35, 11, 35, 12, BIAS_X, 12, BIAS_X, -2);
        }
        return pen;
    }

    // ---- Filtres ----------------------------------------------------------------------------------------------

    static SchematicDesign vcf() {
        SheetPen pen = filterControl();
        feedback(filterCell(pen, 0, "R10", CELL_OHM, "R11", "R13", "U1", "C1"), "R12", CELL_OHM)
                .follower("U3", 23, -10).wire(CELL_WIDTH, -10, CELL_WIDTH, -8);
        feedback(filterCell(pen, 1, "R14", CELL_OHM, "R15", "R17", "U2", "C2"), "R16", CELL_OHM)
                .follower("U4", 23, -10);
        return filterOutput(pen);
    }

    /** Suiveurs à JFET au lieu des AOP. */
    static SchematicDesign jfetVcf() {
        SheetPen pen = filterControl();
        sourceFollower(feedback(filterCell(pen, 0, "R10", CELL_OHM, "R11", "R13", "U1", "C1"), "R12", CELL_OHM),
                "J1", "R18");
        sourceFollower(feedback(filterCell(pen, 1, "R14", CELL_OHM, "R15", "R17", "U2", "C2"), "R16", CELL_OHM),
                "J2", "R19");
        return filterOutput(pen);
    }

    /** La sortie revient dans la première cellule : R12 par-dessus tout, R20 pour amortir. */
    static SchematicDesign resonantVcf() {
        SheetPen pen = filterControl();
        feedback(filterCell(pen, 0, "R10", RESONANT_OHM, "R11", "R13", "U1", "C1"), "R20", RESONANT_OHM)
                .follower("U3", 23, -10).wire(CELL_WIDTH, -10, CELL_WIDTH, -8)
                .resistor("R12", CELL_OHM, 13, -17).wire(9, -14, 9, -17, 11, -17)
                .wire(15, -17, 2 * CELL_WIDTH, -17, 2 * CELL_WIDTH, -14);
        filterCell(pen, 1, "R14", CELL_OHM, "R15", "R17", "U2", "C2").follower("U4", 23, -10);
        return filterOutput(pen);
    }

    /** Le convertisseur, et ses deux courants amenés sous les OTA des deux cellules. */
    private static SheetPen filterControl() {
        int left = CELL_WIDTH + CELL_BIAS_X - BIAS_X - BIAS_SPACING;
        int first = left + BIAS_X;
        int second = first + BIAS_SPACING;
        return exponential(left, 2).from(0, 0).wire(first, -1, CELL_BIAS_X, -1, CELL_BIAS_X, -7)
                .wire(second, -1, second, -7).input("JA", AUDIO, -2, -8).wire(-2, -8, 0, -8);
    }

    /**
     * Cellule passe-bas : l'OTA compare l'entrée et la sortie, et charge son condensateur jusqu'à l'égalité. Reste à
     * poser le suiveur, d'entrée (21, −9) et de sortie ({@link #CELL_WIDTH}, −10), qui revient par la ligne y = −14.
     */
    private static SheetPen filterCell(SheetPen pen, int rank, String input, double inputOhm, String inputBase,
                                       String otherBase, String ota, String capacitor) {
        return amplifierInput(pen.from(rank * CELL_WIDTH, 0), input, inputOhm, inputBase, otherBase, ota)
                .standingCapacitor(capacitor, 4.7e-10, 17, -6).wire(17, -8, 17, -9).ground(17, -4)
                .wire(14, -9, 21, -9);
    }

    /** Résistance de retour d'une cellule, de la sortie de son suiveur à l'entrée « − » de son OTA. */
    private static SheetPen feedback(SheetPen pen, String ref, double ohms) {
        return pen.resistor(ref, ohms, 13, -14).wire(9, -12, 9, -14, 11, -14).wire(15, -14, 20, -14);
    }

    /** Entrée d'un OTA en (12, −9) : un pont diviseur sur chaque patte, pour rester sous 20 mV. */
    private static SheetPen amplifierInput(SheetPen pen, String input, double inputOhm, String inputBase,
                                           String otherBase, String ota) {
        return pen.wire(0, -8, 1, -8).resistor(input, inputOhm, 3, -8).wire(5, -8, 10, -8)
                .standingResistor(inputBase, 220.0, 6, -5).wire(6, -8, 6, -7).ground(6, -3)
                .resistor(otherBase, 220.0, 6, -12).wire(4, -12, 3, -12).ground(3, -12)
                .wire(8, -12, 9, -12, 9, -10, 10, -10)
                .ota(ota, 12, -9);
    }

    private static SheetPen sourceFollower(SheetPen pen, String jfet, String load) {
        return pen.jfet(jfet, 23, -9).vcc(24, -11).standingResistor(load, 1.2e4, 24, -5).vee(24, -3)
                .wire(24, -7, CELL_WIDTH, -7, CELL_WIDTH, -14, 20, -14);
    }

    /** Relie la seconde cellule au jack de sortie. */
    private static SchematicDesign filterOutput(SheetPen pen) {
        int end = 2 * CELL_WIDTH;
        return pen.from(0, 0).wire(end, -10, end + 3, -10).output("JO", AUDIO, end + 3, -10)
                .finish(end + 3, -10);
    }

    // ---- Ampli commandé -----------------------------------------------------------------------------------------

    static SchematicDesign vca() {
        int left = 24;
        SheetPen pen = new SheetPen();
        amplifierInput(pen.from(left, 0).input("JA", AUDIO, -2, -8).wire(-2, -8, 0, -8), "R4", 5.6e4, "R5", "R6", "U2")
                .standingResistor("R7", 2.7e4, 17, -6).wire(17, -8, 17, -9).ground(17, -4)
                .wire(14, -9, 21, -9).follower("U3", 23, -10).wire(27, -10, 30, -10).output("JO", AUDIO, 30, -10);
        return pen.from(0, 1)
                // U1 et Q1 : le courant de R2 vaut CV / 10 kΩ. Q2 et Q3 le recopient vers l'OTA.
                .input("JC", CONTROL, 4, 8).wire(4, 8, 7, 8).opAmp("U1", 9, 7).wire(11, 7, 13, 7)
                .resistor("R1", 1.0e4, 15, 7).wire(17, 7, 20, 7).clampDiode("D1", 18, 10).wire(18, 7, 18, 8)
                .npn("Q1", 22, 7).standingResistor("R2", 1.0e4, 23, 12).wire(23, 9, 23, 10).ground(23, 14)
                .wire(23, 9, 21, 9, 21, 14, 6, 14, 6, 6, 7, 6)
                .mirroredPnp("Q2", 27, 3).vcc(26, 1).pnp("Q3", 33, 3).vcc(34, 1)
                .wire(23, 5, 31, 5, 31, 3).wire(29, 3, 29, 5)
                .wire(34, 5, 34, 6).standingResistor("R3", 1.2e4, 34, 8)
                .wire(34, 10, 34, 11, left + CELL_BIAS_X, 11, left + CELL_BIAS_X, -8)
                .from(left, 0).finish(30, -10);
    }

    // ---- Enveloppes -----------------------------------------------------------------------------------------------

    static SchematicDesign attackRelease() {
        return envelopeInput()
                .resistor("R2", 4.7e5, 16, 5).wire(6, 0, 6, 5, 14, 5).wire(18, 5, 27, 5, 27, -1)
                .resistor("R1", 1.0e4, 23, -1).wire(25, -1, 35, -1)
                .standingCapacitor("C1", 1.0e-6, 30, 2).wire(30, -1, 30, 0).ground(30, 4)
                .follower("U1", 37, -2).wire(41, -2, 44, -2).output("JO", CONTROL, 44, -2)
                .finish(44, -2);
    }

    static SchematicDesign adsr() {
        return envelopeInput()
                .resistor("R1", 4.7e3, 23, -1).wire(25, -1, 28, -1)
                .resistor("R2", 1.0e5, 30, -1).wire(27, -1, 27, 3, 28, 3).polarizedCapacitor("C2", 1.0e-5, 30, 3)
                .wire(32, 3, 33, 3, 33, -1).wire(32, -1, 45, -1)
                .standingResistor("R3", 1.0e5, 36, 2).wire(36, -1, 36, 0).ground(36, 4)
                .standingCapacitor("C1", 1.0e-6, 40, 2).wire(40, -1, 40, 0).ground(40, 4)
                .follower("U1", 47, -2).wire(51, -2, 54, -2).output("JO", CONTROL, 54, -2)
                .finish(54, -2);
    }

    /** U2 et D1, la diode « idéale » : le nœud (19, −1) suit la porte quand elle monte, et la lâche quand elle descend. */
    private static SheetPen envelopeInput() {
        return new SheetPen().input("JG", GATE, 4, 0).wire(4, 0, 9, 0).opAmp("U2", 11, -1).wire(13, -1, 15, -1)
                .diode("D1", 17, -1).wire(19, -1, 21, -1).wire(20, -1, 20, -5, 8, -5, 8, -2, 9, -2);
    }

    // ---- Convertisseur ----------------------------------------------------------------------------------------------

    /** Échelle R-2R de 8 bits, puis un AOP de gain 16/15 : un pas vaut 1/48 V, soit un quart de demi-ton. */
    static SchematicDesign converter() {
        int bits = 8;
        int pitch = 7;
        SheetPen pen = new SheetPen().standingResistor("RT", 2.0e5, 2, 3).wire(2, 1, 2, 0, pitch, 0).ground(2, 5);
        for (int bit = 0; bit < bits; bit++) {
            pen.from((bit + 1) * pitch, 0).standingResistor("RA" + bit, 2.0e5, 0, 3).wire(0, 0, 0, 1)
                    .boardInput("D" + bit, 0, 5);
            if (bit > 0) {
                pen.resistor("RB" + bit, 1.0e5, -3, 0).wire(-pitch, 0, -5, 0).wire(-1, 0, 0, 0);
            }
        }
        return pen.from(bits * pitch, 0).wire(0, 0, 5, 0).opAmp("U1", 7, -1).wire(9, -1, 14, -1)
                .resistor("RF", 1.0e3, 7, -6).wire(5, -6, 4, -6, 4, -2, 5, -2).wire(9, -6, 11, -6, 11, -1)
                .resistor("RG", 1.5e4, 0, -6).wire(2, -6, 4, -6).wire(-2, -6, -3, -6).ground(-3, -6)
                .output("JO", PITCH, 14, -1)
                .finish(14, -1);
    }
}
