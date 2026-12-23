package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.cpu.CpuBus;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.InstrClass;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Core;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;
import eu.teovidal.siliciumcraft.sim.logic.EventSimulator;
import eu.teovidal.siliciumcraft.sim.logic.Netlist;
import eu.teovidal.siliciumcraft.sim.logic.Signal;
import eu.teovidal.siliciumcraft.sim.logic.Wire;

/**
 * Un programme joué sur le processeur du joueur, porte par porte, et comparé instruction par instruction au
 * processeur de référence.
 *
 * <pre>
 *   cycle 0        mise sous tension : reset = 1, clk = 0
 *   cycles 1 à 3   reset maintenu
 *   cycle 4        reset relâché 1 ps après le front ; à partir d'ici, les sorties sont lues
 *
 *   un cycle :   front montant ─► … front descendant ─► … lecture des sorties │ front suivant
 * </pre>
 *
 * Les sorties sont lues juste avant le front suivant. Le cycle simulé vaut la période moins le t_setup des
 * bascules, que le simulateur ne vérifie pas : une donnée qui arrive après est bel et bien manquée.
 *
 * <p>Une écriture ({@code dmem_we = 1} en fin de cycle) entre dans une file ; chaque instruction de stockage
 * terminée consomme la plus ancienne.
 */
final class TestBench {

    /** Fronts montants avec reset à 1 : de quoi vider un pipeline. */
    static final int RESET_EDGES = 4;
    /** Cycles sans instruction terminée au-delà desquels le processeur est bloqué. */
    static final int MAX_CYCLES_PER_INSTRUCTION = 64;
    /** Écritures en avance sur leur instruction : la profondeur d'un pipeline. */
    static final int MAX_PENDING_STORES = 8;

    private static final long NEVER = Long.MAX_VALUE;
    private static final int ALL_BYTES = 0xF;

    /** Ports du circuit et horloge du banc, partagés par tous les tests. */
    static final class Rig {
        final Netlist netlist;
        final long periodPs;
        final long cyclePs;
        final long romAccessPs;
        final long ramAccessPs;
        final Bus imemAddr;
        final Bus dmemAddr;
        final Bus dmemWdata;
        final Bus dmemWe;
        final Bus dmemBe;
        final Bus retire;
        final Bus rd;
        final Bus data;
        final Bus halt;
        final String[] imemData = names(CpuPorts.IMEM_DATA);
        final String[] dmemRdata = names(CpuPorts.DMEM_RDATA);

        Rig(Netlist netlist, long periodPs, long setupPs, long romAccessPs, long ramAccessPs) {
            this.netlist = netlist;
            this.periodPs = periodPs;
            this.cyclePs = Math.max(2, periodPs - setupPs);
            this.romAccessPs = romAccessPs;
            this.ramAccessPs = ramAccessPs;
            imemAddr = Bus.of(netlist, CpuPorts.IMEM_ADDR, CpuPorts.WORD_BITS);
            dmemAddr = Bus.of(netlist, CpuPorts.DMEM_ADDR, CpuPorts.WORD_BITS);
            dmemWdata = Bus.of(netlist, CpuPorts.DMEM_WDATA, CpuPorts.WORD_BITS);
            dmemWe = Bus.of(netlist, CpuPorts.DMEM_WE, 1);
            dmemBe = Bus.of(netlist, CpuPorts.DMEM_BE, CpuPorts.BYTE_LANES);
            retire = Bus.of(netlist, CpuPorts.DEBUG_RETIRE, 1);
            rd = Bus.of(netlist, CpuPorts.DEBUG_RD, CpuPorts.REGISTER_BITS);
            data = Bus.of(netlist, CpuPorts.DEBUG_DATA, CpuPorts.WORD_BITS);
            halt = Bus.of(netlist, CpuPorts.DEBUG_HALT, 1);
        }

