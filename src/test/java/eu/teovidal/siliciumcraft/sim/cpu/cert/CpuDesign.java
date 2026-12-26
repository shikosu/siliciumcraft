package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.sim.invention.CmosGates;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.Repeat;
import eu.teovidal.siliciumcraft.sim.cpu.cert.SheetBuilder.Signal;

/**
 * Un processeur RV32I monocycle dessiné comme le ferait un joueur : feuilles, sous-circuits, bus et fils.
 * L'architecture est celle de {@link CpuBuilder} : additionneurs de Kogge-Stone, banc de 31 registres à deux
 * lectures par multiplexeurs, un seul décaleur retourné pour les décalages à gauche.
 *
 * <p>Deux dessins du même processeur : bit à bit ({@link #build}), et avec les éclateurs à tranches, les
 * portes et puces répétées et quelques étiquettes ({@link #buildCompact}) pour les portes de mots, les
 * multiplexeurs, le banc de registres, les immédiats et l'UAL. Le reste est commun.
 */
public final class CpuDesign {

    private static final int W = 32;

    /** Vrai pour le dessin avec les éléments répétés et les tranches. */
    private final boolean compact;

    private final List<LogicSheet> chips = new ArrayList<>();
    private final GateModel not;
    private final GateModel buffer;
    private final GateModel nand;
    private final GateModel and;
    private final GateModel or;
    private final GateModel xor;
    private final GateModel dff;

    private CpuDesign(boolean compact) {
        this.compact = compact;
        not = CmosGates.invent(1, GateType.NOT);
        buffer = CmosGates.invent(2, GateType.BUFFER);
        nand = CmosGates.invent(3, GateType.NAND);
        and = CmosGates.invent(4, GateType.AND);
        or = CmosGates.invent(5, GateType.OR);
        xor = CmosGates.invent(6, GateType.XOR);
        dff = CmosGates.invent(7, GateType.D_FLIP_FLOP);
    }

    private List<GateModel> models() {
        return List.of(not, buffer, nand, and, or, xor, dff);
    }

    private static LogicDesign drawn;

    /** @return le plan du processeur, nommé « rv32i » ; dessiné une fois (quelques secondes) */
    public static synchronized LogicDesign build() {
        if (drawn == null) {
            drawn = draw(false);
        }
        return drawn;
    }

    private static LogicDesign drawnCompact;

    /** @return le même processeur, dessiné avec les nouveaux éléments */
    public static synchronized LogicDesign buildCompact() {
        if (drawnCompact == null) {
            drawnCompact = draw(true);
        }
        return drawnCompact;
    }

    private static LogicDesign draw(boolean compact) {
        CpuDesign cpu = new CpuDesign(compact);
        cpu.wordGates();
        cpu.multiplexers();
        cpu.adder();
        cpu.shifter();
        cpu.registers();
        cpu.decode();
        cpu.immediates();
        cpu.branch();
        cpu.memory();
        cpu.writeBack();
        cpu.programCounter();
        LogicSheet top = cpu.top();
        return new LogicDesign(top, cpu.chips, cpu.models(), Map.of());
    }

    private void sheet(String name, Consumer<SheetBuilder> drawing) {
        SheetBuilder d = new SheetBuilder(name, chips, models());
        drawing.accept(d);
        chips.add(d.build());
    }

    private interface Bit {
        Signal of(int bit);
    }

    private static Signal[] bits(int count, Bit bit) {
        Signal[] result = new Signal[count];
        for (int i = 0; i < count; i++) {
            result[i] = bit.of(i);
        }
        return result;
    }

    private Signal any(SheetBuilder d, Signal... signals) {
        List<Signal> level = List.of(signals);
        while (level.size() > 1) {
            List<Signal> next = new ArrayList<>();
            for (int i = 0; i + 1 < level.size(); i += 2) {
                next.add(d.gate(or, level.get(i), level.get(i + 1)));
            }
            if (level.size() % 2 == 1) {
                next.add(level.getLast());
            }
            level = next;
        }
        return level.getFirst();
    }

    private Signal all(SheetBuilder d, Signal... signals) {
        Signal result = signals[0];
        for (int i = 1; i < signals.length; i++) {
            result = d.gate(and, result, signals[i]);
        }
        return result;
    }

    // ---- Portes de mots --------------------------------------------------------------

    private void wordGates() {
        word("XOR32", xor);
        word("AND32", and);
        word("OR32", or);
        masked("XORB32", xor);
        masked("ANDB32", and);
    }

    /** A, B (32 bits) → Y : une porte par bit. */
    private void word(String name, GateModel model) {
        sheet(name, d -> {
            Signal a = d.in("A", W);
            Signal b = d.in("B", W);
            d.column();
            if (compact) {
                d.out("Y", d.gates(model, W, List.of(), a, b));
                return;
            }
            Signal[] as = d.split(a);
            Signal[] bs = d.split(b);
            d.column();
            Signal[] ys = bits(W, i -> d.gate(model, as[i], bs[i]));
            d.column();
            d.out("Y", d.join(ys));
        });
    }

    /** A (32 bits) combiné au seul bit B. */
    private void masked(String name, GateModel model) {
        sheet(name, d -> {
            Signal a = d.in("A", W);
            Signal b = d.in("B", 1);
            d.column();
            if (compact) {
                d.out("Y", d.gates(model, W, List.of("2"), a, b));
                return;
            }
            Signal[] as = d.split(a);
            d.column();
            Signal[] ys = bits(W, i -> d.gate(model, as[i], b));
            d.column();
            d.out("Y", d.join(ys));
        });
    }

