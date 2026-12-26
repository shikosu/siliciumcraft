package eu.teovidal.siliciumcraft.block;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Forme d'un bloc pour chacune des quatre orientations, calculée une fois au chargement. */
final class FacingShapes {

    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    /** @param north forme du bloc quand son avant regarde vers le nord, comme dans les modèles */
    FacingShapes(VoxelShape north) {
        VoxelShape shape = north;
        for (Direction facing = Direction.NORTH; !shapes.containsKey(facing); facing = facing.getClockWise()) {
            shapes.put(facing, shape);
            shape = quarterTurn(shape);
        }
    }

    VoxelShape get(Direction facing) {
        return shapes.get(facing);
    }

    /** Quart de tour vu du dessus, du nord vers l'est : (x, z) devient (1 − z, x). */
    private static VoxelShape quarterTurn(VoxelShape shape) {
        VoxelShape[] turned = {Shapes.empty()};
        shape.forAllBoxes((x0, y0, z0, x1, y1, z1) ->
                turned[0] = Shapes.or(turned[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
        return turned[0].optimize();
    }
}