        private static String[] names(String port) {
            String[] names = new String[CpuPorts.WORD_BITS];
            Arrays.setAll(names, bit -> port + "[" + bit + "]");
            return names;
        }
    }

    /** Port de sortie : ses fils, poids faible d'abord. */
    record Bus(Wire[] wires) {

        static Bus of(Netlist netlist, String port, int width) {
            Wire[] wires = new Wire[width];
            for (var output : netlist.outputs()) {
                for (int bit = 0; bit < width; bit++) {
                    if (output.name().equals(width == 1 ? port : port + "[" + bit + "]")) {
                        wires[bit] = output.wire();
                    }
                }
            }
            return new Bus(wires);
        }

        /** @return les bits à 1 en poids faible, les bits X ou Z en poids fort */
        long read(EventSimulator simulator) {
            long word = 0;
            for (int bit = 0; bit < wires.length; bit++) {
                Signal signal = simulator.signal(wires[bit]);
                if (signal == Signal.HIGH) {
                    word |= 1L << bit;
                } else if (signal != Signal.LOW) {
                    word |= 1L << bit + 32;
                }
            }
            return word;
        }

        long lastChangePs(EventSimulator simulator) {
            long last = 0;
            for (Wire wire : wires) {
                last = Math.max(last, simulator.lastChangePs(wire));
            }
            return last;
        }
    }

    /** Mémoire vue par un des deux bus : sa donnée suit l'adresse après le temps d'accès. */
    private final class ReadPort {
        final Bus address;
        final String[] dataPorts;
        final long accessPs;
        /** Niveaux présentés au circuit ; {@code null} avant le premier. */
        final Signal[] driven = new Signal[CpuPorts.WORD_BITS];
        long seenPs = -1;
        long duePs = NEVER;

        ReadPort(Bus address, String[] dataPorts, long accessPs) {
            this.address = address;
            this.dataPorts = dataPorts;
            this.accessPs = accessPs;
        }

        void watch() {
            long changed = address.lastChangePs(simulator);
            if (changed > seenPs) {
                seenPs = changed;
                duePs = changed + accessPs;
            }
        }

        /** @return le mot visé, sans ses deux bits de poids faible ; −1 s'il n'est pas défini */
        int target() {
            long word = address.read(simulator);
            return word >>> 34 != 0 ? -1 : (int) word & ~3;
        }

        void serve() {
            if (duePs > simulator.timePs()) {
                return;
            }
            duePs = NEVER;
            long word = address.read(simulator);
            boolean known = word >>> 34 == 0; // les deux bits de poids faible ne comptent pas
            int value = known ? memory.peek((int) word & ~3) : 0;
            for (int bit = 0; bit < driven.length; bit++) {
                Signal level = known ? Signal.of((value >>> bit & 1) != 0) : Signal.X;
                if (level != driven[bit]) {
                    simulator.setInput(dataPorts[bit], level);
                    driven[bit] = level;
                }
            }
        }
    }

    private record Store(int address, int value, int byteEnable) {
    }

    /** Une instruction terminée, pour les statistiques. */
    private record Retired(InstrClass family, long cycles, InstrClass previous) {
    }

    private final Rig rig;
    private final String name;
    private final EventSimulator simulator;
    private final WordMemory memory;
    private final ReadPort rom;
    private final ReadPort ram;

    private final Rv32Core reference = new Rv32Core();
    private final WordMemory referenceMemory;
    private Store expectedStore;
    private final CpuBus referenceBus;

    private final Deque<Store> stores = new ArrayDeque<>();
    private final List<Retired> retired = new ArrayList<>();
    private int index;
    private InstrClass previousFamily;
    private long cycle;
    private long cycleStartPs;
    private long lastRetireCycle = RESET_EDGES - 1;
    /** 0 : début du cycle ; 1 : horloge haute ; 2 : horloge basse. */
    private int phase;
    private boolean passed;
    private CertificationReport.Failed failure;

