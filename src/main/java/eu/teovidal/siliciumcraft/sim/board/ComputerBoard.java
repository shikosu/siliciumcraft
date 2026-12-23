package eu.teovidal.siliciumcraft.sim.board;

import java.util.Arrays;

import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.ComputerSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CycleCosts;
import eu.teovidal.siliciumcraft.sim.cpu.Peripherals;

/**
 * Ordinateur d'un châssis : un {@link Computer} branché sur l'alimentation, les bus et la redstone. Chaque
 * face est un port d'entrées-sorties de 32 broches ; une broche en l'air se lit 0, comme avec une résistance
 * de tirage vers la masse.
 */
public final class ComputerBoard implements Board {

    /** Faces dans l'ordre des ports : l'adresse de base de la documentation est celle de droite. */
    private static final BoardFace[] PORTS =
            {BoardFace.RIGHT, BoardFace.LEFT, BoardFace.FRONT, BoardFace.TOP, BoardFace.BOTTOM};

    private final Computer computer;
    private final BusWord[] received = new BusWord[PORTS.length];
    private final BusWord[] driven = new BusWord[PORTS.length];
    private final int[] redstoneIn = new int[PORTS.length];
    private final int[] redstoneOut = new int[PORTS.length];

    private long slowdown = 1;
    private double vccV;
    /** Ticks passés sans alimentation, plafonnés à {@link LogicBoard#HOLD_TICKS}. */
    private int offTicks;
    private long measuredPs;
    private long measuredCyclesQ8;

    /** Ordinateur neuf : il démarre à l'adresse 0. */
    public ComputerBoard(ComputerSpec spec) {
        this(new Computer(spec));
    }

    /** @throws IllegalArgumentException si l'état ne convient pas à ce matériel */
    public ComputerBoard(ComputerSpec spec, BoardState.Computer state) {
        this(new Computer(spec, state.computer()));
        publish(); // les voisins retrouvent les mêmes sorties dès le chargement
    }

    private ComputerBoard(Computer computer) {
        this.computer = computer;
        Arrays.fill(received, BusWord.NONE);
        Arrays.fill(driven, BusWord.NONE);
    }

    /** À n'utiliser qu'entre deux ticks : le calcul se fait sur un autre fil. */
    public Computer computer() {
        return computer;
    }

    @Override
    public void setVcc(double volts) {
        vccV = volts;
    }

    @Override
    public void setSlowdown(long factor) {
        slowdown = Math.clamp(factor, 1, MAX_SLOWDOWN);
    }

    @Override
    public void setBus(BoardFace face, BusWord word) {
        received[face.ordinal()] = word;
    }

    @Override
    public void setRedstone(BoardFace face, int level) {
        redstoneIn[face.ordinal()] = level;
    }

    @Override
    public BusWord bus(BoardFace face) {
        return driven[face.ordinal()];
    }

    @Override
    public int redstone(BoardFace face) {
        return redstoneOut[face.ordinal()];
    }

    /** @param budget en instructions */
    @Override
    public BoardStep tick(int budget) {
        if (vccV < LogicBoard.OFF_V) {
            return powerOff();
        }
        offTicks = 0;
        long durationPs = TICK_PS / slowdown;
        if (vccV < LogicBoard.NORMAL_V) {
            return new BoardStep(durationPs, 0, false, false, null); // tension trop basse : horloge bloquée
        }
        readPins();
        Computer.Run run = computer.run(durationPs, budget);
        measuredPs += run.simulatedPs();
        measuredCyclesQ8 += run.cyclesQ8();
        publish();
        return new BoardStep(run.simulatedPs(), run.instructions(), run.late(), run.instructions() > 0, null);
    }

    private void readPins() {
        for (int port = 0; port < PORTS.length; port++) {
            int face = PORTS[port].ordinal();
            BusWord pins = received[face].merge(driven[face]);
            int bits = pins.high() & ~pins.low() & ~pins.unknown();
            int level = Math.max(0, redstoneIn[face]);
            // Sans bus sur cette face, la broche 0 lit aussi la redstone, comme sur une carte logique.
            if (redstoneIn[face] != NO_REDSTONE && level >= LogicBoard.REDSTONE_THRESHOLD
                    && ((pins.low() | pins.high() | pins.unknown()) & 1) == 0) {
                bits |= 1;
            }
            computer.devices().setInputs(port, bits, level);
        }
    }

    private void publish() {
        Peripherals devices = computer.devices();
        for (int port = 0; port < PORTS.length; port++) {
            int face = PORTS[port].ordinal();
            int driving = devices.directions(port);
            driven[face] = new BusWord(driving & ~devices.outputs(port), driving & devices.outputs(port), 0);
            redstoneOut[face] = devices.redstone(port);
        }
    }

    private BoardStep powerOff() {
        Arrays.fill(driven, BusWord.NONE);
        Arrays.fill(redstoneOut, 0);
        if (offTicks < LogicBoard.HOLD_TICKS && ++offTicks == LogicBoard.HOLD_TICKS) {
            computer.powerCycle();
            measuredPs = 0;
            measuredCyclesQ8 = 0;
            return BoardStep.ERASED;
        }
        return BoardStep.IDLE;
    }

    @Override
    public double takePowerW() {
        double energyJ = (double) measuredCyclesQ8 / CycleCosts.ONE * computer.spec().cpu().energyPerCycleJ();
        double switchingW = measuredPs == 0 ? 0.0 : energyJ / (measuredPs * 1.0e-12);
        measuredPs = 0;
        measuredCyclesQ8 = 0;
        return vccV < LogicBoard.OFF_V ? 0.0 : computer.spec().cpu().staticPowerW() + switchingW;
    }

    @Override
    public BoardState.Computer save() {
        return new BoardState.Computer(computer.save());
    }
}
