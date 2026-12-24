package eu.teovidal.siliciumcraft.block;

import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Retient le rack du haut-parleur, pour qu'il n'en ait qu'un. C'est la liste du rack qui fait foi : ce renvoi ne vaut
 * que tant que le rack le confirme.
 */
public class AudioSpeakerBlockEntity extends BlockEntity {

    private static final String RACK_KEY = "rack";

    @Nullable
    private BlockPos rack;

    public AudioSpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUDIO_SPEAKER.get(), pos, state);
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
                || level.getBlockEntity(pos) instanceof AudioRackBlockEntity found
                        && found.speakers().contains(worldPosition));
    }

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
