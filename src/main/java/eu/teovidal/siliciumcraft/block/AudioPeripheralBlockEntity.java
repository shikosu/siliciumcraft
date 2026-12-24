package eu.teovidal.siliciumcraft.block;

import java.util.Optional;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Retient le rack du bloc, pour qu'il n'en ait qu'un. C'est le rack qui fait foi : ce renvoi ne vaut que tant que le
 * rack le confirme.
 */
public abstract class AudioPeripheralBlockEntity extends BlockEntity {

    private static final String RACK_KEY = "rack";

    @Nullable
    private BlockPos rack;

    protected AudioPeripheralBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** @return le dernier rack auquel il a été relié ; nul s'il ne l'a jamais été */
    @Nullable
    public BlockPos rack() {
        return rack;
    }

    public void setRack(@Nullable BlockPos newRack) {
        rack = newRack == null ? null : newRack.immutable();
        setChanged();
    }

    /**
     * @return le rack qui l'a vraiment. Un rack dans un tronçon non chargé est cru sur parole : on ne charge jamais un
     *         tronçon
     */
    public Optional<BlockPos> linkedRack() {
        return Optional.ofNullable(rack).filter(pos -> !level.isLoaded(pos)
                || level.getBlockEntity(pos) instanceof AudioRackBlockEntity found && isListedBy(found));
    }

    /** @return vrai si ce rack le compte parmi les siens */
    public abstract boolean isListedBy(AudioRackBlockEntity found);

    /** S'inscrit dans ce rack. @return faux s'il n'y a plus de place */
    public abstract boolean addTo(AudioRackBlockEntity found);

    public abstract void removeFrom(AudioRackBlockEntity found);

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (rack != null) {
            tag.putLong(RACK_KEY, rack.asLong());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        rack = tag.contains(RACK_KEY) ? BlockPos.of(tag.getLong(RACK_KEY)) : null;
    }
}
