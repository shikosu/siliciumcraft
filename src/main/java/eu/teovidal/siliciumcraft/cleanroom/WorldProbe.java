package eu.teovidal.siliciumcraft.cleanroom;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ArmedCableBlock;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Le monde vu par le balayage. Il ne charge jamais de chunk : {@code getChunkNow} ne renvoie que ce
 * qui est déjà en mémoire.
 *
 * <p>Est une paroi : tout bloc plein, et tout bloc du tag {@link #WALLS}. Un bloc non plein (machine,
 * câble) compte comme de l'air, sauf un câble entouré de blocs : le balayage le suit, et il fuit s'il mène
 * dehors. Les machines des lignes sont des blocs pleins, donc des parois : celles qui craignent la poussière
 * lisent l'air de leurs ports.
 */
public record WorldProbe(ServerLevel level) implements RoomScanner.Probe {

    /** Tag des parois qu'un datapack peut ajouter aux blocs pleins. */
    public static final TagKey<Block> WALLS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "clean_room_walls"));

    @Override
    public RoomScanner.Cell cell(RoomScanner.Pos cell) {
        BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
        if (level.isOutsideBuildHeight(pos)) {
            return RoomScanner.Cell.AIR; // et « dehors », voir outside()
        }
        LevelChunk chunk = chunk(pos);
        if (chunk == null) {
            return RoomScanner.Cell.UNLOADED;
        }
        BlockState state = chunk.getBlockState(pos);
        if (isDoor(state)) {
            return state.getValue(BlockStateProperties.OPEN)
                    ? RoomScanner.Cell.OPEN_DOOR : RoomScanner.Cell.DOOR;
        }
        if (isCable(state)) {
            return isSurrounded(pos) ? RoomScanner.Cell.POROUS : RoomScanner.Cell.AIR;
        }
        return isWall(chunk, pos, state) ? RoomScanner.Cell.WALL : RoomScanner.Cell.AIR;
    }

    @Override
    public boolean outside(RoomScanner.Pos cell) {
        BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
        if (level.isOutsideBuildHeight(pos)) {
            return true;
        }
        LevelChunk chunk = chunk(pos);
        // La carte des hauteurs donne le plus haut bloc non vide de la colonne : le verre compte.
        return chunk != null && pos.getY() > chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
    }

    /**
     * Un câble peut traverser une paroi quand, pour un des trois axes, ses quatre voisins perpendiculaires
     * sont pleins, ou d'autres câbles. C'est aussi le cas d'un câble posé au sol sous une machine :
     * {@link RoomScanner} les distingue en cherchant où il débouche.
     */
    private boolean isSurrounded(BlockPos pos) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            boolean surrounded = true;
            for (Direction side : Direction.values()) {
                if (side.getAxis() != axis && !plugs(pos.relative(side))) {
                    surrounded = false;
                    break;
                }
            }
            if (surrounded) {
                return true;
            }
        }
        return false;
    }

    private boolean plugs(BlockPos pos) {
        LevelChunk chunk = chunk(pos);
        if (chunk == null) {
            return false;
        }
        BlockState state = chunk.getBlockState(pos);
        return isDoor(state) || isCable(state) || isWall(chunk, pos, state);
    }

    @Nullable
    private LevelChunk chunk(BlockPos pos) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
    }

    private static boolean isDoor(BlockState state) {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock;
    }

    private static boolean isCable(BlockState state) {
        return state.getBlock() instanceof ArmedCableBlock;
    }

    private static boolean isWall(LevelChunk chunk, BlockPos pos, BlockState state) {
        return state.is(WALLS) || state.isCollisionShapeFullBlock(chunk, pos);
    }
}
