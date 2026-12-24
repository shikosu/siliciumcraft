package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;

import eu.teovidal.siliciumcraft.sim.logic.Gate;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logic.LogicCircuit;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.NetlistCompiler;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.Wire;

/**
 * Un processeur RV32I complet en portes, pour éprouver le banc : monocycle par défaut, à deux cycles ou à
 * pipeline de deux étages, avec des défauts au choix.
 */
final class CpuBuilder {

    /** Variantes correctes et défauts. */
    enum Option {
        /** Deux cycles par instruction ; l'écriture mémoire se fait dans le premier. */
        TWO_CYCLES,
        /** Étage de lecture de l'instruction, puis étage d'exécution ; un saut pris coûte un cycle. */
        PIPELINE,
        SRA_AS_SRL,
        WRITABLE_X0,
        LB_WITHOUT_SIGN,
        LH_WITHOUT_SIGN,
        BLTU_SIGNED,
        SLTU_SIGNED,
        SB_WRONG_ENABLE,
        SB_WRONG_LANE,
        JALR_WITHOUT_MASK,
        AUIPC_WITHOUT_PC,
        NEVER_HALTS,
        FENCE_HALTS,
        NEVER_RETIRES,
        RESET_IGNORED,
        /** Avec TWO_CYCLES : l'écriture arrive le cycle qui suit la fin de l'instruction. */
        LATE_STORE,
        /** Le décodeur d'écriture des registres oublie x9, que rv32ui n'utilise jamais. */
        NO_X9,
        /** Une porte lente de plus sur le bit 0 des chargements. */
        SLOW_LOAD_GATE,
        CLOCK_THROUGH_GATE,
        LATCH,
        LOOP_THROUGH_ROM,
        WRITE_DATA_FROM_READ_DATA
    }

    static final long GATE_PS = 500;
    static final long SLOW_GATE_PS = 40_000;
    static final long SETUP_PS = 300;
    static final long CLOCK_TO_Q_PS = 800;

    private static final GateSpecs GATE = GateSpecs.combinational(GATE_PS, 1.0e-13, 1.0e-9, 100_000);
    private static final GateSpecs SLOW = GateSpecs.combinational(SLOW_GATE_PS, 1.0e-13, 1.0e-9, 100_000);
    private static final GateSpecs FLIP_FLOP = GateSpecs.clocked(SETUP_PS, CLOCK_TO_Q_PS, 2.0e-13, 2.0e-9, 100_000);

    private final Set<Option> options;
    private final LogicCircuit circuit = new LogicCircuit("cpu");
    private int count;
    private final Wire clk;
    private final Wire reset;
    private final Wire zero;
    private final Wire one;

    private CpuBuilder(Set<Option> options) {
        this.options = options;
        clk = circuit.addInput("clk");
        reset = circuit.addInput("reset");
        zero = circuit.addConstant("zero", Signal.LOW);
        one = circuit.addConstant("one", Signal.HIGH);
    }

    static Netlist build(Option... chosen) {
        Set<Option> options = chosen.length == 0 ? EnumSet.noneOf(Option.class)
                : EnumSet.copyOf(Arrays.asList(chosen));
        CpuBuilder builder = new CpuBuilder(options);
        builder.cpu();
        return NetlistCompiler.compile(builder.circuit);
    }

    private boolean has(Option option) {
        return options.contains(option);
    }

    // ---- Portes -----------------------------------------------------------------------

    private Wire wire() {
        return circuit.addWire("w" + count++);
    }

    private Wire gate(GateType type, GateSpecs specs, Wire... inputs) {
        Wire output = wire();
        circuit.addGate(new Gate("g" + count++, type, specs, output, inputs));
        return output;
    }

    private Wire not(Wire a) {
        return gate(GateType.NOT, GATE, a);
    }

    private Wire and(Wire a, Wire b) {
        return gate(GateType.AND, GATE, a, b);
    }