    // ---- Multiplexeurs ---------------------------------------------------------------

    private void multiplexers() {
        sheet("MUXB", d -> {
            Signal s = d.in("S", 1);
            Signal ns = d.in("NS", 1);
            Signal a = d.in("A", 1);
            Signal b = d.in("B", 1);
            d.column();
            Signal one = d.gate(nand, s, a);
            Signal zero = d.gate(nand, ns, b);
            d.column();
            d.out("Y", d.gate(nand, one, zero));
        });
        // Y = S ? A : B, sur 32 bits.
        sheet("MUX32", d -> {
            Signal s = d.in("S", 1);
            Signal a = d.in("A", W);
            Signal b = d.in("B", W);
            Signal ns = d.gate(not, s);
            d.column();
            if (compact) {
                d.out("Y", muxBits(d, W, s, ns, a, b));
                return;
            }
            Signal[] as = d.split(a);
            Signal[] bs = d.split(b);
            d.column();
            Signal[] ys = bits(W, i -> d.chip("MUXB", "S", s, "NS", ns, "A", as[i], "B", bs[i]).get("Y"));
            d.column();
            d.out("Y", d.join(ys));
        });
        // Huit mots, choisis par S2 S1 S0.
        sheet("MUX8W", d -> {
            Signal[] s = bits(3, i -> d.in("S" + i, 1));
            Signal[] in = bits(8, i -> d.in("I" + i, W));
            d.column();
            Signal[] level = in;
            for (int stage = 0; stage < 3; stage++) {
                Signal[] from = level;
                Signal select = s[stage];
                level = bits(from.length / 2, i -> mux(d, select, from[2 * i + 1], from[2 * i]));
                d.column();
            }
            d.out("Y", level[0]);
        });
    }

    /** Une rangée de MUXB : Y = S ? A : B sur {@code width} bits. */
    private static Signal muxBits(SheetBuilder d, int width, Signal s, Signal ns, Signal a, Signal b) {
        return d.chips("MUXB", new Repeat(width, List.of("S", "NS")), "S", s, "NS", ns, "A", a, "B", b).get("Y");
    }

    private static Signal mux(SheetBuilder d, Signal select, Signal ifOne, Signal ifZero) {
        return d.chip("MUX32", "S", select, "A", ifOne, "B", ifZero).get("Y");
    }

    // ---- Additionneur à préfixes (Kogge-Stone) ---------------------------------------

    private void adder() {
        sheet("PFX", d -> {
            Signal g = d.in("G", 1);
            Signal p = d.in("P", 1);
            Signal gl = d.in("GL", 1);
            Signal pl = d.in("PL", 1);
            d.column();
            Signal carried = d.gate(and, p, gl);
            d.column();
            d.out("GO", d.gate(or, g, carried));
            d.out("PO", d.gate(and, p, pl));
        });
        for (int step = 1; step < W; step *= 2) {
            prefixLevel(step);
        }
        sheet("ADD32", d -> {
            Signal a = d.in("A", W);
            Signal b = d.in("B", W);
            Signal carryIn = d.in("CI", 1);
            d.column();
            Signal p = d.chip("XOR32", "A", a, "B", b).get("Y");
            Signal g = d.chip("AND32", "A", a, "B", b).get("Y");
            d.column();
            Signal generate;
            if (compact) {
                Signal[] gs = d.slice(g, "31:1, 0");
                Signal low = d.gate(or, gs[1], d.gate(and, d.slice(p, "0")[0], carryIn));
                generate = d.assemble(W, "31:1, 0", gs[0], low);
            } else {
                Signal[] gs = d.split(g);
                Signal[] ps = d.split(p);
                d.column();
                gs[0] = d.gate(or, gs[0], d.gate(and, ps[0], carryIn));
                generate = d.join(gs);
            }
            Signal propagate = p;
            d.column();
            for (int step = 1; step < W; step *= 2) {
                Map<String, Signal> level = d.chip("KS" + step, "G", generate, "P", propagate);
                generate = level.get("GO");
                propagate = level.get("PO");
            }
            d.column();
            Signal shifted;
            Signal carryOut;
            if (compact) {
                Signal[] carries = d.slice(generate, "30:0, 31");
                shifted = d.assemble(W, "31:1, 0", carries[0], carryIn);
                carryOut = carries[1];
            } else {
                Signal[] carries = d.split(generate);
                d.column();
                shifted = d.join(bits(W, i -> i == 0 ? carryIn : carries[i - 1]));
                carryOut = carries[W - 1];
            }
            d.column();
            d.out("S", d.chip("XOR32", "A", p, "B", shifted).get("Y"));
            d.out("CO", carryOut);
        });
    }

    /** Sous le pas, le bit passe par deux tampons : un sous-circuit ne relie pas une entrée à une sortie. */
    private void prefixLevel(int step) {
        sheet("KS" + step, d -> {
            Signal g = d.in("G", W);
            Signal p = d.in("P", W);
            d.column();
            if (compact) {
                String high = "31:" + step;
                String kept = W - 1 - step + ":0";
                String low = step - 1 + ":0";
                Signal[] gs = d.slice(g, high + ", " + kept + ", " + low);
                Signal[] ps = d.slice(p, high + ", " + kept + ", " + low);
                d.column();
                Map<String, Signal> cells = d.chips("PFX", new Repeat(W - step, List.of()), "G", gs[0], "P", ps[0],
                        "GL", gs[1], "PL", ps[1]);
                d.column();
                d.out("GO", d.assemble(W, high + ", " + low, cells.get("GO"), gs[2]));
                d.out("PO", d.assemble(W, high + ", " + low, cells.get("PO"), ps[2]));
                return;
            }
            Signal[] gs = d.split(g);
            Signal[] ps = d.split(p);
            d.column();
            Signal[] go = new Signal[W];
            Signal[] po = new Signal[W];
            for (int i = 0; i < W; i++) {
                if (i < step) {
                    go[i] = d.gate(buffer, gs[i]);
                    po[i] = d.gate(buffer, ps[i]);
                } else {
                    Map<String, Signal> cell = d.chip("PFX", "G", gs[i], "P", ps[i], "GL", gs[i - step],
                            "PL", ps[i - step]);
                    go[i] = cell.get("GO");
                    po[i] = cell.get("PO");
                }
            }
            d.column();
            d.out("GO", d.join(go));
            d.out("PO", d.join(po));
        });
    }

