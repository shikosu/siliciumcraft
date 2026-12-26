package eu.teovidal.siliciumcraft.block.display;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.display.LedMatrix;
import eu.teovidal.siliciumcraft.sim.display.LedSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** Matrice posée : son image et son numéro, sauvegardés avec le monde. */
public class LedMatrixBlockEntity extends DisplayBlockEntity {

    /** Coupure au-delà de laquelle les verrous s'effacent, en ticks : 1 s, comme la RAM du châssis. */
    public static final int HOLD_TICKS = 20;
    /** Palier de la charge déclarée, en points. */
    private static final int LOAD_STEP = 8;
    private static final String ADDRESS_KEY = "address";
    private static final String IMAGE_KEY = "image";

    private int address;
    private long image;
    private int unpoweredTicks;

    public LedMatrixBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LED_MATRIX.get(), pos, state, LOAD_STEP, LedSupply.DOT_OHM);
    }

    /** @return le numéro auquel elle répond, de 0 à 15 */
    public int address() {
        return address;
    }

    /** @return le contenu des verrous, voir {@link LedMatrix} */
    public long image() {
        return image;
    }

    @Override
    protected long update(BusWord bus, boolean powered) {
        long before = image;
        if (powered) {
            unpoweredTicks = 0;
            image = LedMatrix.write(image, bus, address);
        } else if (unpoweredTicks < HOLD_TICKS && ++unpoweredTicks == HOLD_TICKS) {
            // Le compteur laisse aussi au réseau le temps d'être calculé après un chargement.
            image = 0L;
        }
        if (image != before) {
            markChunkUnsaved();
        }
        return image;
    }

    @Override
    Component turnSetting(boolean backwards) {
        address = Math.floorMod(address + (backwards ? -1 : 1), LedMatrix.ADDRESSES);
        markChunkUnsaved();
        return Component.translatable("message.siliciumcraft.led_matrix.address", address);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(ADDRESS_KEY, address);
        tag.putLong(IMAGE_KEY, image);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        address = Math.floorMod(tag.getInt(ADDRESS_KEY), LedMatrix.ADDRESSES);
        image = tag.getLong(IMAGE_KEY);
    }
}
