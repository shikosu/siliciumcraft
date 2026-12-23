package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.board.SignalDevice;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Capteur optique : regarde le segment devant lui à chaque tick. */
public class OpticalSensorBlockEntity extends BlockEntity implements SignalDevice {

    private static final String FILTER_KEY = "filter";

    /** Objet attendu ; vide pour toutes les pièces. */
    private ItemStack filter = ItemStack.EMPTY;

    public OpticalSensorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.OPTICAL_SENSOR.get(), pos, state);
    }

    void setFilter(ItemStack newFilter) {
        filter = newFilter;
        setChanged();
    }

    void serverTick() {
        boolean seen = seesPiece();
        if (getBlockState().getValue(OpticalSensorBlock.LIT) != seen) {
            level.setBlock(worldPosition, getBlockState().setValue(OpticalSensorBlock.LIT, seen),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private boolean seesPiece() {
        BlockPos target = worldPosition.relative(getBlockState().getValue(OpticalSensorBlock.FACING));
        return level.isLoaded(target) && level.getBlockEntity(target) instanceof ConveyorBlockEntity conveyor
                && conveyor.find(stack -> filter.isEmpty() || ItemStack.isSameItem(filter, stack)) >= 0;
    }

    @Override
    public boolean hasPins(Direction side) {
        return ((OpticalSensorBlock) getBlockState().getBlock()).connectsToSignals(getBlockState(), side);
    }

    @Override
    public BusWord signalOut(Direction side) {
        return ControlPins.single(getBlockState().getValue(OpticalSensorBlock.LIT));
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

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put(FILTER_KEY, filter.saveOptional(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        filter = ItemStack.parseOptional(registries, tag.getCompound(FILTER_KEY));
    }
}
