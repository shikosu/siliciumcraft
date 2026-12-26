package eu.teovidal.siliciumcraft.sim.cpu;

import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap.Cause;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Processeur, mémoires et périphériques réunis, au rythme de l'horloge. Tout est compté en entiers : avec
 * les mêmes entrées, un programme donne toujours exactement le même résultat.
 *
 * <p>Attente active : un programme qui scrute une entrée tourne en rond sans rien changer. Quand le
 * processeur revient au même endroit avec les mêmes registres, sans avoir rien écrit ni lu l'horloge, la
 * suite du tick ne peut que se répéter : on saute un nombre entier de tours. Scruter ne coûte presque rien.
 */
public final class Computer {

    /** Demandes du joueur, depuis le terminal. */
    public enum Control { RESET, RUN, PAUSE, STEP, STEP_OVER }

    /** Points d'arrêt posés à la fois, au plus. */
    public static final int MAX_BREAKPOINTS = 4;

    private static final int NO_LIMIT = Integer.MAX_VALUE;
    /** Codes d'opération possibles, sur 7 bits. */
    private static final int OPCODES = 1 << 7;

    private final ComputerSpec spec;
    private final long periodPs;
    /** Coût d'une instruction, rangé par code d'opération puis selon qu'elle a sauté ou non. */
    private final int[] costsQ8 = new int[2 * OPCODES];
    private final Rv32Core core = new Rv32Core();
    private final Ram ram;
    private final Peripherals devices;
    private final SystemBus bus;

    private CpuTrap stop;
    private boolean paused;
    private int steps;
    private long creditQ8;
    private long remainder;

    /** Débogueur. Sans point d'arrêt ni « passer l'appel », la boucle d'exécution ne les regarde pas. */
    private int[] breakpoints = new int[0];
    /** « Passer l'appel » en cours : où le programme doit revenir, et avec quelle pile au plus bas. */
    private Optional<ComputerState.StepOver> stepOver = Optional.empty();
    /** La prochaine instruction s'exécute même si un point d'arrêt la désigne : on repart de lui. */
    private boolean passBreakpoint;

    /** Point de repère pour détecter une boucle, repris de plus en plus rarement (algorithme de Brent). */
    private final int[] markRegisters = new int[Rv32Core.REGISTER_COUNT];
    private int markPc;
    private int markActivity;
    private long markCredit;
    private int jumps;
    private int nextMark;

    public Computer(ComputerSpec spec) {
        this(spec, new Ram(spec.ramBytes()));
    }

    /** @throws IllegalArgumentException si l'état ne convient pas à ce matériel */
    public Computer(ComputerSpec spec, ComputerState state) {
        this(spec, new Ram(spec.ramBytes(), state.ram()));
        core.restore(state.pc(), state.registers().stream().mapToInt(Integer::intValue).toArray());
        stop = state.stop().map(cause -> new CpuTrap(cause, state.stopValue())).orElse(null);
        paused = state.paused();
        creditQ8 = state.creditQ8();
        remainder = state.remainder();
        devices.restore(state.devices(), state.cyclesQ8());
        breakpoints = state.debug().breakpoints().stream().mapToInt(Integer::intValue).toArray();
        stepOver = state.debug().stepOver();
    }

