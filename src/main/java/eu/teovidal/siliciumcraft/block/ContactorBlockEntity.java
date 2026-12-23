package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Contacteur posé : un nœud du réseau, sans source ni charge ni résistance. Elle retient aussi l'histoire
 * récente de sa commande, pour l'anti-rebond ; rien de cela n'est sauvegardé, l'état des contacts est
 * dans le {@code BlockState}.
 */
public class ContactorBlockEntity extends GridBlockEntity {

    private boolean signal;
    /** Instant du dernier changement du signal, en ticks de jeu. */
    private long signalSince;
    /** Instant avant lequel les contacts ne peuvent pas remanœuvrer. */
    private long holdUntil;

    public ContactorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTACTOR.get(), pos, state);
    }

    void observe(boolean newSignal, long now) {
        if (newSignal != signal) {
            signal = newSignal;
            signalSince = now;
        }
    }

    /** @return ticks à attendre avant de suivre le signal ; 0 si les contacts peuvent bouger maintenant */
    long ticksBeforeSwitching(long now) {
        return Math.max(0, Math.max(signalSince + ContactorBlock.DELAY_TICKS, holdUntil) - now);
    }

    void switched(long now) {
        holdUntil = now + ContactorBlock.MIN_HOLD_TICKS;
    }

    /**
     * Au chargement, le signal a pu changer sans que le contacteur en soit prévenu (commande dans un
     * autre chunk) : une échéance le fait relire dès que le chunk est simulé.
     */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.scheduleTick(worldPosition, getBlockState().getBlock(), ContactorBlock.DELAY_TICKS);
        }
    }
}