    // ---- Décaleur --------------------------------------------------------------------

    private void shifter() {
        // Un étage : décale à droite de « by » bits si S, en faisant entrer FILL.
        for (int by = 1; by < W; by *= 2) {
            int step = by;
            sheet("SHR" + by, d -> {
                Signal a = d.in("A", W);
                Signal s = d.in("S", 1);
                Signal fill = d.in("FILL", 1);
                d.column();
                Signal moved;
                if (compact) {
                    String entering = step == 1 ? "31" : "31:" + (W - step) + "×1";
                    moved = d.assemble(W, entering + ", " + (W - 1 - step) + ":0", fill,
                            d.slice(a, "31:" + step)[0]);
                } else {
                    Signal[] as = d.split(a);
                    d.column();
                    moved = d.join(bits(W, i -> i + step < W ? as[i + step] : fill));
                }
                d.column();
                d.out("Y", mux(d, s, moved, a));
            });
        }
        // Un seul décaleur à droite ; à gauche, on retourne le mot avant et après.
        sheet("SHIFTER", d -> {
            Signal a = d.in("A", W);
            Signal amount = d.in("N", 5);
            Signal left = d.in("LEFT", 1);
            Signal fill = d.in("FILL", 1);
            d.column();
            Signal[] as = d.split(a);
            Signal[] n = d.split(amount);
            d.column();
            Signal reversed = d.join(bits(W, i -> as[W - 1 - i]));
            d.column();
            Signal value = mux(d, left, reversed, a);
            for (int stage = 0; stage < 5; stage++) {
                value = d.chip("SHR" + (1 << stage), "A", value, "S", n[stage], "FILL", fill).get("Y");
            }
            d.column();
            Signal[] result = d.split(value);
            d.column();
            Signal back = d.join(bits(W, i -> result[W - 1 - i]));
            d.column();
            // Sortance 50 : « left » ne peut pas valider seul les deux multiplexeurs (2 × 33 entrées).
            d.out("Y", mux(d, d.gate(buffer, left), back, value));
        });
    }

    // ---- Banc de registres -----------------------------------------------------------

    private void registers() {
        sheet("REGBIT", d -> {
            Signal value = d.in("D", 1);
            Signal write = d.in("W", 1);
            Signal keep = d.in("NW", 1);
            Signal clk = d.in("CLK", 1);
            d.column();
            Signal q = d.later(1);
            Signal taken = d.gate(nand, write, value);
            Signal held = d.gate(nand, keep, q);
            d.column();
            Signal next = d.gate(nand, taken, held);
            d.column();
            d.drive(q, d.gate(dff, next, clk));
            d.column();
            d.out("Q", q);
        });
        if (compact) {
            registersBySlices();
            return;
        }
        sheet("REG32", d -> {
            Signal value = d.in("D", W);
            Signal write = d.in("WE", 1);
            Signal clk = d.in("CLK", 1);
            Signal keep = d.gate(not, write);
            d.column();
            Signal[] in = d.split(value);
            d.column();
            Signal[] q = bits(W, i -> d.chip("REGBIT", "D", in[i], "W", write, "NW", keep, "CLK", clk).get("Q"));
            d.column();
            d.out("Q", d.join(q));
        });
        registerGroup("RF4Z", true);
        registerGroup("RF4", false);
        registerFile("RF16Z", "RF4Z", "RF4");
        registerFile("RF16", "RF4", "RF4");
        sheet("RF32", d -> {
            Signal value = d.in("D", W);
            Signal write = d.in("WE", 1);
            Signal clk = d.in("CLK", 1);
            Signal[] addresses = {d.in("W", 5), d.in("RA", 5), d.in("RB", 5)};
            d.column();
            Signal[][] bit = {d.split(addresses[0]), d.split(addresses[1]), d.split(addresses[2])};
            d.column();
            Signal[] low = bits(3, k -> d.join(bit[k][0], bit[k][1], bit[k][2], bit[k][3]));
            Signal upper = d.gate(and, write, bit[0][4]);
            Signal lower = d.gate(and, write, d.gate(not, bit[0][4]));
            d.column();
            Map<String, Signal> first = d.chip("RF16Z", "D", value, "WE", lower, "CLK", clk, "W", low[0],
                    "RA", low[1], "RB", low[2]);
            Map<String, Signal> second = d.chip("RF16", "D", value, "WE", upper, "CLK", clk, "W", low[0],
                    "RA", low[1], "RB", low[2]);
            d.column();
            d.out("QA", mux(d, bit[1][4], second.get("QA"), first.get("QA")));
            d.out("QB", mux(d, bit[2][4], second.get("QB"), first.get("QB")));
        });
    }