    TestBench(Rig rig, String name, byte[] image) {
        this.rig = rig;
        this.name = name;
        this.simulator = new EventSimulator(rig.netlist);
        this.memory = new WordMemory(image);
        this.rom = new ReadPort(rig.imemAddr, rig.imemData, rig.romAccessPs);
        this.ram = new ReadPort(rig.dmemAddr, rig.dmemRdata, rig.ramAccessPs);
        this.referenceMemory = new WordMemory(image);
        this.referenceBus = new CpuBus() {
            @Override
            public int fetch(int address) {
                return referenceMemory.fetch(address);
            }

            @Override
            public int load(int address) {
                return referenceMemory.load(address);
            }

            @Override
            public void store(int address, int value, int byteEnable) {
                referenceMemory.store(address, value, byteEnable);
                expectedStore = new Store(address, value, byteEnable);
            }
        };
    }

    boolean passed() {
        return passed;
    }

    CertificationReport.Failed failure() {
        return failure;
    }

    double switchingEnergyJ() {
        return simulator.switchingEnergyJ();
    }

    long workCount() {
        return simulator.workCount();
    }

    /** Avance jusqu'à la fin du test, à une erreur, ou à l'épuisement du budget de calcul. */
    void run(long budget) {
        long limit = simulator.workCount() + budget;
        while (!passed && failure == null) {
            if (phase == 0) {
                startCycle();
                phase = 1;
            }
            if (phase == 1) {
                if (!advanceTo(cycleStartPs + rig.cyclePs / 2, limit)) {
                    return;
                }
                simulator.setInput(CpuPorts.CLK, Signal.LOW);
                phase = 2;
            }
            if (!advanceTo(cycleStartPs + rig.cyclePs, limit)) {
                return;
            }
            phase = 0;
            if (cycle >= RESET_EDGES) {
                sample();
            }
            cycle++;
        }
    }

    private void startCycle() {
        cycleStartPs = simulator.timePs();
        if (cycle == 0) {
            simulator.setInput(CpuPorts.CLK, Signal.LOW);
            simulator.setInput(CpuPorts.RESET, Signal.HIGH);
            return;
        }
        simulator.setInput(CpuPorts.CLK, Signal.HIGH);
        if (cycle == RESET_EDGES) {
            simulator.scheduleInput(CpuPorts.RESET, Signal.LOW, cycleStartPs + 1);
        }
    }

    /**
     * Simule jusqu'à cette date en servant les deux mémoires. Les pas ne dépassent pas un temps d'accès :
     * un changement d'adresse fait pendant un pas donne donc une donnée due après lui.
     *
     * @return faux si le budget est épuisé avant
     */
    private boolean advanceTo(long targetPs, long limit) {
        while (true) {
            long left = limit - simulator.workCount();
            if (left <= 0) {
                return false;
            }
            long stop = Math.min(Math.min(targetPs, simulator.timePs() + Math.min(rom.accessPs, ram.accessPs)),
                    Math.min(rom.duePs, ram.duePs));
            boolean late = simulator.runUntil(stop, (int) Math.min(left, Integer.MAX_VALUE)).late();
            rom.watch();
            ram.watch();
            if (late) {
                return false;
            }
            boolean served = Math.min(rom.duePs, ram.duePs) <= simulator.timePs();
            rom.serve();
            ram.serve();
            if (!served && simulator.timePs() >= targetPs) {
                return true;
            }
        }
    }

    // ---- Lecture des sorties ---------------------------------------------------------

    private void sample() {
        int pc = reference.pc();
        int word = referenceMemory.peek(pc);
        if (!captureStore(pc, word)) {
            return;
        }
        long retire = rig.retire.read(simulator);
        if (retire >>> 32 != 0) {
            fail(pc, word, Field.UNDEFINED, 1, 0);
        } else if (retire == 1) {
            retireInstruction(pc, word);
            lastRetireCycle = cycle;
        } else if (cycle - lastRetireCycle >= MAX_CYCLES_PER_INSTRUCTION) {
            // L'instruction prendrait au moins un cycle de plus que la limite.
            fail(pc, word, Field.STUCK, MAX_CYCLES_PER_INSTRUCTION, (int) (cycle - lastRetireCycle + 1));
        }
    }

