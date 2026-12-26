package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Moteur de convoyeur. Il entraîne à chaque tick les segments de sa ligne, et consomme d'autant plus
 * qu'elle est longue. Sans câble de signal il tourne toujours ; avec un câble, il obéit à {@code RUN}.
 */
public class ConveyorMotorBlockEntity extends ControlledGridBlockEntity {

    /** Segments qu'un moteur peut entraîner. */
    public static final int MAX_SEGMENTS = 32;
    /** Tension nominale, en volts. */
    public static final double NOMINAL_V = 24.0;
    /** Puissance à vide, en watts. */
    public static final double IDLE_W = 10.0;
    /** Puissance par segment entraîné, en watts. */
    public static final double SEGMENT_W = 2.0;

    /** Période de relecture de la ligne, en ticks : elle ne change que si on la construit. */
    private static final int SCAN_TICKS = 10;

    private static final String STATUS_RUNNING = "message.siliciumcraft.conveyor_motor.running";
    private static final String STATUS_STOPPED = "message.siliciumcraft.conveyor_motor.stopped";
    private static final String STATUS_NO_POWER = "message.siliciumcraft.conveyor_motor.no_power";
    private static final String STATUS_NO_BELT = "message.siliciumcraft.conveyor_motor.no_belt";

    private List<ConveyorBlockEntity> line = List.of();
    private long scanAt;
    private boolean ordered;

    public ConveyorMotorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONVEYOR_MOTOR.get(), pos, state);
    }

    public int segments() {
        return line.size();
    }

    private double nominalW() {
        return IDLE_W + SEGMENT_W * line.size();
    }

    @Override
    public GridTerminal terminal() {
        return ordered && !line.isEmpty() ? GridTerminal.Load.fromRating(NOMINAL_V, nominalW()) : GridTerminal.OPEN;
    }

    void serverTick() {
        long now = level.getGameTime();
        boolean wasDrawing = ordered && !line.isEmpty();
        int before = line.size();
        if (now >= scanAt) {
            scanAt = now + SCAN_TICKS;
            line = scan();
        }
        ordered = command(Direction.UP).map(ControlPins.Command::run).orElse(true);
        boolean drawing = ordered && !line.isEmpty();
        if (drawing != wasDrawing || line.size() != before) {
            terminalChanged();
        }
        double speed = drawing ? speedFor(nominalW()) : 0;
        if (speed > 0) {
            for (ConveyorBlockEntity segment : line) {
                if (!segment.isRemoved()) {
                    segment.drive(speed, now);
                }
            }
        }
        show(ConveyorMotorBlock.LIT, speed > 0);
        publish(!line.isEmpty(), speed > 0, false, drawing && speed == 0);
    }

    /** Suit la ligne dans les deux sens à partir du segment touché ; ne charge jamais de chunk. */
    private List<ConveyorBlockEntity> scan() {
        List<ConveyorBlockEntity> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        visit(worldPosition.relative(getBlockState().getValue(ConveyorMotorBlock.FACING)), seen, found);
        for (int i = 0; i < found.size(); i++) { // la liste grandit pendant le parcours
            ConveyorBlockEntity segment = found.get(i);
            BlockState state = segment.getBlockState();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos pos = segment.getBlockPos().relative(side);
                if (!level.isLoaded(pos)) {
                    continue;
                }
                BlockState neighbour = level.getBlockState(pos);
                boolean sends = ((ConveyorBlock) state.getBlock()).sendsTo(state, side)
                        && neighbour.getBlock() instanceof ConveyorBlock
                        && ConveyorBlock.entryFrom(neighbour, side.getOpposite()) != null;
                boolean receives = ConveyorBlock.entryFrom(state, side) != null
                        && ConveyorBlock.isFedFrom(side, neighbour);
                if (sends || receives) {
                    visit(pos, seen, found);
                }
            }
        }
        return found;
    }

    private void visit(BlockPos pos, Set<BlockPos> seen, List<ConveyorBlockEntity> found) {
        if (found.size() < MAX_SEGMENTS && level.isLoaded(pos) && seen.add(pos)) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof ConveyorBlockEntity segment) {
                found.add(segment);
            }
        }
    }

    Component describe() {
        if (line.isEmpty()) {
            return Component.translatable(STATUS_NO_BELT);
        }
        if (!ordered) {
            return Component.translatable(STATUS_STOPPED, line.size());
        }
        double powerW = voltageV() * currentA();
        return powerW > 0 ? Component.translatable(STATUS_RUNNING, line.size(), Math.round(powerW))
                : Component.translatable(STATUS_NO_POWER, Math.round(nominalW()));
    }

    // ---- Connecteur ----------------------------------------------------------------------------

    @Override
    public boolean hasPins(Direction side) {
        return side == Direction.UP;
    }
}