    private Wire or(Wire a, Wire b) {
        return gate(GateType.OR, GATE, a, b);
    }

    private Wire xor(Wire a, Wire b) {
        return gate(GateType.XOR, GATE, a, b);
    }

    /** Multiplexeur 2 vers 1 en trois NAND et un inverseur. */
    private Wire mux(Wire select, Wire ifOne, Wire ifZero) {
        return gate(GateType.NAND, GATE, gate(GateType.NAND, GATE, select, ifOne),
                gate(GateType.NAND, GATE, not(select), ifZero));
    }

    private Wire any(List<Wire> wires) {
        if (wires.size() == 1) {
            return wires.getFirst();
        }
        int half = wires.size() / 2;
        return or(any(wires.subList(0, half)), any(wires.subList(half, wires.size())));
    }

    private Wire all(Wire... wires) {
        Wire result = wires[0];
        for (int i = 1; i < wires.length; i++) {
            result = and(result, wires[i]);
        }
        return result;
    }

    // ---- Bus --------------------------------------------------------------------------

    private static Wire[] bus(int width, IntFunction<Wire> bit) {
        Wire[] wires = new Wire[width];
        Arrays.setAll(wires, bit);
        return wires;
    }

    private Wire[] word(IntFunction<Wire> bit) {
        return bus(32, bit);
    }

    private Wire[] muxWord(Wire select, Wire[] ifOne, Wire[] ifZero) {
        Wire notSelect = not(select);
        return word(i -> gate(GateType.NAND, GATE, gate(GateType.NAND, GATE, select, ifOne[i]),
                gate(GateType.NAND, GATE, notSelect, ifZero[i])));
    }

    private Wire q(Wire d) {
        Wire output = wire();
        flipFlop(output, d);
        return output;
    }

    private void flipFlop(Wire output, Wire d) {
        Wire clock = has(Option.CLOCK_THROUGH_GATE) ? gate(GateType.BUFFER, GATE, clk) : clk;
        circuit.addGate(new Gate("ff" + count++, GateType.D_FLIP_FLOP, FLIP_FLOP, output, d, clock));
    }

    private record Sum(Wire[] value, Wire carry) {
    }

    /** Additionneur à préfixes parallèles (Kogge-Stone). */
    private Sum add(Wire[] a, Wire[] b, Wire carryIn) {
        Wire[] propagate = word(i -> xor(a[i], b[i]));
        Wire[] generate = word(i -> and(a[i], b[i]));
        generate[0] = or(generate[0], and(propagate[0], carryIn));
        Wire[] p = propagate.clone();
        Wire[] g = generate.clone();
        for (int step = 1; step < 32; step *= 2) {
            Wire[] nextG = g.clone();
            Wire[] nextP = p.clone();
            for (int i = step; i < 32; i++) {
                nextG[i] = or(g[i], and(p[i], g[i - step]));
                nextP[i] = and(p[i], p[i - step]);
            }
            g = nextG;
            p = nextP;
        }
        Wire[] carries = g;
        return new Sum(word(i -> xor(propagate[i], i == 0 ? carryIn : carries[i - 1])), g[31]);
    }

    private Wire[] shiftRight(Wire[] value, Wire[] amount, Wire fill) {
        Wire[] current = value;
        for (int level = 0; level < 5; level++) {
            int by = 1 << level;
            Wire[] from = current;
            current = muxWord(amount[level], word(i -> i + by < 32 ? from[i + by] : fill), from);
        }
        return current;
    }

    private Wire[] shiftLeft(Wire[] value, Wire[] amount) {
        Wire[] current = value;
        for (int level = 0; level < 5; level++) {
            int by = 1 << level;
            Wire[] from = current;
            current = muxWord(amount[level], word(i -> i >= by ? from[i - by] : zero), from);
        }
        return current;
    }

