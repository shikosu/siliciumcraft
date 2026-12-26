package eu.teovidal.siliciumcraft.design;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;

import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuDesign;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Le plan de processeur des GameTests : une vieille sauvegarde qui doit rester lisible. */
class OwnCpuPlanTest {

    @Test
    @DisplayName("Le plan enregistré se relit et redonne le processeur dessiné")
    void savedPlanIsTheDrawnCpu() throws IOException {
        try (InputStream file = OwnCpuPlanTest.class.getResourceAsStream(
                "/eu/teovidal/siliciumcraft/gametest/cpu.nbt")) {
            assertEquals(CpuDesign.buildCompact(), LogicCodecs.CODEC.parse(NbtOps.INSTANCE,
                    NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).get("d")).getOrThrow());
        }
    }
}
