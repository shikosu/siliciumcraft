package eu.teovidal.siliciumcraft.block;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** Clavier posé. La place du joueur n'est connue que du serveur et n'est jamais enregistrée. */
public class AudioKeyboardBlockEntity extends AudioPeripheralBlockEntity {

    @Nullable
    private ServerPlayer seated;

    public AudioKeyboardBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AUDIO_KEYBOARD.get(), pos, state);
    }

    @Override
    public boolean isListedBy(AudioRackBlockEntity found) {
        return found.keyboard().filter(worldPosition::equals).isPresent();
    }

    @Override
    public boolean addTo(AudioRackBlockEntity found) {
        if (found.keyboard().isPresent()) {
            return false;
        }
        found.addKeyboard(worldPosition);
        return true;
    }

    @Override
    public void removeFrom(AudioRackBlockEntity found) {
        found.removeKeyboard(worldPosition);
    }

    /** @return faux si un autre joueur y est */
    public boolean sit(ServerPlayer player) {
        if (seated != null && seated != player) {
            if (stillThere(seated)) {
                return false;
            }
            stand(); // sa note ne tient pas sous les doigts du suivant
        }
        seated = player;
        return true;
    }

    public boolean isSeated(ServerPlayer player) {
        return seated == player;
    }

    /** Libère la place et lâche la touche. */
    public void stand() {
        seated = null;
        if (rack() != null && level.isLoaded(rack())
                && level.getBlockEntity(rack()) instanceof AudioRackBlockEntity found && isListedBy(found)) {
            found.releaseKey();
        }
    }

    void serverTick() {
        if (seated != null && !stillThere(seated)) {
            stand();
        }
    }

    private boolean stillThere(ServerPlayer player) {
        return AudioRackBlockEntity.mayUse(player, (ServerLevel) level, worldPosition);
    }
}
