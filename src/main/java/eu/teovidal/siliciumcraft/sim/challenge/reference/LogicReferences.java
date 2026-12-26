package eu.teovidal.siliciumcraft.sim.challenge.reference;

import java.util.Map;

import eu.teovidal.siliciumcraft.sim.challenge.reference.LogicPen.Net;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;

/**
 * Circuits de référence des défis logiques : des solutions de cours, correctes mais sans astuce. Leurs mesures
 * servent d'adversaire au joueur seul ; leur dessin ne lui est jamais montré.
 */
public final class LogicReferences {

    /** Demi-période de l'horloge d'essai : 1 µs. Au banc, l'horloge est celle du défi. */
    private static final long HALF_PERIOD_PS = 1_000_000L;

    private LogicReferences() {
    }

    // ---- Arithmétique ------------------------------------------------------------------

    /** S = A ⊕ B ⊕ CIN, COUT = A·B + CIN·(A ⊕ B). */
    private static LogicSheet fullAdderSheet() {
        LogicPen d = new LogicPen();
        Net a = d.in("A");
        Net b = d.in("B");
        Net carry = d.in("CIN");
        Net half = d.xor(a, b);
        d.out("S", d.xor(half, carry));
        d.out("COUT", d.or(d.and(a, b), d.and(half, carry)));
        return d.sheet("FA");
    }

    public static LogicDesign fullAdder() {
        return LogicDesign.EMPTY.withGateModels(ReferenceGates.ALL).withSheet(fullAdderSheet());
    }

    /** Huit additionneurs complets : la retenue les traverse l'un après l'autre. */
    public static LogicDesign adder() {
        LogicPen d = new LogicPen(fullAdderSheet());
        Net[] a = d.in("A", 8);
        Net[] b = d.in("B", 8);
        Net carry = d.in("CIN");
        Net[] sum = new Net[8];
        for (int i = 0; i < sum.length; i++) {
            Map<String, Net> adder = d.chip("FA", a[i], b[i], carry);
            sum[i] = adder.get("S");
            carry = adder.get("COUT");
        }
        d.out("S", sum);
        d.out("COUT", carry);
        return d.design("ADD8");
    }

    /** La multiplication posée : quatre produits partiels, additionnés ligne par ligne. */
    public static LogicDesign multiplier() {
        LogicPen d = new LogicPen(fullAdderSheet());
        Net[] a = d.in("A", 4);
        Net[] b = d.in("B", 4);
        Net zero = d.constant(0);
        Net[] product = new Net[8];
        Net[] row = new Net[4];
        for (int i = 0; i < 4; i++) {
            row[i] = d.and(a[i], b[0]);
        }
        product[0] = row[0];
        Net top = zero;
        for (int j = 1; j < 4; j++) {
            Net carry = zero;
            Net[] next = new Net[4];
            for (int i = 0; i < 4; i++) {
                Net above = i < 3 ? row[i + 1] : top;
                Map<String, Net> adder = d.chip("FA", above, d.and(a[i], b[j]), carry);
                next[i] = adder.get("S");
                carry = adder.get("COUT");
            }
            row = next;
            top = carry;
            product[j] = row[0];
        }
        product[4] = row[1];
        product[5] = row[2];
        product[6] = row[3];
        product[7] = top;
        d.out("P", product);
        return d.design("MUL4");
    }

    /** Une tranche d'un bit : additionneur-soustracteur, trois fonctions logiques, et le choix du résultat. */
    private static LogicSheet aluSlice() {
        LogicPen d = new LogicPen(fullAdderSheet());
        Net a = d.in("A");
        Net b = d.in("B");
        Net carry = d.in("CIN");
        Net less = d.in("LESS");
        Net op0 = d.in("OP0");
        Net op1 = d.in("OP1");
        Net op2 = d.in("OP2");
        Map<String, Net> adder = d.chip("FA", a, d.xor(b, op0), carry);
        Net logic = d.mux(op0, d.and(a, b), d.or(a, b));
        d.out("Y", d.mux(op2, d.mux(op1, adder.get("S"), logic), d.mux(op0, d.xor(a, b), less)));
        d.out("COUT", adder.get("COUT"));
        return d.sheet("SLICE");
    }

    /** Huit tranches. A < B quand la soustraction n'a pas de retenue sortante. */
    public static LogicDesign alu() {
        LogicPen d = new LogicPen(fullAdderSheet(), aluSlice());
        Net[] a = d.in("A", 8);
        Net[] b = d.in("B", 8);
        Net[] op = d.in("OP", 3);
        Net zero = d.constant(0);
        Net less = d.net(1);
        Net carry = op[0]; // une soustraction ajoute le complément de B, plus 1
        Net[] y = new Net[8];
        for (int i = 0; i < y.length; i++) {
            Map<String, Net> slice = d.chip("SLICE", a[i], b[i], carry, i == 0 ? less : zero, op[0], op[1], op[2]);
            y[i] = slice.get("Y");
            carry = slice.get("COUT");
        }
        d.drive(less, ReferenceGates.NOT, carry);
        d.out("Y", y);
        d.out("ZERO", d.not(d.any(y)));
        return d.design("ALU8");
    }

    // ---- Décodage et comparaison ----------------------------------------------------------