    /**
     * Le banc en tranches de bits : RSLICE est le bit n des 31 registres et ses deux lectures 32 vers 1 ;
     * RF32 en pose 32 et ne garde que le décodeur d'écriture.
     */
    private void registersBySlices() {
        sheet("READ32", d -> {
            Signal x = d.in("X", W);
            Signal s = d.in("S", 5);
            d.column();
            Signal[] no = d.slice(d.gates(not, 5, List.of(), s), "4, 3, 2, 1, 0");
            Signal[] select = d.slice(s, "4, 3, 2, 1, 0");
            Signal value = x;
            for (int stage = 0; stage < 5; stage++) {
                int half = W >> stage + 1;
                d.column();
                Signal[] two = d.slice(value, halves(half));
                value = half == 1 ? d.chip("MUXB", "S", select[stage], "NS", no[stage], "A", two[0], "B", two[1])
                        .get("Y") : muxBits(d, half, select[stage], no[stage], two[0], two[1]);
            }
            d.column();
            d.out("Y", value);
        });
        sheet("RSLICE", d -> {
            Signal value = d.in("D", 1);
            Signal write = d.in("W", W - 1);
            Signal keep = d.in("NW", W - 1);
            Signal clk = d.in("CLK", 1);
            Signal readA = d.in("RA", 5);
            Signal readB = d.in("RB", 5);
            d.column();
            Signal q = d.chips("REGBIT", new Repeat(W - 1, List.of("D", "CLK")), "D", value, "W", write, "NW", keep,
                    "CLK", clk).get("Q");
            d.column();
            Signal all = d.assemble(W, "31:1, 0", q, d.constant(1, 0));
            d.column();
            d.out("QA", d.chip("READ32", "X", all, "S", readA).get("Y"));
            d.out("QB", d.chip("READ32", "X", all, "S", readB).get("Y"));
        });
        sheet("RF32", d -> {
            Signal value = d.in("D", W);
            Signal write = d.in("WE", 1);
            Signal clk = d.in("CLK", 1);
            Signal address = d.in("W", 5);
            Signal readA = d.in("RA", 5);
            Signal readB = d.in("RB", 5);
            d.column();
            Signal[] bit = d.slice(address, "0, 1, 2, 3, 4");
            Signal[] no = d.slice(d.gates(not, 5, List.of(), address), "0, 1, 2, 3, 4");
            // Décodeur 5 vers 32 par doublements : E(i) = WE et « W = i ».
            Signal enables = write;
            for (int stage = 0; stage < 5; stage++) {
                int n = 1 << stage;
                d.column();
                Signal high = n == 1 ? d.gate(and, enables, bit[stage])
                        : d.gates(and, n, List.of("2"), enables, bit[stage]);
                Signal low = n == 1 ? d.gate(and, enables, no[stage])
                        : d.gates(and, n, List.of("2"), enables, no[stage]);
                enables = d.assemble(2 * n, halves(n), high, low);
            }
            d.column();
            Signal written = d.slice(enables, "31:1")[0];
            Signal kept = d.gates(not, W - 1, List.of(), written);
            d.column();
            Map<String, Signal> slices = d.chips("RSLICE", new Repeat(W, List.of("W", "NW", "CLK", "RA", "RB")),
                    "D", value, "W", written, "NW", kept, "CLK", clk, "RA", readA, "RB", readB);
            d.column();
            d.out("QA", slices.get("QA"));
            d.out("QB", slices.get("QB"));
        });
    }

    /** Les deux moitiés d'un bus de 2n bits, la haute d'abord : « 31:16, 15:0 », « 1, 0 ». */
    private static String halves(int n) {
        return n == 1 ? "1, 0" : 2 * n - 1 + ":" + n + ", " + (n - 1) + ":0";
    }

    /** Quatre registres, leur décodeur d'écriture et deux lectures ; le premier peut être x0, câblé à 0. */
    private void registerGroup(String name, boolean withZero) {
        sheet(name, d -> {
            Signal value = d.in("D", W);
            Signal write = d.in("WE", 1);
            Signal clk = d.in("CLK", 1);
            Signal[] addresses = {d.in("W", 2), d.in("RA", 2), d.in("RB", 2)};
            d.column();
            Signal[][] bit = {d.split(addresses[0]), d.split(addresses[1]), d.split(addresses[2])};
            d.column();
            Signal[] no = {d.gate(not, bit[0][0]), d.gate(not, bit[0][1])};
            Signal[] q = new Signal[4];
            for (int r = withZero ? 1 : 0; r < 4; r++) {
                Signal select = all(d, write, (r & 1) != 0 ? bit[0][0] : no[0], (r & 2) != 0 ? bit[0][1] : no[1]);
                q[r] = d.chip("REG32", "D", value, "WE", select, "CLK", clk).get("Q");
            }
            if (withZero) {
                q[0] = d.constant(W, 0);
            }
            d.column();
            for (int port = 1; port <= 2; port++) {
                Signal low = mux(d, bit[port][0], q[1], q[0]);
                Signal high = mux(d, bit[port][0], q[3], q[2]);
                d.out(port == 1 ? "QA" : "QB", mux(d, bit[port][1], high, low));
            }
        });
    }

