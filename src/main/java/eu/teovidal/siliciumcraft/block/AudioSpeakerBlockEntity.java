package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Haut-parleur posé : un parmi {@link AudioRackBlockEntity#MAX_SPEAKERS} au plus sur son rack. */
public class AudioSpeakerBlockEntity extends AudioPeripheralBlockEntity {

    public AudioSpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUDIO_SPEAKER.get(), pos, state);
    }

    @Override
    public boolean isListedBy(AudioRackBlockEntity found) {
        return found.speakers().contains(worldPosition);
    }

    @Override
    public boolean addTo(AudioRackBlockEntity found) {
        if (found.speakers().size() >= AudioRackBlockEntity.MAX_SPEAKERS) {
            return false;
        }
        found.addSpeaker(worldPosition);
        return true;
    }

    @Override
    public void removeFrom(AudioRackBlockEntity found) {
        found.removeSpeaker(worldPosition);
    }
}