    /** Une somme de produits par segment, simplifiée à la main (tableaux de Karnaugh). */
    public static LogicDesign sevenSegments() {
        LogicPen d = new LogicPen();
        Net[] x = d.in("D", 4);
        Net n0 = d.not(x[0]);
        Net n1 = d.not(x[1]);
        Net n2 = d.not(x[2]);
        Net n2n0 = d.and(n2, n0);
        Net x1n0 = d.and(x[1], n0);
        Net n1n0 = d.and(n1, n0);
        Net x2n1 = d.and(x[2], n1);
        Net n2x1 = d.and(n2, x[1]);
        d.out("SEG",
                d.any(x[3], x[1], d.and(x[2], x[0]), n2n0),
                d.any(n2, n1n0, d.and(x[1], x[0])),
                d.any(x[2], n1, x[0]),
                d.any(x[3], n2n0, n2x1, d.and(x2n1, x[0]), x1n0),
                d.any(n2n0, x1n0),
                d.any(x[3], n1n0, x2n1, d.and(x[2], n0)),
                d.any(x[3], x2n1, n2x1, x1n0));
        return d.design("SEG7");
    }

    /** Bit de poids fort d'abord : A > B au premier bit qui diffère, si c'est A qui a le 1. */
    public static LogicDesign comparator() {
        LogicPen d = new LogicPen();
        Net[] a = d.in("A", 4);
        Net[] b = d.in("B", 4);
        Net[] same = new Net[4];
        Net[] greater = new Net[4];
        for (int i = 0; i < 4; i++) {
            same[i] = d.not(d.xor(a[i], b[i]));
            greater[i] = d.and(a[i], d.not(b[i]));
        }
        Net equalTop = d.and(same[3], same[2]);
        Net equal = d.and(equalTop, d.and(same[1], same[0]));
        Net greaterAny = d.any(greater[3], d.and(same[3], greater[2]), d.and(equalTop, greater[1]),
                d.all(equalTop, same[1], greater[0]));
        d.out("LT", d.not(d.or(equal, greaterAny)));
        d.out("EQ", equal);
        d.out("GT", greaterAny);
        return d.design("CMP4");
    }

    // ---- Circuits synchrones -----------------------------------------------------------------

    /** Chaque bascule change d'état quand tous les chiffres binaires au-dessous débordent, ou au passage 9 → 0. */
    public static LogicDesign decadeCounter() {
        LogicPen d = new LogicPen();
        Net clock = d.clock("CLK", HALF_PERIOD_PS);
        Net run = d.not(d.in("RESET"));
        Net enable = d.in("EN");
        Net[] q = d.bits(4);
        Net nine = d.and(q[3], q[0]);
        Net step = d.and(enable, q[0]);
        Net step2 = d.and(step, q[1]);
        Net[] toggle = {enable, d.and(step, d.not(q[3])), step2,
                d.or(d.and(step2, q[2]), d.and(step, q[3]))};
        for (int i = 0; i < 4; i++) {
            d.flipFlop(q[i], d.and(d.xor(q[i], toggle[i]), run), clock);
        }
        d.out("Q", q);
        d.out("CO", nine);
        return d.design("DECADE");
    }

    /** Registre à décalage rebouclé : x⁸ + x² + x + 1. */
    public static LogicDesign crc8() {
        LogicPen d = new LogicPen();
        Net clock = d.clock("CLK", HALF_PERIOD_PS);
        Net run = d.not(d.in("RESET"));
        Net data = d.in("D");
        Net[] crc = d.bits(8);
        Net feedback = d.xor(crc[7], data);
        Net[] next = {feedback, d.xor(crc[0], feedback), d.xor(crc[1], feedback), crc[2], crc[3], crc[4], crc[5],
                crc[6]};
        for (int i = 0; i < 8; i++) {
            d.flipFlop(crc[i], d.and(next[i], run), clock);
        }
        d.out("CRC", crc);
        return d.design("CRC8");
    }

    /**
     * Un compteur de 7 bits part au front descendant de RX : 3 bits pour la position dans le bit (8 cycles),
     * 4 bits pour son rang. RX est lu au milieu de chaque bit.
     */
    public static LogicDesign serialReceiver() {
        LogicPen d = new LogicPen();
        Net clock = d.clock("CLK", HALF_PERIOD_PS);
        Net run = d.not(d.in("RESET"));
        Net line = d.net(1);
        d.flipFlop(line, d.in("RX"), clock);
        Net idleLine = d.not(line);

        Net busy = d.net(1);
        Net[] count = d.bits(7);
        Net carry = busy;
        for (int i = 0; i < count.length; i++) {
            Net next = d.xor(count[i], carry);
            if (i < count.length - 1) {
                carry = d.and(carry, count[i]);
            }
            d.flipFlop(count[i], d.and(next, busy), clock);
        }
        Net middle = d.all(busy, d.and(count[0], count[1]), d.not(count[2]));
        Net first = d.not(d.any(count[3], count[4], count[5], count[6]));
        Net last = d.and(count[6], count[3]);
        Net ended = d.and(middle, last);
        Net glitch = d.all(middle, first, line);
        d.flipFlop(busy, d.and(run, d.mux(busy, idleLine, d.not(d.or(ended, glitch)))), clock);

        Net shift = d.and(middle, d.not(d.or(first, last)));
        Net[] data = d.bits(8);
        for (int i = 0; i < 8; i++) {
            d.flipFlop(data[i], d.mux(shift, data[i], i == 7 ? line : data[i + 1]), clock);
        }
        d.out("DATA", data);
        d.out("VALID", d.and(ended, line));
        return d.design("UARTRX");
    }
}