    /** Applique à la mémoire l'écriture de ce cycle et la met en file. @return faux après un défaut */
    private boolean captureStore(int pc, int word) {
        long we = rig.dmemWe.read(simulator);
        if (we == 0) {
            return true;
        }
        if (we >>> 32 != 0) {
            return fail(pc, word, Field.UNDEFINED, 0, 0);
        }
        long be = rig.dmemBe.read(simulator);
        if (be >>> 32 != 0) {
            return fail(pc, word, Field.UNDEFINED, 0, 0);
        }
        int byteEnable = (int) be;
        if (byteEnable == 0) {
            return true; // rien n'est écrit
        }
        long address = rig.dmemAddr.read(simulator);
        long value = rig.dmemWdata.read(simulator);
        int mask = WordMemory.byteMask(byteEnable);
        if (address >>> 32 != 0 || ((int) (value >>> 32) & mask) != 0) {
            return fail(pc, word, Field.UNDEFINED, 0, 0);
        }
        int target = (int) address;
        if ((target & 3) != 0 || !WordMemory.contains(target)) {
            return fail(pc, word, Field.STORE_ADDRESS, target & ~3, target);
        }
        // La SRAM a besoin de son temps d'accès avant le front : adresse, donnée et validations stables.
        long latestPs = cycleStartPs + rig.periodPs - rig.ramAccessPs;
        if (rig.dmemAddr.lastChangePs(simulator) > latestPs) {
            return fail(pc, word, Field.STORE_ADDRESS, target, target);
        }
        if (rig.dmemWdata.lastChangePs(simulator) > latestPs) {
            return fail(pc, word, Field.STORE_DATA, (int) value, (int) value);
        }
        if (Math.max(rig.dmemWe.lastChangePs(simulator), rig.dmemBe.lastChangePs(simulator)) > latestPs) {
            return fail(pc, word, Field.STORE_ENABLE, byteEnable, byteEnable);
        }
        memory.store(target, (int) value, byteEnable);
        for (ReadPort port : List.of(rom, ram)) {
            if (port.target() == target) {
                port.duePs = simulator.timePs() + port.accessPs;
            }
        }
        stores.add(new Store(target, (int) value, byteEnable));
        if (stores.size() > MAX_PENDING_STORES) {
            return fail(pc, word, Field.STORE_ENABLE, 0, byteEnable);
        }
        return true;
    }

    private void retireInstruction(int pc, int word) {
        expectedStore = null;
        boolean halts = false;
        try {
            reference.step(referenceBus);
        } catch (CpuTrap trap) {
            if (trap.reason() != CpuTrap.Cause.ECALL && trap.reason() != CpuTrap.Cause.EBREAK) {
                throw new IllegalStateException("Programme de test impossible : " + name, trap);
            }
            halts = true;
        }
        if (!compare(pc, word, halts)) {
            return;
        }
        // Le premier écart entre deux instructions est le remplissage du pipeline : il n'est pas compté.
        InstrClass family = InstrClass.of(word, !halts && reference.pc() != pc + 4);
        if (previousFamily != null) {
            retired.add(new Retired(family, cycle - lastRetireCycle, previousFamily));
        } else {
            simulator.resetStatistics();
        }
        previousFamily = family;
        index++;
        if (halts) {
            if (stores.isEmpty()) {
                passed = true;
            } else {
                fail(pc, word, Field.STORE_ENABLE, 0, stores.peek().byteEnable());
            }
        }
    }

