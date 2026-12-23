package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NbtOps;

/** Masques, wafers et puces : aller-retour et données impossibles. */
class SiliconCodecsTest {

    private static final MaskSet MASKS = new MaskSet(new DesignRef("ALU", "b".repeat(64)), Lithography.T2);

    @Test
    @DisplayName("Aller-retour disque et réseau")
    void roundTrips() {
        SiliconChip chip = new SiliconChip(new ChipKey("c".repeat(64), Lithography.T1), 24, 6);
        ByteBuf buffer = Unpooled.buffer();
        SiliconCodecs.CHIP_STREAM.encode(buffer, chip);
        assertEquals(chip, SiliconCodecs.CHIP_STREAM.decode(buffer));
        assertEquals(chip, SiliconCodecs.CHIP.parse(NbtOps.INSTANCE,
                SiliconCodecs.CHIP.encodeStart(NbtOps.INSTANCE, chip).getOrThrow()).getOrThrow());
        for (WaferState wafer : List.of(WaferState.blank(50),
                new WaferState(Optional.of(MASKS), 3, true, 120), new WaferState(Optional.of(MASKS), 9, false, 7))) {
            SiliconCodecs.WAFER_STREAM.encode(buffer, wafer);
            assertEquals(wafer, SiliconCodecs.WAFER_STREAM.decode(buffer));
            assertEquals(wafer, SiliconCodecs.WAFER.parse(NbtOps.INSTANCE,
                    SiliconCodecs.WAFER.encodeStart(NbtOps.INSTANCE, wafer).getOrThrow()).getOrThrow());
        }
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    @DisplayName("Wafer impossible : refusé sans exception inattendue")
    void rejectsImpossibleWafers() {
        for (String wafer : List.of("{\"defects\":-1}", "{\"defects\":1,\"steps\":1}",
                "{\"defects\":1,\"exposed\":true}")) {
            assertTrue(SiliconCodecs.WAFER.parse(JsonOps.INSTANCE, JsonParser.parseString(wafer)).isError(), wafer);
        }
    }
}
