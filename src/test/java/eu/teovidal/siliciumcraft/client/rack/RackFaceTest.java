package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.block.RackGeometry;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Ce que le rendu dessine dans un emplacement est bien ce qu'un clic y trouve. */
class RackFaceTest {

    @Test
    void drawnSlotsAreTheClickedOnes() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            for (int slot = 0; slot < RackSettings.SLOTS; slot++) {
                double[] middle = RackFace.slot(slot).at(0.5, 0.5);
                double[] at = RackFace.toBlock(front, middle[0], middle[1], 0.0);
                BlockHitResult hit = new BlockHitResult(new Vec3(at[0], at[1], at[2]), front, BlockPos.ZERO, false);
                assertEquals(OptionalInt.of(slot), RackGeometry.slotAt(front, hit), front + " " + slot);
            }
        }
    }
}