    private Computer(ComputerSpec spec, Ram ram) {
        this.spec = spec;
        this.ram = ram;
        periodPs = spec.periodPs();
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            costsQ8[2 * opcode] = spec.cpu().cycles().of(InstrClass.of(opcode, false));
            costsQ8[2 * opcode + 1] = spec.cpu().cycles().of(InstrClass.of(opcode, true));
        }
        devices = new Peripherals((int) Math.min(Integer.MAX_VALUE, Math.round(frequencyHz())));
        bus = new SystemBus(spec, ram, devices);
    }

    /** @return la fréquence de l'horloge, en hertz */
    public double frequencyHz() {
        return 1.0e12 / periodPs;
    }

    public ComputerSpec spec() {
        return spec;
    }

    public Peripherals devices() {
        return devices;
    }

    /** Coupure de courant : la mémoire vive est perdue. */
    public void powerCycle() {
        ram.clear();
        paused = false;
        control(Control.RESET);
    }

    public void control(Control control) {
        switch (control) {
            case RESET -> { // comme la broche RESET d'un vrai processeur : la mémoire vive n'est pas effacée
                core.reset(MemoryMap.ROM);
                devices.reset();
                stop = null;
                steps = 0;
                creditQ8 = 0;
                remainder = 0;
                stepOver = Optional.empty(); // les points d'arrêt, eux, restent
                passBreakpoint = false;
            }
            case RUN -> {
                stepOver = Optional.empty();
                if (!resumeAfterBreak()) {
                    passBreakpoint |= paused || stopped(CpuTrap.Cause.BREAKPOINT);
                    leaveBreakpoint();
                }
                paused = false;
            }
            case PAUSE -> {
                stepOver = Optional.empty();
                paused = true;
            }
            case STEP -> {
                stepOver = Optional.empty();
                paused = true;
                // Sortir d'un EBREAK est à lui seul un pas : on voit la flèche avancer, puis on continue.
                if (!resumeAfterBreak()) {
                    leaveBreakpoint();
                    steps = Math.min(steps + 1, Short.MAX_VALUE);
                }
            }
            case STEP_OVER -> stepOverCall();
        }
    }

    private boolean stopped(CpuTrap.Cause cause) {
        return stop != null && stop.reason() == cause;
    }

    private void leaveBreakpoint() {
        if (stopped(CpuTrap.Cause.BREAKPOINT)) {
            stop = null;
        }
    }

    /**
     * EBREAK est un point d'arrêt écrit dans le programme : repartir passe à l'instruction suivante, registres
     * et mémoire intacts. ECALL, qui signale la fin du programme, et les fautes attendent un RESET.
     *
     * @return {@code true} si le processeur était arrêté sur un EBREAK
     */
    private boolean resumeAfterBreak() {
        if (!stopped(CpuTrap.Cause.EBREAK)) {
            return false;
        }
        core.skip();
        stop = null;
        steps = 0;
        // Un « repartir d'ici » resté en attente (l'EBREAK l'a interrompu) ne vaut pas pour pc + 4.
        passBreakpoint = false;
        return true;
    }

    /**
     * Devant un appel de fonction, laisse tourner jusqu'au retour puis se met en pause ; devant toute autre
     * instruction, fait un pas. Le retour se reconnaît à l'adresse <b>et</b> à la pile : dans une fonction
     * récursive, un appel plus profond repasse au même endroit avec une pile plus basse.
     *
     * <p>Un appel qui range son retour dans t0 ne compare pas la pile : ces petites routines du compilateur
     * ({@code __riscv_save_N}) rendent la main après en avoir réservé, et ne sont pas récursives.
     */
    private void stepOverCall() {
        if (stop != null && !stopped(CpuTrap.Cause.BREAKPOINT) || !bus.isMapped(core.pc())
                || !Rv32Encoding.isCall(bus.peek(core.pc()))) {
            control(Control.STEP);
            return;
        }
        int lowestStack = Rv32Encoding.rd(bus.peek(core.pc())) == Rv32Encoding.T0 ? 0
                : core.register(Rv32Encoding.SP); // 0 : toute pile convient, la comparaison est sans signe
        stepOver = Optional.of(new ComputerState.StepOver(core.pc() + 4, lowestStack));
        leaveBreakpoint();
        passBreakpoint = true;
        paused = false;
        steps = 0;
    }

    /** Pose un point d'arrêt, ou retire celui qui est là ; sans effet s'il y en a déjà quatre ailleurs. */
    public void toggleBreakpoint(int address) {
        int aligned = address & ~3;
        int[] others = Arrays.stream(breakpoints).filter(point -> point != aligned).toArray();
        if (others.length < breakpoints.length) {
            breakpoints = others;
        } else if (breakpoints.length < MAX_BREAKPOINTS) {
            breakpoints = Arrays.copyOf(breakpoints, breakpoints.length + 1);
            breakpoints[breakpoints.length - 1] = aligned;
        }
    }

    public List<Integer> breakpoints() {
        return Arrays.stream(breakpoints).boxed().toList();
    }

    /**
     * Ce que montre le débogueur. La lecture ne change rien à l'ordinateur ; les périphériques n'y figurent
     * pas.
     *
     * @param codeAddress   première instruction voulue ; vide pour suivre {@code pc}
     * @param memoryAddress premier octet voulu, ramené à un multiple de 16
     */
    public DebugView debugView(OptionalInt codeAddress, int memoryAddress) {
        int start = codeAddress.orElse(core.pc() - 4 * DebugView.LINES_BEFORE_PC) & ~3;
        if (codeAddress.isEmpty()) {
            while (start != core.pc() && !bus.isMapped(start)) {
                start += 4; // le programme commence à l'adresse 0 : rien avant
            }
        }
        List<Integer> code = new ArrayList<>(DebugView.CODE_WORDS);
        while (code.size() < DebugView.CODE_WORDS && bus.isMapped(start + 4 * code.size())) {
            code.add(bus.peek(start + 4 * code.size()));
        }
        int from = memoryAddress & ~(DebugView.MEMORY_ROW_BYTES - 1);
        ByteBuffer memory = ByteBuffer.allocate(DebugView.MEMORY_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        while (memory.hasRemaining() && bus.isMapped(from + memory.position())) {
            memory.putInt(bus.peek(from + memory.position()));
        }
        return new DebugView(start, code, from, Arrays.copyOf(memory.array(), memory.position()), breakpoints());
    }

    /** Ce qui s'est passé pendant {@link #run}. */
    public record Run(long simulatedPs, int instructions, long cyclesQ8, boolean late) {
    }

    /**
     * Avance d'une durée.
     *
     * @param durationPs durée demandée, en picosecondes
     * @param budget     nombre maximal d'instructions réellement calculées
     */
    public Run run(long durationPs, int budget) {
        if (stop != null) {
            return new Run(durationPs, 0, 0, false);
        }
        long startQ8 = devices.cyclesQ8();
        if (paused) {
            passBreakpoint = false; // un pas s'exécute toujours, point d'arrêt ou non
            int executed = 0;
            while (steps > 0 && stop == null && executed < budget) {
                steps--;
                creditQ8 = CycleCosts.ONE;
                executed += execute(1);
            }
            creditQ8 = 0;
            return new Run(durationPs, executed, devices.cyclesQ8() - startQ8, false);
        }
        long units = remainder + durationPs * CycleCosts.ONE;
        creditQ8 += units / periodPs;
        remainder = units % periodPs;
        boolean watched = breakpoints.length > 0 || stepOver.isPresent();
        if (!watched) {
            passBreakpoint = false;
        }
        int executed = watched ? executeWatched(budget) : execute(budget);
        boolean late = stop == null && creditQ8 > 0;
        long missedPs = 0;
        if (late) { // le retard n'est pas rattrapé : le programme ralentit
            missedPs = Math.min(durationPs, creditQ8 / CycleCosts.ONE * periodPs);
            creditQ8 = 0;
            remainder = 0;
        }
        return new Run(durationPs - missedPs, executed, devices.cyclesQ8() - startQ8, late);
    }

    /** @return le nombre d'instructions calculées */
    private int execute(int budget) {
        int executed = 0;
        jumps = 0;
        nextMark = 1;
        while (creditQ8 > 0 && executed < budget) {
            int pc = core.pc();
            try {
                core.step(bus);
            } catch (CpuTrap trap) {
                stop = trap;
                creditQ8 = 0;
                break;
            }
            executed++;
            boolean jumped = core.pc() != pc + 4;
            int cost = costsQ8[2 * Rv32Encoding.opcode(bus.lastFetched()) + (jumped ? 1 : 0)];
            creditQ8 -= cost;
            devices.addCycles(cost);
            if (jumped && Integer.compareUnsigned(core.pc(), pc) <= 0 && nextMark != NO_LIMIT) {
                skipIdleLoop();
            }
        }
        return executed;
    }

    /**
     * La même boucle, qui s'arrête devant un point d'arrêt. Elle est à part pour que {@link #execute}, qui
     * sert presque toujours, ne paie rien.
     *
     * <p>Le saut des boucles d'attente ne peut pas enjamber un point d'arrêt : il ne saute que la répétition
     * d'un tour entier déjà calculé, et ce tour a été vérifié instruction par instruction.
     */
    private int executeWatched(int budget) {
        int executed = 0;
        jumps = 0;
        nextMark = 1;
        while (creditQ8 > 0 && executed < budget) {
            int pc = core.pc();
            if (!passBreakpoint && mustStopAt(pc)) {
                creditQ8 = 0;
                break;
            }
            try {
                core.step(bus);
            } catch (CpuTrap trap) {
                stop = trap;
                stepOver = Optional.empty();
                creditQ8 = 0;
                break;
            }
            passBreakpoint = false;
            executed++;
            boolean jumped = core.pc() != pc + 4;
            int cost = costsQ8[2 * Rv32Encoding.opcode(bus.lastFetched()) + (jumped ? 1 : 0)];
            creditQ8 -= cost;
            devices.addCycles(cost);
            if (jumped && Integer.compareUnsigned(core.pc(), pc) <= 0 && nextMark != NO_LIMIT) {
                skipIdleLoop();
            }
        }
        return executed;
    }

    /** Arrête sur un point d'arrêt, ou met en pause au retour d'un appel passé. */
    private boolean mustStopAt(int pc) {
        for (int point : breakpoints) {
            if (point == pc) {
                stop = new CpuTrap(CpuTrap.Cause.BREAKPOINT, pc);
                stepOver = Optional.empty();
                return true;
            }
        }
        if (stepOver.isPresent() && pc == stepOver.get().returnAddress()
                && Integer.compareUnsigned(core.register(Rv32Encoding.SP), stepOver.get().stackPointer()) >= 0) {
            stepOver = Optional.empty();
            paused = true;
            return true;
        }
        return false;
    }

    /** Appelée à chaque saut vers l'arrière. */
    private void skipIdleLoop() {
        if (jumps > 0 && bus.activity() == markActivity && core.pc() == markPc
                && core.hasRegisters(markRegisters)) {
            long turnQ8 = markCredit - creditQ8;
            long skipped = Math.max(0, creditQ8 - 1) / turnQ8 * turnQ8; // le dernier tour est vraiment calculé
            creditQ8 -= skipped;
            devices.addCycles(skipped);
            nextMark = NO_LIMIT;
            return;
        }
        if (++jumps == nextMark) {
            core.copyRegisters(markRegisters);
            markPc = core.pc();
            markActivity = bus.activity();
            markCredit = creditQ8;
            nextMark *= 2; // déborde après 2^30 sauts : le budget est épuisé bien avant
        }
    }

    // ---- Lecture ------------------------------------------------------------------------

    public int pc() {
        return core.pc();
    }

    public int register(int index) {
        return core.register(index);
    }

    public Optional<Cause> stop() {
        return Optional.ofNullable(stop).map(CpuTrap::reason);
    }

    /** @return l'adresse ou l'instruction fautive ; 0 si le programme tourne */
    public int stopValue() {
        return stop == null ? 0 : stop.value();
    }

    public boolean paused() {
        return paused;
    }

    public Monitor monitor() {
        return new Monitor(core.pc(), Arrays.stream(core.registers()).boxed().toList(), stop(), stopValue(),
                paused, frequencyHz());
    }

    public ComputerState save() {
        return new ComputerState(core.pc(), Arrays.stream(core.registers()).boxed().toList(), stop(),
                stopValue(), paused, devices.cyclesQ8(), creditQ8, remainder, ram.pages(), devices.save(),
                new ComputerState.Debug(breakpoints(), stepOver));
    }
}
