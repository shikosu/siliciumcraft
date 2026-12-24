package eu.teovidal.siliciumcraft.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.OptionalInt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class RackGeometryTest {

    private static final BlockPos POS = new BlockPos(-3, 64, 10);

    /** @param x,z point visé dans le bloc, en haut de la face avant */
    private static OptionalInt seen(Direction front, double x, double z) {
        return RackGeometry.slotAt(front, new BlockHitResult(new Vec3(POS.getX() + x, POS.getY() + 0.8,
                POS.getZ() + z), front, POS, false));
    }

    @Test
    void theFirstSlotIsOnTheLeftOfThePlayer() {
        assertEquals(OptionalInt.of(0), seen(Direction.NORTH, 0.9, 0.0));
        assertEquals(OptionalInt.of(3), seen(Direction.NORTH, 0.1, 0.0));
        assertEquals(OptionalInt.of(0), seen(Direction.SOUTH, 0.1, 1.0));
        assertEquals(OptionalInt.of(0), seen(Direction.WEST, 0.0, 0.1));
        assertEquals(OptionalInt.of(0), seen(Direction.EAST, 1.0, 0.9));
    }

    @Test
    void slotsAreNumberedLikeText() {
        for (int slot = 0; slot < RackGeometry.COLUMNS * RackGeometry.ROWS; slot++) {
            double column = (slot % RackGeometry.COLUMNS + 0.5) / RackGeometry.COLUMNS;
            double row = (slot / RackGeometry.COLUMNS + 0.5) / RackGeometry.ROWS;
            assertEquals(OptionalInt.of(slot), RackGeometry.slotAt(
                    RackGeometry.LEFT + column * (RackGeometry.RIGHT - RackGeometry.LEFT),
                    RackGeometry.TOP - row * (RackGeometry.TOP - RackGeometry.BOTTOM)));
        }
    }

    @Test
    void theFrameAndTheOtherFacesHaveNoSlot() {
        assertEquals(OptionalInt.empty(), RackGeometry.slotAt(0.03, 0.5));
        assertEquals(OptionalInt.empty(), RackGeometry.slotAt(0.5, 0.95));
        assertEquals(OptionalInt.empty(), RackGeometry.slotAt(Direction.NORTH, new BlockHitResult(
                POS.getCenter(), Direction.UP, POS, false)));
    }
}
