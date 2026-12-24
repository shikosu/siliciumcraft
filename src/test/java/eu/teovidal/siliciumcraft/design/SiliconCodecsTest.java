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
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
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
    @DisplayName("Boîtier d'une puce : gardé, et le plus simple pour une puce d'avant ce choix")
    void packages() {
        ChipKey key = new ChipKey("c".repeat(64), Lithography.T1);
        SiliconChip flat = new SiliconChip(key, 24, 6, ChipPackage.QFP);
        ByteBuf buffer = Unpooled.buffer();
        SiliconCodecs.CHIP_STREAM.encode(buffer, flat);
        assertEquals(flat, SiliconCodecs.CHIP_STREAM.decode(buffer));
        for (int pins : List.of(6, 41)) {
            CompoundTag saved = (CompoundTag) SiliconCodecs.CHIP.encodeStart(NbtOps.INSTANCE,
                    new SiliconChip(key, 24, pins, ChipPackage.QFP)).getOrThrow();
            assertEquals(ChipPackage.QFP, SiliconCodecs.CHIP.parse(NbtOps.INSTANCE, saved).getOrThrow().box());
            saved.remove("package");
            assertEquals(pins > 40 ? ChipPackage.QFP : ChipPackage.DIP,
                    SiliconCodecs.CHIP.parse(NbtOps.INSTANCE, saved).getOrThrow().box());
        }
    }

    @Test
    @DisplayName("Plan de puce : aller-retour, et plan impossible refusé")
    void macros() {
        ByteBuf buffer = Unpooled.buffer();
        for (MacroSpec macro : List.of(MacroSpec.memory(MacroKind.ROM), MacroSpec.cpu(10_000, 20_000, 7),
                MacroSpec.fixed(MacroKind.OP_AMP_AUDIO), MacroSpec.fixed(MacroKind.OTA))) {
            SiliconCodecs.MACRO_STREAM.encode(buffer, macro);
            assertEquals(macro, SiliconCodecs.MACRO_STREAM.decode(buffer));
            assertEquals(macro, SiliconCodecs.MACRO.parse(NbtOps.INSTANCE,
                    SiliconCodecs.MACRO.encodeStart(NbtOps.INSTANCE, macro).getOrThrow()).getOrThrow());
        }
        assertTrue(SiliconCodecs.MACRO.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"kind\":\"CPU\"}")).isError());
    }

    @Test
    @DisplayName("Un plan déjà enregistré se relit par son nom, avec la même empreinte")
    void savedMacrosStayReadable() {
        MacroSpec saved = SiliconCodecs.MACRO.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"kind\":\"OP_AMP\"}")).getOrThrow();
        assertEquals(MacroSpec.fixed(MacroKind.OP_AMP), saved);
        // SHA-256 de « macro OP_AMP 0 0 0 », calculé hors du jeu.
        assertEquals("c16acbf1a3f85626bd3c717c5e70fadb42082bfae7f1d42c83b2dd3761cc1fdc", saved.fingerprint());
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
