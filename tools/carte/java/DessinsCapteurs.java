package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.Slice;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;

/** Outil de la carte des usines : les trois cartes de la famille « capteurs », dessinées pour être lues. */
final class DessinsCapteurs {

    private static final GateModel XOR = new GateModel(new UUID(0, 4), "", GateType.XOR, 2,
            GateSpecs.combinational(8_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 6, "pmos", 6)));
    private static final GateModel NAND = new GateModel(new UUID(0, 5), "", GateType.NAND, 2,
            GateSpecs.combinational(4_000, 1.25e-10, 1.0e-9, 50), new Bom(Map.of("nmos", 2, "pmos", 2)));
    private static final List<GateModel> PORTES =
            List.of(SequencerDrawing.NOT, SequencerDrawing.AND, SequencerDrawing.FLIP_FLOP, XOR, NAND);

    /** Demi-période du quartz : 25 ms, donc un front montant et une ligne écrite par tick de jeu. */
    private static final long DEMI_PERIODE_PS = 25_000_000_000L;
    private static final int LARGEUR_BUS = 16;

    private DessinsCapteurs() {
    }

    // ---- Schémas électroniques ----------------------------------------------------------------------------

    private static void piece(List<Part> parts, String kind, String ref, int x, int y, Orientation o,
                              Map<String, Double> values) {
        parts.add(new Part(kind, x, y, o, ref, values));
    }

    private static void vertical(List<Part> parts, String kind, String ref, int x, int y, Map<String, Double> values) {
        piece(parts, kind, ref, x, y, Orientation.R90, values);
    }

    private static void borne(List<Part> parts, String kind, String ref, int x, int y) {
        piece(parts, kind, ref, x, y, Orientation.R0, Map.of());
    }

    private static void fil(List<WireSegment> wires, int... xy) {
        for (int i = 0; i + 3 < xy.length; i += 2) {
            wires.add(new WireSegment(xy[i], xy[i + 1], xy[i + 2], xy[i + 3]));
        }
    }

    private static Map<String, Double> ohms(double ohms) {
        return Map.of("ohms", ohms);
    }

    /**
     * Interrupteur crépusculaire : un pont diviseur à photorésistance et un comparateur à hystérésis (LM358 sous 5 V).
     *
     * <pre>
     *   VCC ─[LDR1]─●─[R1 4,7k]─ masse        V(lum) = 5 V · R1 / (R1 + LDR)
     *               └───────────── (−) U1 ─●─ Y      la sortie monte quand il fait noir
     *   VCC ─[R2 180k]─●─[R3 220k]─ masse   │
     *                  ├────────── (+)      │
     *                  └─────[R4 220k]──────┘
     * </pre>
     *
     * Seuils : la sortie du LM358 vaut 0 V ou 5 − 1,35 = 3,65 V. Au nœud (+), avec G = 1/R :
     * <ul>
     *   <li>sortie à 0 (lampe éteinte) : 5·G2 / (G2 + G3 + G4) = 5 · 5,56 / 14,65 = <b>1,90 V</b>. La lampe s'allume
     *       quand V(lum) passe dessous : LDR = 4,7k · (5/1,90 − 1) = 7,7 kΩ,
     *       soit 10 lx · (7,7/10)^(−1/0,6) = 15 lx ;</li>
     *   <li>sortie à 3,65 V (lampe allumée) : 1,90 + 3,65·G4 / (G2 + G3 + G4) = <b>3,03 V</b>. Elle s'éteint quand
     *       LDR = 4,7k · (5/3,03 − 1) = 3,06 kΩ, soit 72 lx.</li>
     * </ul>
     * En niveaux de lumière du jeu ({@code AmbientReader}) : elle s'allume à 7 (10 lx) et non à 8 (20 lx), s'éteint
     * à 10 (100 lx) et non à 9 (50 lx). La nuit vaut 4 (1 lx). Sans cet écart, une lampe trop proche de la sonde
     * ferait battre le montage : elle éclairerait la sonde, s'éteindrait, se rallumerait…
     *
     * <p>Mesuré en jeu : en partant de la nuit, allumée à 8 et 9, éteinte à 10 ; en repartant de là, éteinte à 9 et 8,
     * allumée à 7. Allumée la nuit, la lampe donne 10 lx à la carte. Elle suit la lumière en 4 à 13 ticks.
     */
    static BoardDesign veilleuse() {
        List<Part> p = new ArrayList<>();
        List<WireSegment> w = new ArrayList<>();
        borne(p, "supply", "VCC", 0, 0);
        vertical(p, "ldr", "LDR1", 0, 2, Map.of());
        vertical(p, "resistor", "R1", 0, 6, ohms(4.7e3));
        borne(p, "ground", "GND", 0, 8);
        fil(w, 0, 4, 12, 4);
        piece(p, "op_amp", "U1", 14, 5, Orientation.R0, Map.of());
        borne(p, "supply", "VCC", 14, 3);
        borne(p, "ground", "GND", 14, 7);
        borne(p, "supply", "VCC", 5, 8);
        vertical(p, "resistor", "R2", 5, 10, ohms(180e3));
        vertical(p, "resistor", "R3", 5, 14, ohms(220e3));
        borne(p, "ground", "GND", 5, 16);
        fil(w, 5, 12, 10, 12, 10, 6, 12, 6);
        piece(p, "resistor", "R4", 14, 12, Orientation.R0, ohms(220e3));
        fil(w, 10, 12, 12, 12);
        fil(w, 16, 12, 19, 12, 19, 5);
        fil(w, 16, 5, 22, 5);
        borne(p, "output", "Y", 22, 5);
        return BoardTestKit.analog(new SchematicDesign("Veilleuse", "CMOS", p, w, List.of()));
    }

    /**
     * Sonde de température : CTN de 10 kΩ (B = 3950 K) vers VCC, 4,7 kΩ vers la masse, sortie numérisée sur 8 bits.
     *
     * <p>V = 5 V · R1 / (R1 + CTN) et code = ⌊256 · V / 5 V⌋ :
     * <pre>
     *    6 °C  CTN = 24,6 kΩ   V = 0,80 V   code  41
     *   21 °C  CTN = 12,0 kΩ   V = 1,41 V   code  72
     *   51 °C  CTN = 3,46 kΩ   V = 2,88 V   code 147
     *   61 °C  CTN = 2,39 kΩ   V = 3,31 V   code 169
     * </pre>
     * Pourquoi 4,7 kΩ et pas 10 kΩ : la pente, 256 · x(1 − x) · B / T², reste au-dessus d'un code par degré jusqu'à
     * 90 °C. Chaque degré entier de −9 à 99 °C retombe alors sur lui-même une fois arrondi ; avec 10 kΩ, l'afficheur se
     * tromperait d'un degré à partir de 81 °C.
     *
     * <p>Mesuré en jeu : codes 72 sans rien devant la sonde, 147 devant du magma, 41 devant de la glace compactée, 169
     * devant un feu de camp, comme calculé. L'afficheur suit en 4 à 10 ticks.
     */
    static BoardDesign sonde() {
        List<Part> p = new ArrayList<>();
        List<WireSegment> w = new ArrayList<>();
        borne(p, "supply", "VCC", 0, 0);
        vertical(p, "thermistor", "TH1", 0, 2, Map.of());
        vertical(p, "resistor", "R1", 0, 6, ohms(4.7e3));
        borne(p, "ground", "GND", 0, 8);
        fil(w, 0, 4, 6, 4);
        piece(p, "output", "T", 6, 4, Orientation.R0, Map.of("adc8", 1.0));
        return BoardTestKit.analog(new SchematicDesign("Sonde de température", "CMOS", p, w, List.of()));
    }

    // ---- Schéma logique -------------------------------------------------------------------------------------

    /** Feuille en cours de dessin : chaque porte porte le nom de ses nets, sans long fil. */
    private static final class Feuille {
        private final List<LogicPart> parts = new ArrayList<>();
        private final List<WireSegment> wires = new ArrayList<>();
        private int portes;
        private int etiquettes;

        void part(LogicElement element, int x, int y, Orientation o, String ref) {
            parts.add(new LogicPart(element, x, y, o, ref));
        }

        /** Étiquette dont le fanion part à gauche ({@code M0}) ou à droite ({@code R0}) du point. */
        void net(String name, int x, int y, Orientation o) {
            part(new LogicElement.Label(name, 1), x, y, o, "L" + ++etiquettes);
        }

        void porte(GateModel model, int x, int y) {
            part(new LogicElement.Gate(model.id()), x, y, Orientation.R0, "U" + ++portes);
        }

        /** Une porte seule, ses entrées et sa sortie étiquetées. */
        void porte(GateModel model, int x, int y, String out, String... in) {
            porte(model, x, y);
            for (int i = 0; i < in.length; i++) {
                net(in[i], x - 3, y + 2 * i - (in.length - 1), Orientation.M0);
            }
            net(out, x + 3, y, Orientation.R0);
        }
    }

    /**
     * Flèche de chantier : des chevrons qui défilent sur des matrices de DEL, balayées ligne par ligne.
     *
     * <pre>
     *   quartz 20 Hz ─► compteur de 5 bits q4…q0, vidé tant que RUN vaut 0
     *      q2 q1 q0  numéro de la ligne : 8 lignes en 8 ticks, donc une image toutes les 0,4 s
     *                 (mesuré en jeu : 4 images en 40 à 48 ticks, départ compris)
     *      q4 q3     décalage t du motif : 4 images, puis il recommence
     * </pre>
     *
     * Motif : k = distance au bord haut ou bas (0 1 2 3 3 2 1 0), soit k0 = q0 ⊕ q2 et k1 = q1 ⊕ q2. Le point de la
     * colonne c est allumé quand (c + k + t) mod 4 vaut 0 ou 1. Avec s = (k + t) mod 4, un additionneur de 2 bits, et
     * SENS (0 : vers la gauche, 1 : vers la droite, le même motif vu dans un miroir) :
     * <pre>
     *   colonne 0 : a = s1 ⊕ NON(SENS · /s0)        colonne 2 : /a
     *   colonne 1 : b = s1 ⊕ (/SENS · /s0)          colonne 3 : /b        les colonnes 4 à 7 répètent 0 à 3
     * </pre>
     *
     * Bus : 0 à 7 les points (le 7 à gauche), 8 à 10 la ligne, 11 l'écriture, 12 à 15 la matrice n° 0. L'écriture suit
     * RUN : levier baissé, l'image se fige.
     */
    static LogicDesign chevrons() {
        Feuille f = new Feuille();
        f.part(new LogicElement.Input(1), -6, -8, Orientation.R0, "RUN");
        f.net("m", -6, -8, Orientation.R0);
        f.part(new LogicElement.Input(1), 6, -8, Orientation.R0, "SENS");
        f.net("sens", 6, -8, Orientation.R0);
        f.part(new LogicElement.Clock(DEMI_PERIODE_PS, true), 18, -8, Orientation.R0, "Y1");
        f.net("clk", 18, -8, Orientation.R0);

        // Compteur : bit ⊕ retenue, remis à zéro par RUN, puis la bascule. Une ligne par bit.
        String[] retenues = {"", "q0", "r2", "r3", "r4"};
        for (int bit = 0; bit < retenues.length; bit++) {
            int y = 8 * bit;
            if (bit == 0) {
                f.porte(SequencerDrawing.NOT, 0, y - 1);
                f.net("q0", -3, y - 1, Orientation.M0);
            } else {
                f.porte(XOR, 0, y - 1);
                f.net("q" + bit, -3, y - 2, Orientation.M0);
                f.net(retenues[bit], -3, y, Orientation.M0);
            }
            f.porte(SequencerDrawing.AND, 10, y);
            fil(f.wires, 3, y - 1, 7, y - 1);
            f.net("m", 7, y + 1, Orientation.M0);
            f.porte(SequencerDrawing.FLIP_FLOP, 20, y + 1);
            fil(f.wires, 13, y, 17, y);
            f.net("clk", 17, y + 2, Orientation.M0);
            f.net("q" + bit, 23, y + 1, Orientation.R0);
        }
        // Retenues.
        f.porte(SequencerDrawing.AND, 36, 0, "r2", "q0", "q1");
        f.porte(SequencerDrawing.AND, 36, 6, "r3", "r2", "q2");
        f.porte(SequencerDrawing.AND, 36, 12, "r4", "r3", "q3");
        // k, puis s = k + t.
        f.porte(XOR, 36, 20, "k0", "q0", "q2");
        f.porte(XOR, 36, 26, "k1", "q1", "q2");
        f.porte(XOR, 52, 0, "s0", "k0", "q3");
        f.porte(SequencerDrawing.AND, 52, 6, "rs", "k0", "q3");
        f.porte(XOR, 52, 12);
        f.net("k1", 49, 11, Orientation.M0);
        f.net("q4", 49, 13, Orientation.M0);
        fil(f.wires, 55, 12, 59, 12);
        f.porte(XOR, 62, 13);
        f.net("rs", 59, 14, Orientation.M0);
        f.net("s1", 65, 13, Orientation.R0);
        // Les deux colonnes de base, et leurs compléments.
        f.porte(SequencerDrawing.NOT, 52, 20, "nsens", "sens");
        f.porte(SequencerDrawing.NOT, 52, 25, "ns0", "s0");
        colonne(f, NAND, 20, "a", "sens");
        colonne(f, SequencerDrawing.AND, 28, "b", "nsens");

        // Le bus de sortie.
        List<Slice> tranches = new ArrayList<>();
        String[] nets = {"a", "b", "na", "nb", "a", "b", "na", "nb", "q0", "q1", "q2", "m"};
        for (int i = 0; i < nets.length; i++) {
            int bit = i < 8 ? 7 - i : i; // la colonne 0, à gauche, est le bit 7
            tranches.add(new Slice(bit, bit, false));
            f.net(nets[i], 109, -4 + 2 * i, Orientation.M0);
        }
        tranches.add(new Slice(15, 12, true));
        f.part(new LogicElement.Constant(1, 0), 109, -4 + 2 * nets.length, Orientation.R0, "K1");
        f.part(new LogicElement.Slicer(LARGEUR_BUS, tranches), 114, -4, Orientation.M0, "S1");
        fil(f.wires, 114, -4, 118, -4);
        f.part(new LogicElement.Output(LARGEUR_BUS), 118, -4, Orientation.R0, "N");
        return new LogicDesign(new LogicSheet("Chevrons", f.parts, f.wires), List.of(), PORTES, Map.of());
    }

    /** {@code net} = s1 ⊕ porte(commande, /s0), et son complément. */
    private static void colonne(Feuille f, GateModel porte, int y, String net, String commande) {
        f.porte(porte, 72, y);
        f.net(commande, 69, y - 1, Orientation.M0);
        f.net("ns0", 69, y + 1, Orientation.M0);
        fil(f.wires, 75, y, 79, y);
        f.porte(XOR, 82, y + 1);
        f.net("s1", 79, y + 2, Orientation.M0);
        fil(f.wires, 85, y + 1, 91, y + 1);
        f.net(net, 87, y - 1, Orientation.R0);
        fil(f.wires, 87, y - 1, 87, y + 1);
        f.porte(SequencerDrawing.NOT, 94, y + 1);
        f.net("n" + net, 97, y + 1, Orientation.R0);
    }

    /** RUN arrive à gauche, SENS à l'avant, le bus sort à droite. */
    static BoardDesign fleche() {
        LogicDesign design = chevrons();
        Pinout pinout = Pinout.EMPTY.with("RUN", new PinSlot(BoardFace.LEFT, 0))
                .with("SENS", new PinSlot(BoardFace.FRONT, 0)).with("N", new PinSlot(BoardFace.RIGHT, 0));
        return new BoardDesign.Logic(design, pinout.complete(BoardPort.of(design)).orElseThrow());
    }

    /** @return l'image complète attendue, au format de {@code LedMatrix} : calculée depuis le motif, sans les portes */
    static long image(int t, boolean droite) {
        long image = 0L;
        for (int row = 0; row < 8; row++) {
            for (int column = 0; column < 8; column++) {
                int seen = droite ? 7 - column : column;
                if ((seen + Math.min(row, 7 - row) + t) % 4 < 2) {
                    image |= 1L << 8 * row + 7 - column;
                }
            }
        }
        return image;
    }
}