    /** Quatre groupes de quatre : bits 2 et 3 des adresses. */
    private void registerFile(String name, String first, String other) {
        sheet(name, d -> {
            Signal value = d.in("D", W);
            Signal write = d.in("WE", 1);
            Signal clk = d.in("CLK", 1);
            Signal[] addresses = {d.in("W", 4), d.in("RA", 4), d.in("RB", 4)};
            d.column();
            Signal[][] bit = {d.split(addresses[0]), d.split(addresses[1]), d.split(addresses[2])};
            d.column();
            Signal[] low = bits(3, k -> d.join(bit[k][0], bit[k][1]));
            Signal[] no = {d.gate(not, bit[0][2]), d.gate(not, bit[0][3])};
            d.column();
            List<Map<String, Signal>> groups = new ArrayList<>();
            for (int g = 0; g < 4; g++) {
                Signal select = all(d, write, (g & 1) != 0 ? bit[0][2] : no[0], (g & 2) != 0 ? bit[0][3] : no[1]);
                groups.add(d.chip(g == 0 ? first : other, "D", value, "WE", select, "CLK", clk, "W", low[0],
                        "RA", low[1], "RB", low[2]));
            }
            d.column();
            for (int port = 1; port <= 2; port++) {
                String q = port == 1 ? "QA" : "QB";
                Signal lower = mux(d, bit[port][2], groups.get(1).get(q), groups.get(0).get(q));
                Signal upper = mux(d, bit[port][2], groups.get(3).get(q), groups.get(2).get(q));
                d.out(q, mux(d, bit[port][3], upper, lower));
            }
        });
    }

    // ---- Décodage --------------------------------------------------------------------

    private static final String[] OPCODES = {"LUI", "AUIPC", "JAL", "JALR", "BRANCH", "LOAD", "STORE", "OPIMM",
        "OP", "SYSTEM"};
    private static final int[] OPCODE_VALUES = {0b0110111, 0b0010111, 0b1101111, 0b1100111, 0b1100011, 0b0000011,
        0b0100011, 0b0010011, 0b0110011, 0b1110011};

    private void decode() {
        sheet("OPDEC", d -> {
            Signal instr = d.in("I", W);
            d.column();
            Signal[] in = d.split(instr);
            d.column();
            Signal[] no = bits(7, i -> d.gate(not, in[i]));
            d.column();
            for (int k = 0; k < OPCODES.length; k++) {
                int value = OPCODE_VALUES[k];
                d.out(OPCODES[k], all(d, bits(7, i -> (value >> i & 1) != 0 ? in[i] : no[i])));
                if (k == 4) {
                    d.column();
                }
            }
        });
        sheet("F3DEC", d -> {
            Signal instr = d.in("I", W);
            d.column();
            Signal[] in = d.split(instr);
            d.column();
            Signal[] no = bits(3, i -> d.gate(not, in[12 + i]));
            d.column();
            for (int value = 0; value < 8; value++) {
                int v = value;
                d.out("F" + value, all(d, bits(3, i -> (v >> i & 1) != 0 ? in[12 + i] : no[i])));
            }
        });
    }

    // ---- Immédiats : câblage et les multiplexeurs qui les consomment ------------------

    private void immediates() {
        sheet("IMMGEN", d -> {
            Signal instr = d.in("I", W);
            Signal rs2 = d.in("RS2", W);
            Signal useRs2 = d.in("USERS2", 1);
            Signal storing = d.in("STORE", 1);
            Signal jal = d.in("JAL", 1);
            Signal auipc = d.in("AUIPC", 1);
            d.column();
            if (compact) {
                Signal[] f = d.slice(instr, "31, 30:25, 24:21, 20, 19:12, 11:8, 7, 31:12");
                Signal sign = f[0];
                Signal zero = d.constant(1, 0);
                d.column();
                String short12 = "31:11×1, 10:5, 4:1, 0";
                Signal immI = d.assemble(W, short12, sign, f[1], f[2], f[3]);
                Signal immS = d.assemble(W, short12, sign, f[1], f[5], f[6]);
                Signal immB = d.assemble(W, "31:12×1, 11, 10:5, 4:1, 0", sign, f[6], f[1], f[5], zero);
                Signal immU = d.assemble(W, "31:12, 11:0×1", f[7], zero);
                Signal immJ = d.assemble(W, "31:20×1, 19:12, 11, 10:5, 4:1, 0", sign, f[4], f[3], f[1], f[2], zero);
                d.column();
                d.out("OPERAND", mux(d, useRs2, rs2, immI));
                d.out("ADDRIMM", mux(d, storing, immS, immI));
                d.out("PCIMM", mux(d, jal, immJ, mux(d, auipc, immU, immB)));
                return;
            }
            Signal[] in = d.split(instr);
            Signal zero = d.constant(1, 0);
            Signal sign = in[31];
            d.column();
            Signal immI = d.join(bits(W, i -> i < 11 ? in[20 + i] : sign));
            Signal immS = d.join(bits(W, i -> i < 5 ? in[7 + i] : i < 11 ? in[20 + i] : sign));
            Signal immB = d.join(bits(W, i -> i == 0 ? zero : i < 5 ? in[7 + i] : i < 11 ? in[20 + i]
                    : i == 11 ? in[7] : sign));
            d.column();
            Signal immU = d.join(bits(W, i -> i < 12 ? zero : in[i]));
            Signal immJ = d.join(bits(W, i -> i == 0 ? zero : i < 11 ? in[20 + i] : i == 11 ? in[20]
                    : i < 20 ? in[i] : sign));
            d.column();
            d.out("OPERAND", mux(d, useRs2, rs2, immI));
            d.out("ADDRIMM", mux(d, storing, immS, immI));
            d.out("PCIMM", mux(d, jal, immJ, mux(d, auipc, immU, immB)));
        });
    }

    // ---- Branchements et comparaisons ------------------------------------------------