    private Wire[] read(Wire[][] registers, Wire[] address, int first, int bits) {
        if (bits == 0) {
            return registers[first];
        }
        int half = 1 << bits - 1;
        return muxWord(address[bits - 1], read(registers, address, first + half, bits - 1),
                read(registers, address, first, bits - 1));
    }

    private Wire match(Wire[] bits, int value) {
        return all(bus(bits.length, i -> (value >> i & 1) != 0 ? bits[i] : not(bits[i])));
    }

    // ---- Le processeur ----------------------------------------------------------------

    private void cpu() {
        Wire[] imem = word(i -> circuit.addInput("imem_data[" + i + "]"));
        Wire[] rdata = word(i -> circuit.addInput("dmem_rdata[" + i + "]"));
        Wire running = not(reset);
        Wire resetting = has(Option.RESET_IGNORED) ? zero : reset;

        // Ordonnancement : quand l'instruction agit-elle ?
        Wire[] pc = word(i -> wire());
        Wire[] ir = imem;
        Wire[] irPc = pc;
        Wire commit = running;
        Wire store = running;
        Wire valid = null;
        if (has(Option.TWO_CYCLES)) {
            Wire second = wire();
            flipFlop(second, and(not(second), not(reset)));
            commit = and(second, running);
            store = and(not(second), running);
        }
        if (has(Option.PIPELINE)) {
            ir = word(i -> wire());
            Wire[] fetchedPc = word(i -> wire());
            irPc = fetchedPc;
            valid = wire();
            commit = and(valid, running);
            store = commit;
        }

        Wire[] in = ir;
        Wire[] opcode = bus(7, i -> in[i]);
        Wire lui = match(opcode, 0b0110111);
        Wire auipc = match(opcode, 0b0010111);
        Wire jal = match(opcode, 0b1101111);
        Wire jalr = match(opcode, 0b1100111);
        Wire branch = match(opcode, 0b1100011);
        Wire load = match(opcode, 0b0000011);
        Wire storing = match(opcode, 0b0100011);
        Wire opImm = match(opcode, 0b0010011);
        Wire op = match(opcode, 0b0110011);
        Wire fence = match(opcode, 0b0001111);
        Wire system = match(opcode, 0b1110011);

        Wire[] funct3 = bus(3, i -> in[12 + i]);
        Wire[] f3 = bus(8, value -> match(funct3, value));
        Wire sign = in[31];

        Wire[] immI = word(i -> i < 11 ? in[20 + i] : sign);
        Wire[] immS = word(i -> i < 5 ? in[7 + i] : i < 11 ? in[20 + i] : sign);
        Wire[] immB = word(i -> i == 0 ? zero : i < 5 ? in[7 + i] : i < 11 ? in[20 + i] : i == 11 ? in[7] : sign);
        Wire[] immU = word(i -> i < 12 ? zero : in[i]);
        Wire[] immJ = word(i -> i == 0 ? zero : i < 11 ? in[20 + i] : i == 11 ? in[20] : i < 20 ? in[i] : sign);

        // Banc de registres
        Wire[] rs1 = bus(5, i -> in[15 + i]);
        Wire[] rs2 = bus(5, i -> in[20 + i]);
        Wire[] rd = bus(5, i -> in[7 + i]);
        Wire[][] registers = new Wire[32][];
        for (int r = 0; r < 32; r++) {
            registers[r] = r == 0 && !has(Option.WRITABLE_X0) ? word(i -> zero) : word(i -> wire());
        }
        Wire[] a = read(registers, rs1, 0, 5);
        Wire[] b = read(registers, rs2, 0, 5);

        // UAL
        Wire[] operand = muxWord(or(op, branch), b, immI);
        Wire compare = or(f3[2], f3[3]);
        Wire subtract = any(List.of(all(op, in[30], f3[0]), branch, all(or(op, opImm), compare)));
        Sum sum = add(a, word(i -> xor(operand[i], subtract)), subtract);
        Wire equal = not(any(Arrays.asList(word(i -> xor(a[i], operand[i])))));
        Wire below = not(sum.carry());
        Wire less = mux(xor(a[31], operand[31]), a[31], sum.value()[31]);
        Wire unsignedLess = has(Option.SLTU_SIGNED) ? less : below;
        Wire arithmetic = has(Option.SRA_AS_SRL) ? zero : in[30];
        Wire[] amount = bus(5, i -> operand[i]);
        Wire[][] results = {
            sum.value(),
            shiftLeft(a, amount),
            word(i -> i == 0 ? less : zero),
            word(i -> i == 0 ? unsignedLess : zero),
            word(i -> xor(a[i], operand[i])),
            shiftRight(a, amount, and(arithmetic, a[31])),
            word(i -> or(a[i], operand[i])),
            word(i -> and(a[i], operand[i])),
        };
        Wire[] alu = read(results, funct3, 0, 3);

        Wire branchBelow = has(Option.BLTU_SIGNED) ? less : below;
        Wire taken = and(branch, any(List.of(and(f3[0], equal), and(f3[1], not(equal)), and(f3[4], less),
                and(f3[5], not(less)), and(f3[6], branchBelow), and(f3[7], not(branchBelow)))));

        // Adresses
        Wire[] agu = add(a, muxWord(storing, immS, immI), zero).value();
        Wire[] pcOffset = muxWord(jal, immJ, muxWord(auipc, immU, immB));
        Wire[] execPc = irPc;
        Wire[] pcOffsetSum = add(execPc, pcOffset, zero).value();
        Wire[] four = word(i -> i == 2 ? one : zero);
        Wire[] link = add(execPc, four, zero).value();
        Wire jump = and(commit, any(List.of(jal, jalr, taken)));
        Wire[] target = muxWord(jalr,
                word(i -> i == 0 && !has(Option.JALR_WITHOUT_MASK) ? zero : agu[i]), pcOffsetSum);
        Wire notReset = not(resetting);

        if (has(Option.PIPELINE)) {
            Wire[] fetchNext = muxWord(jump, target, add(pc, four, zero).value());
            for (int i = 0; i < 32; i++) {
                flipFlop(pc[i], and(fetchNext[i], notReset));
                flipFlop(in[i], imem[i]);
                flipFlop(irPc[i], pc[i]);
            }
            flipFlop(valid, and(not(jump), running));
        } else {
            Wire[] next = muxWord(jump, target, link);
            Wire[] held = has(Option.TWO_CYCLES) ? muxWord(commit, next, pc) : next;
            for (int i = 0; i < 32; i++) {
                flipFlop(pc[i], and(held[i], notReset));
            }
        }

        // Chargements
        Wire[] half = muxWord(agu[1], word(i -> i < 16 ? rdata[i + 16] : zero), rdata);
        Wire[] lane = muxWord(agu[0], word(i -> i < 24 ? half[i + 8] : zero), half);
        Wire isByte = and(not(in[12]), not(in[13]));
        Wire isHalf = and(in[12], not(in[13]));
        Wire signed = not(in[14]);
        Wire byteSign = has(Option.LB_WITHOUT_SIGN) ? zero : and(signed, lane[7]);
        Wire halfSign = has(Option.LH_WITHOUT_SIGN) ? zero : and(signed, lane[15]);
        Wire[] loaded = word(i -> i < 8 ? lane[i]
                : mux(isByte, byteSign, i < 16 ? lane[i] : mux(isHalf, halfSign, lane[i])));
        if (has(Option.SLOW_LOAD_GATE)) {
            loaded[0] = gate(GateType.BUFFER, SLOW, loaded[0]);
        }

        // Écriture dans le registre
        Wire upper = lui;
        Wire pcRelative = has(Option.AUIPC_WITHOUT_PC) ? zero : auipc;
        Wire immediateOnly = has(Option.AUIPC_WITHOUT_PC) ? or(lui, auipc) : upper;
        Wire linking = or(jal, jalr);
        Wire computing = or(op, opImm);
        Wire[] value = word(i -> any(List.of(and(immediateOnly, immU[i]), and(pcRelative, pcOffsetSum[i]),
                and(linking, link[i]), and(load, loaded[i]), and(computing, alu[i]))));
        Wire writes = any(List.of(lui, auipc, jal, jalr, load, opImm, op));
        Wire enable = and(writes, commit);
        for (int r = has(Option.WRITABLE_X0) ? 0 : 1; r < 32; r++) {
            Wire select = and(match(rd, r), has(Option.NO_X9) && r == 9 ? zero : enable);
            Wire keep = not(select);
            for (int i = 0; i < 32; i++) {
                Wire output = registers[r][i];
                Wire next = gate(GateType.NAND, GATE, gate(GateType.NAND, GATE, select, value[i]),
                        gate(GateType.NAND, GATE, keep, output));
                // x0 devenu un vrai registre : nul au départ, sinon le défaut se verrait tout de suite.
                flipFlop(output, r == 0 ? and(next, notReset) : next);
            }
        }

        // Stockages
        Wire[] byHalf = muxWord(agu[1], word(i -> i >= 16 ? b[i - 16] : zero), b);
        Wire[] byByte = muxWord(agu[0], word(i -> i >= 8 ? byHalf[i - 8] : zero), byHalf);
        Wire[] written = has(Option.SB_WRONG_LANE) ? byHalf : byByte;
        Wire wholeWord = in[13];
        Wire sbHalf = has(Option.SB_WRONG_ENABLE) ? one : in[12];
        Wire[] be = bus(4, i -> {
            Wire sameHalf = i < 2 ? not(agu[1]) : agu[1];
            Wire sameByte = (i & 1) == 0 ? not(agu[0]) : agu[0];
            return or(wholeWord, and(sameHalf, or(sbHalf, sameByte)));
        });

        // Sorties
        Wire[] imemAddress = pc;
        if (has(Option.LOOP_THROUGH_ROM)) {
            imemAddress = word(i -> i == 2 ? xor(pc[i], imem[i]) : pc[i]);
        }
        Wire[] address = word(i -> i < 2 ? zero : agu[i]);
        Wire[] data = has(Option.WRITE_DATA_FROM_READ_DATA) ? word(i -> or(written[i], rdata[i])) : written;
        Wire[] enables = be;
        Wire writing = and(storing, store);
        if (has(Option.LATE_STORE)) { // tampon d'écriture d'un étage
            Wire pending = q(and(storing, commit));
            Wire[] held = address;
            address = muxWord(pending, word(i -> q(held[i])), held);
            Wire[] computed = data;
            data = word(i -> q(computed[i]));
            enables = bus(4, i -> mux(pending, q(be[i]), be[i]));
            writing = pending;
        }
        output("imem_addr", imemAddress);
        output("dmem_addr", address);
        output("dmem_wdata", data);
        output("dmem_be", enables);
        circuit.addOutput("dmem_we", writing);
        circuit.addOutput("debug_retire", has(Option.NEVER_RETIRES) ? zero : commit);
        output("debug_rd", bus(5, i -> and(rd[i], writes)));
        output("debug_data", value);
        Wire halts = has(Option.FENCE_HALTS) ? or(system, fence) : system;
        circuit.addOutput("debug_halt", has(Option.NEVER_HALTS) ? zero : halts);
        if (has(Option.LATCH)) {
            circuit.addGate(new Gate("latch", GateType.D_LATCH,
                    GateSpecs.clocked(SETUP_PS, CLOCK_TO_Q_PS, 0, 0, 10), wire(), pc[0], pc[1]));
        }
    }

    private void output(String name, Wire[] wires) {
        for (int i = 0; i < wires.length; i++) {
            circuit.addOutput(name + "[" + i + "]", wires[i]);
        }
    }
}
