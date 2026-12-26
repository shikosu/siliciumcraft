package eu.teovidal.siliciumcraft.block.display;

import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.display.LedSupply;
import eu.teovidal.siliciumcraft.sim.display.SevenSegment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** Chiffre posé : son seul réglage est le premier conducteur qu'il lit. */
public class SevenSegmentBlockEntity extends DisplayBlockEntity {

    /** Palier de la charge déclarée, en segments. */
    private static final int LOAD_STEP = 2;
    private static final String OFFSET_KEY = "offset";

    private int offset;

    public SevenSegmentBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SEVEN_SEGMENT.get(), pos, state, LOAD_STEP, LedSupply.SEGMENT_OHM);
    }

    /** @return le conducteur du segment a : 0, 8, 16 ou 24 */
    public int offset() {
        return offset;
    }

    @Override
    protected long update(BusWord bus, boolean powered) {
        return SevenSegment.segments(bus, offset);
    }

    @Override
    Component turnSetting(boolean backwards) {
        offset = SevenSegment.nextOffset(offset);
        if (backwards) { // trois pas en avant sur quatre valent un pas en arrière
            offset = SevenSegment.nextOffset(SevenSegment.nextOffset(offset));
        }
        markChunkUnsaved();
        return Component.translatable("message.siliciumcraft.seven_segment.offset", offset,
                offset + SevenSegment.SEGMENTS - 1);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(OFFSET_KEY, offset);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        offset = SevenSegment.checkedOffset(tag.getInt(OFFSET_KEY));
    }
}