    private void branch() {
        sheet("ANY32", d -> {
            Signal a = d.in("A", W);
            d.column();
            if (compact) {
                Signal value = a;
                for (int half = W / 2; half >= 1; half /= 2) {
                    Signal[] two = d.slice(value, halves(half));
                    d.column();
                    value = half == 1 ? d.gate(or, two[0], two[1]) : d.gates(or, half, List.of(), two[0], two[1]);
                }
                d.out("Y", value);
                return;
            }
            Signal[] as = d.split(a);
            d.column();
            d.out("Y", any(d, as));
        });
        sheet("BRANCH", d -> {
            Signal a = d.in("A", W);
            Signal operand = d.in("B", W);
            Signal sum = d.in("SUM", W);
            Signal carry = d.in("CARRY", 1);
            Signal isBranch = d.in("BRANCH", 1);
            Signal[] f3 = bits(8, i -> i == 2 || i == 3 ? null : d.in("F" + i, 1));
            d.column();
            Signal differ = d.chip("XOR32", "A", a, "B", operand).get("Y");
            Signal equal = d.gate(not, d.chip("ANY32", "A", differ).get("Y"));
            d.column();
            Signal a31 = topBit(d, a);
            Signal b31 = topBit(d, operand);
            Signal sum31 = topBit(d, sum);
            d.column();
            Signal signs = d.gate(xor, a31, b31);
            Signal less = d.gate(nand, d.gate(nand, signs, a31), d.gate(nand, d.gate(not, signs), sum31));
            Signal below = d.gate(not, carry);
            d.column();
            Signal condition = any(d, d.gate(and, f3[0], equal), d.gate(and, f3[1], d.gate(not, equal)),
                    d.gate(and, f3[4], less), d.gate(and, f3[5], d.gate(not, less)), d.gate(and, f3[6], below),
                    d.gate(and, f3[7], d.gate(not, below)));
            d.column();
            d.out("TAKEN", d.gate(and, isBranch, condition));
            d.out("LESS", less);
            d.out("BELOW", below);
        });
    }

    private Signal topBit(SheetBuilder d, Signal word) {
        return compact ? d.slice(word, "31")[0] : d.split(word)[31];
    }

    // ---- Alignement des accès mémoire ------------------------------------------------

    private void memory() {
        sheet("LOADALGN", d -> {
            Signal data = d.in("RDATA", W);
            Signal a0 = d.in("A0", 1);
            Signal a1 = d.in("A1", 1);
            Signal f12 = d.in("F12", 1);
            Signal f13 = d.in("F13", 1);
            Signal f14 = d.in("F14", 1);
            d.column();
            Signal zero = d.constant(1, 0);
            Signal[] r = d.split(data);
            Signal half = mux(d, a1, d.join(bits(W, i -> i < 16 ? r[i + 16] : zero)), data);
            d.column();
            Signal[] h = d.split(half);
            Signal lane = mux(d, a0, d.join(bits(W, i -> i < 24 ? h[i + 8] : zero)), half);
            d.column();
            Signal[] l = d.split(lane);
            Signal isByte = d.gate(and, d.gate(not, f12), d.gate(not, f13));
            Signal isHalf = d.gate(and, f12, d.gate(not, f13));
            Signal signed = d.gate(not, f14);
            Signal byteSign = d.gate(and, signed, l[7]);
            Signal halfSign = d.gate(and, signed, l[15]);
            Signal notByte = d.gate(not, isByte);
            Signal notHalf = d.gate(not, isHalf);
            d.column();
            Signal[] loaded = new Signal[W];
            for (int i = 0; i < W; i++) {
                if (i < 8) {
                    loaded[i] = l[i];
                    continue;
                }
                Signal wide = l[i];
                if (i >= 16) {
                    wide = d.chip("MUXB", "S", isHalf, "NS", notHalf, "A", halfSign, "B", l[i]).get("Y");
                }
                loaded[i] = d.chip("MUXB", "S", isByte, "NS", notByte, "A", byteSign, "B", wide).get("Y");
                if (i == 19) {
                    d.column();
                }
            }
            d.column();
            d.out("Y", d.join(loaded));
        });
        sheet("STORALGN", d -> {
            Signal b = d.in("B", W);
            Signal a0 = d.in("A0", 1);
            Signal a1 = d.in("A1", 1);
            Signal f12 = d.in("F12", 1);
            Signal f13 = d.in("F13", 1);
            d.column();
            Signal zero = d.constant(1, 0);
            Signal[] bs = d.split(b);
            Signal byHalf = mux(d, a1, d.join(bits(W, i -> i >= 16 ? bs[i - 16] : zero)), b);
            d.column();
            Signal[] h = d.split(byHalf);
            d.out("WDATA", mux(d, a0, d.join(bits(W, i -> i >= 8 ? h[i - 8] : zero)), byHalf));
            d.column();
            Signal[] sameByte = {d.gate(not, a0), a0};
            Signal[] sameHalf = {d.gate(not, a1), a1};
            d.column();
            d.out("BE", d.join(bits(4, i -> d.gate(or, f13,
                    d.gate(and, sameHalf[i / 2], d.gate(or, f12, sameByte[i % 2]))))));
        });
    }

    // ---- Valeur écrite dans les registres --------------------------------------------

