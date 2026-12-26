package eu.teovidal.siliciumcraft.client.rack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.block.RackGeometry;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Ce que le rendu dessine dans un emplacement est bien ce qu'un clic y trouve. */
class RackFaceTest {

    /** Les prises du panneau sont dans le bord gauche du cadre, l'une sous l'autre, hors des emplacements. */
    @Test
    void panelJacksSitInTheLeftBorder() {
        double above = 1.0;
        for (RackSource source : RackSource.values()) {
            double[] at = RackFace.source(source);
            assertTrue(at[0] > 0 && at[0] < RackGeometry.LEFT, source.toString());
            assertTrue(at[1] > RackGeometry.BOTTOM && at[1] < above, source.toString());
            assertEquals(OptionalInt.empty(), RackGeometry.slotAt(at[0], at[1]));
            above = at[1];
        }
    }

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
