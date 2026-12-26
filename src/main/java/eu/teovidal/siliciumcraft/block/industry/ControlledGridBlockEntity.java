package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalDevice;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Machine industrielle : branchée au réseau d'énergie, et munie d'un {@link ControlPins connecteur}. */
abstract class ControlledGridBlockEntity extends GridDeviceBlockEntity implements SignalDevice {

    /** Accélération maximale en surtension (sans unité), comme les machines de l'atelier. */
    private static final double MAX_SPEED = 1.5;

    private BusWord status = BusWord.NONE;

    protected ControlledGridBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public final BusWord signalOut(Direction side) {
        return hasPins(side) ? status : BusWord.NONE;
    }

    /** Met à jour les conducteurs d'état du connecteur. */
    protected final void publish(boolean ready, boolean busy, boolean done, boolean fault) {
        status = ControlPins.status(ready, busy, done, fault);
    }

    /** @return ce que reçoit cette face ; vide si aucun câble ne la touche */
    protected final Optional<ControlPins.Command> command(Direction side) {
        return Connector.read((ServerLevel) level, this, side).map(ControlPins::read);
    }

    /** @return part de la puissance nominale reçue */
    protected final double speedFor(double nominalW) {
        return Math.clamp(voltageV() * currentA() / nominalW, 0.0, MAX_SPEED);
    }

    /** Change une propriété sans consulter les voisins, donc sans charger de chunk. */
    protected final void show(BooleanProperty property, boolean value) {
        if (getBlockState().getValue(property) != value) {
            level.setBlock(worldPosition, getBlockState().setValue(property, value),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            BoardManager.get(serverLevel).signals().remove(this);
        }
    }
}
