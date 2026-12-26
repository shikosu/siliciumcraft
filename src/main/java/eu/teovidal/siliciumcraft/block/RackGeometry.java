package eu.teovidal.siliciumcraft.block;

import java.util.OptionalInt;

import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Où sont les 8 emplacements sur la face avant d'un rack : deux rangées de quatre, numérotées comme on lit, vues par
 * le joueur qui fait face au rack.
 *
 * <pre>
 *   ┌───┬───┬───┬───┐
 *   │ 0 │ 1 │ 2 │ 3 │
 *   ├───┼───┼───┼───┤
 *   │ 4 │ 5 │ 6 │ 7 │
 *   └───┴───┴───┴───┘
 * </pre>
 */
public final class RackGeometry {

    public static final int COLUMNS = 4;
    public static final int ROWS = RackSettings.SLOTS / COLUMNS;
    /** Bords de la zone des modules, en fraction de bloc, depuis la gauche et depuis le bas. */
    public static final double LEFT = 1.0 / 16.0;
    public static final double RIGHT = 15.0 / 16.0;
    public static final double BOTTOM = 2.0 / 16.0;
    public static final double TOP = 14.0 / 16.0;

    private RackGeometry() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return l'emplacement visé ; vide sur le cadre, ou sur une autre face que l'avant */
    public static OptionalInt slotAt(Direction front, BlockHitResult hit) {
        if (hit.getDirection() != front) {
            return OptionalInt.empty();
        }
        BlockPos pos = hit.getBlockPos();
        Vec3 at = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        // Devant un rack tourné vers le nord, on regarde vers le sud : la gauche est à l'est, où x vaut 1.
        double fromLeft = switch (front) {
            case NORTH -> 1.0 - at.x;
            case SOUTH -> at.x;
            case WEST -> at.z;
            case EAST -> 1.0 - at.z;
            default -> Double.NaN;
        };
        return slotAt(fromLeft, at.y);
    }

    /**
     * @param fromLeft   distance au bord gauche, en fraction de bloc
     * @param fromBottom hauteur, en fraction de bloc
     */
    public static OptionalInt slotAt(double fromLeft, double fromBottom) {
        if (!(fromLeft >= LEFT && fromLeft < RIGHT && fromBottom > BOTTOM && fromBottom <= TOP)) {
            return OptionalInt.empty();
        }
        int column = (int) (COLUMNS * (fromLeft - LEFT) / (RIGHT - LEFT));
        int row = (int) (ROWS * (TOP - fromBottom) / (TOP - BOTTOM));
        return OptionalInt.of(COLUMNS * Math.min(row, ROWS - 1) + Math.min(column, COLUMNS - 1));
    }
}