    private void writeBack() {
        sheet("WRVAL", d -> {
            Signal instr = d.in("I", W);
            Signal lui = d.in("LUI", 1);
            Signal auipc = d.in("AUIPC", 1);
            Signal pcSum = d.in("PCSUM", W);
            Signal jal = d.in("JAL", 1);
            Signal jalr = d.in("JALR", 1);
            Signal link = d.in("LINK", W);
            Signal load = d.in("LOAD", 1);
            Signal loaded = d.in("LOADED", W);
            Signal opImm = d.in("OPIMM", 1);
            Signal op = d.in("OP", 1);
            Signal alu = d.in("ALU", W);
            d.column();
            Signal[] in = d.split(instr);
            Signal zero = d.constant(1, 0);
            Signal immU = d.join(bits(W, i -> i < 12 ? zero : in[i]));
            Signal linking = d.gate(or, jal, jalr);
            Signal computing = d.gate(or, op, opImm);
            d.column();
            Signal upper = d.chip("ANDB32", "A", immU, "B", lui).get("Y");
            Signal relative = d.chip("ANDB32", "A", pcSum, "B", auipc).get("Y");
            Signal linked = d.chip("ANDB32", "A", link, "B", linking).get("Y");
            Signal read = d.chip("ANDB32", "A", loaded, "B", load).get("Y");
            Signal computed = d.chip("ANDB32", "A", alu, "B", computing).get("Y");
            d.column();
            Signal first = d.chip("OR32", "A", upper, "B", relative).get("Y");
            Signal second = d.chip("OR32", "A", linked, "B", read).get("Y");
            d.column();
            Signal both = d.chip("OR32", "A", first, "B", second).get("Y");
            d.column();
            d.out("Y", d.chip("OR32", "A", both, "B", computed).get("Y"));
            d.out("WRITES", any(d, lui, auipc, linking, load, computing));
        });
    }

    // ---- Compteur ordinal ------------------------------------------------------------

    private void programCounter() {
        sheet("PCREG", d -> {
            Signal next = d.in("D", W);
            Signal run = d.in("RUN", 1);
            Signal clk = d.in("CLK", 1);
            d.column();
            Signal[] in = d.split(next);
            d.column();
            Signal[] held = bits(W, i -> d.gate(and, in[i], run));
            d.column();
            Signal[] q = bits(W, i -> d.gate(dff, held[i], clk));
            d.column();
            d.out("Q", d.join(q));
        });
    }

    // ---- Sommet ----------------------------------------------------------------------

    /** Décodage propre à l'UAL, ses opérateurs et le choix du résultat. */
    private Map<String, Signal> alu(SheetBuilder d, Signal a, Signal operand, Signal instr,
                                    Map<String, Signal> op, Map<String, Signal> f3) {
        d.column();
        Signal[] f = compact ? d.slice(instr, "14, 13, 12, 30") : null;
        Signal[] in = compact ? null : d.split(instr);
        Signal in12 = compact ? f[2] : in[12];
        Signal in13 = compact ? f[1] : in[13];
        Signal in14 = compact ? f[0] : in[14];
        Signal in30 = compact ? f[3] : in[30];
        Signal zero = d.constant(1, 0);
        Signal compare = d.gate(or, f3.get("F2"), f3.get("F3"));
        Signal subtract = any(d, all(d, op.get("OP"), in30, f3.get("F0")), op.get("BRANCH"),
                all(d, d.gate(or, op.get("OP"), op.get("OPIMM")), compare));
        Signal inverted = d.chip("XORB32", "A", operand, "B", subtract).get("Y");
        Map<String, Signal> sum = d.chip("ADD32", "A", a, "B", inverted, "CI", subtract);
        Map<String, Signal> branch = d.chip("BRANCH", "A", a, "B", operand, "SUM", sum.get("S"),
                "CARRY", sum.get("CO"), "BRANCH", op.get("BRANCH"), "F0", f3.get("F0"), "F1", f3.get("F1"),
                "F4", f3.get("F4"), "F5", f3.get("F5"), "F6", f3.get("F6"), "F7", f3.get("F7"));
        d.column();
        Signal amount;
        Signal a31 = topBit(d, a);
        if (compact) {
            amount = d.slice(operand, "4:0")[0];
        } else {
            Signal[] operandBits = d.split(operand);
            amount = d.join(bits(5, i -> operandBits[i]));
        }
        Signal left = d.gate(not, in14);
        Signal fill = all(d, in30, a31, in14);
        Signal shifted = d.chip("SHIFTER", "A", a, "N", amount, "LEFT", left, "FILL", fill).get("Y");
        Signal less;
        Signal below;
        if (compact) {
            less = d.assemble(W, "31:1×1, 0", zero, branch.get("LESS"));
            below = d.assemble(W, "31:1×1, 0", zero, branch.get("BELOW"));
        } else {
            less = d.join(bits(W, i -> i == 0 ? branch.get("LESS") : zero));
            below = d.join(bits(W, i -> i == 0 ? branch.get("BELOW") : zero));
        }
        d.column();
        Signal exclusive = d.chip("XOR32", "A", a, "B", operand).get("Y");
        Signal either = d.chip("OR32", "A", a, "B", operand).get("Y");
        Signal both = d.chip("AND32", "A", a, "B", operand).get("Y");
        Signal result = d.chip("MUX8W", "S0", in12, "S1", in13, "S2", in14, "I0", sum.get("S"), "I1", shifted,
                "I2", less, "I3", below, "I4", exclusive, "I5", shifted, "I6", either, "I7", both).get("Y");
        return Map.of("R", result, "SUM", sum.get("S"), "TAKEN", branch.get("TAKEN"));
    }