    private boolean compare(int pc, int word, boolean halts) {
        long halt = rig.halt.read(simulator);
        if (halt >>> 32 != 0) {
            return fail(pc, word, Field.UNDEFINED, halts ? 1 : 0, 0);
        }
        if ((halt == 1) != halts) {
            return fail(pc, word, Field.HALT, halts ? 1 : 0, (int) halt);
        }

        int expectedRd = halts ? 0 : switch (Rv32Encoding.opcode(word)) {
            case Rv32Encoding.BRANCH, Rv32Encoding.STORE, Rv32Encoding.MISC_MEM -> 0;
            default -> Rv32Encoding.rd(word);
        };
        long rd = rig.rd.read(simulator);
        if (rd >>> 32 != 0) {
            return fail(pc, word, Field.UNDEFINED, expectedRd, 0);
        }
        if ((int) rd != expectedRd) {
            return fail(pc, word, Field.RD, expectedRd, (int) rd);
        }
        if (expectedRd != 0) {
            int expected = reference.register(expectedRd);
            long actual = rig.data.read(simulator);
            if (actual >>> 32 != 0) {
                return fail(pc, word, Field.UNDEFINED, expected, 0);
            }
            if ((int) actual != expected) {
                return fail(pc, word, Field.VALUE, expected, (int) actual);
            }
        }
        return expectedStore == null || compareStore(pc, word, expectedStore);
    }

    private boolean compareStore(int pc, int word, Store expected) {
        Store actual = stores.poll();
        if (actual == null) {
            return fail(pc, word, Field.STORE_ENABLE, expected.byteEnable(), 0);
        }
        if (actual.address() != expected.address()) {
            return fail(pc, word, Field.STORE_ADDRESS, expected.address(), actual.address());
        }
        if (actual.byteEnable() != expected.byteEnable()) {
            return fail(pc, word, Field.STORE_ENABLE, expected.byteEnable(), actual.byteEnable());
        }
        int mask = WordMemory.byteMask(expected.byteEnable() & ALL_BYTES);
        if (((actual.value() ^ expected.value()) & mask) != 0) {
            return fail(pc, word, Field.STORE_DATA, expected.value() & mask, actual.value() & mask);
        }
        return true;
    }

    /** @return toujours faux, pour s'arrêter d'un {@code return} */
    private boolean fail(int pc, int word, Field field, int expected, int actual) {
        failure = new CertificationReport.Failed(name, index, pc, word, field, expected, actual);
        return false;
    }

    /** @return le défaut « trop de calcul » à l'endroit où le test en est */
    CertificationReport.Failed overworked(int limit) {
        int pc = reference.pc();
        return new CertificationReport.Failed(name, index, pc, referenceMemory.peek(pc), Field.STUCK, limit, limit);
    }

    /**
     * Ajoute les cycles de ce test aux totaux par famille.
     *
     * <p>Un processeur multicycle met dans l'écart entre deux fins d'instruction la durée de la seconde ; un
     * pipeline y ajoute les cycles perdus après un saut pris. La durée propre d'une famille est donc
     * mesurée hors des arrivées de saut, et le surplus d'une arrivée de saut est compté au saut.
     */
    void addStatistics(long[] cycles, long[] counts) {
        int families = InstrClass.values().length;
        long[] plainCycles = new long[families];
        long[] plainCounts = new long[families];
        for (Retired one : retired) {
            if (!jumped(one.previous())) {
                plainCycles[one.family().ordinal()] += one.cycles();
                plainCounts[one.family().ordinal()]++;
            }
        }
        for (Retired one : retired) {
            int family = one.family().ordinal();
            long own = one.cycles();
            if (jumped(one.previous()) && plainCounts[family] > 0) {
                own = Math.min(own, Math.round((double) plainCycles[family] / plainCounts[family]));
                cycles[one.previous().ordinal()] += one.cycles() - own;
            }
            cycles[family] += own;
            counts[family]++;
        }
    }

    private static boolean jumped(InstrClass family) {
        return family == InstrClass.BRANCH_TAKEN || family == InstrClass.JUMP;
    }
}