    /** L'UAL seule, sur sa feuille : ce que le sommet en dessine, pour la comparer d'un dessin à l'autre. */
    static LogicDesign aluBlock(boolean compact) {
        LogicDesign cpu = compact ? buildCompact() : build();
        CpuDesign drawing = new CpuDesign(compact);
        drawing.chips.addAll(cpu.chips());
        SheetBuilder d = new SheetBuilder("ALU", drawing.chips, drawing.models());
        Signal a = d.in("A", W);
        Signal b = d.in("B", W);
        Signal instr = d.in("I", W);
        Map<String, Signal> op = new java.util.LinkedHashMap<>();
        for (String name : new String[] {"OP", "OPIMM", "BRANCH"}) {
            op.put(name, d.in(name, 1));
        }
        Map<String, Signal> f3 = new java.util.LinkedHashMap<>();
        for (int i = 0; i < 8; i++) {
            f3.put("F" + i, d.in("F" + i, 1));
        }
        Map<String, Signal> computed = drawing.alu(d, a, b, instr, op, f3);
        d.column();
        d.out("R", computed.get("R"));
        d.out("SUM", computed.get("SUM"));
        d.out("TAKEN", computed.get("TAKEN"));
        return new LogicDesign(d.build(), cpu.chips(), cpu.gateModels(), Map.of());
    }

    private LogicSheet top() {
        SheetBuilder d = new SheetBuilder("rv32i", chips, models());
        Signal clk = d.in("clk", 1);
        Signal reset = d.in("reset", 1);
        Signal instr = d.in("imem_data", W);
        Signal rdata = d.in("dmem_rdata", W);
        d.column();
        Signal[] in = d.split(instr);
        Signal running = d.gate(not, reset);
        Signal zero = d.constant(1, 0);
        Signal rs1 = d.join(bits(5, i -> in[15 + i]));
        Signal rs2 = d.join(bits(5, i -> in[20 + i]));
        Signal rd = d.join(bits(5, i -> in[7 + i]));
        d.column();
        Map<String, Signal> op = d.chip("OPDEC", "I", instr);
        Map<String, Signal> f3 = d.chip("F3DEC", "I", instr);
        Signal storing = op.get("STORE");

        d.column();
        Signal value = d.later(W);
        Signal writes = d.later(1);
        if (compact) { // les retours du bout de la feuille : des étiquettes plutôt que de longs fils
            d.label(value, "wrdata");
            d.label(writes, "writes");
        }
        Map<String, Signal> registers = d.chip("RF32", "D", value, "WE", d.gate(and, writes, running), "CLK", clk,
                "W", rd, "RA", rs1, "RB", rs2);
        Signal a = registers.get("QA");
        Signal b = registers.get("QB");
        Map<String, Signal> imm = d.chip("IMMGEN", "I", instr, "RS2", b,
                "USERS2", d.gate(or, op.get("OP"), op.get("BRANCH")), "STORE", storing, "JAL", op.get("JAL"),
                "AUIPC", d.gate(buffer, op.get("AUIPC")));

        Signal operand = imm.get("OPERAND");
        Map<String, Signal> computed = alu(d, a, operand, instr, op, f3);
        Map<String, Signal> sum = Map.of("S", computed.get("SUM"));
        Map<String, Signal> branch = Map.of("TAKEN", computed.get("TAKEN"));
        Signal alu = computed.get("R");

        // Adresses et saut
        d.column();
        Signal pc = d.later(W);
        if (compact) {
            d.label(pc, "pc");
        }
        Signal agu = d.chip("ADD32", "A", a, "B", imm.get("ADDRIMM"), "CI", zero).get("S");
        Signal pcSum = d.chip("ADD32", "A", pc, "B", imm.get("PCIMM"), "CI", zero).get("S");
        Signal link = d.chip("ADD32", "A", pc, "B", d.constant(W, 4), "CI", zero).get("S");
        Signal jump = d.gate(and, running, any(d, op.get("JAL"), op.get("JALR"), branch.get("TAKEN")));
        d.column();
        Signal[] address = d.split(agu);
        Signal even = d.join(bits(W, i -> i == 0 ? zero : address[i]));
        Signal target = mux(d, op.get("JALR"), even, pcSum);
        Signal next = mux(d, jump, target, link);
        d.drive(pc, d.chip("PCREG", "D", next, "RUN", running, "CLK", clk).get("Q"));

        // Mémoire et écriture
        d.column();
        Signal loaded = d.chip("LOADALGN", "RDATA", rdata, "A0", address[0], "A1", address[1], "F12", in[12],
                "F13", in[13], "F14", in[14]).get("Y");
        Map<String, Signal> stored = d.chip("STORALGN", "B", b,
                "A0", d.gate(buffer, address[0]), "A1", d.gate(buffer, address[1]), "F12", in[12],
                "F13", in[13]);
        Map<String, Signal> written = d.chip("WRVAL", "I", instr, "LUI", op.get("LUI"), "AUIPC", op.get("AUIPC"),
                "PCSUM", pcSum, "JAL", op.get("JAL"), "JALR", op.get("JALR"), "LINK", link, "LOAD", op.get("LOAD"),
                "LOADED", loaded, "OPIMM", op.get("OPIMM"), "OP", op.get("OP"), "ALU", alu);
        d.drive(value, written.get("Y"));
        d.drive(writes, written.get("WRITES"));

        d.column();
        d.out("imem_addr", pc);
        d.out("dmem_addr", d.join(bits(W, i -> i < 2 ? zero : address[i])));
        d.out("dmem_wdata", stored.get("WDATA"));
        d.out("dmem_be", stored.get("BE"));
        d.out("dmem_we", d.gate(and, storing, running));
        d.out("debug_retire", d.gate(buffer, running));
        d.out("debug_rd", d.join(bits(5, i -> d.gate(and, in[7 + i], writes))));
        d.out("debug_data", value);
        d.out("debug_halt", op.get("SYSTEM"));
        return d.build();
    }
}
