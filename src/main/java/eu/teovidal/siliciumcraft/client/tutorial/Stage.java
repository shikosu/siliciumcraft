package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Plateau d'un tutoriel : un sol carré et les blocs posés dessus, décrits en Java.
 *
 * <p>Ponder lit ses décors dans des fichiers de structure ({@code .nbt}), le format du bloc de structure.
 * La génération de données les écrit d'après cette description : le compilateur vérifie donc les blocs, et un
 * décor suit toute modification du mod. Les bras des câbles n'ont pas à être décrits : le jeu les raccorde
 * à la pose, comme en partie.
 */
public final class Stage {

    /** Ordre des blocs dans le fichier : par couche, puis par rangée, pour un fichier toujours identique. */
    private static final Comparator<BlockPos> ORDER =
            Comparator.<BlockPos>comparingInt(Vec3i::getY).thenComparingInt(Vec3i::getZ).thenComparingInt(Vec3i::getX);

    private final int size;
    private final Map<BlockPos, BlockState> blocks = new TreeMap<>(ORDER);

    /** @param size côté du sol, en blocs ; le sol occupe la couche y = 0 */
    public Stage(int size) {
        this.size = size;
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                Block tile = (x + z) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE;
                blocks.put(new BlockPos(x, 0, z), tile.defaultBlockState());
            }
        }
    }

    public Stage put(int x, int y, int z, BlockState state) {
        blocks.put(new BlockPos(x, y, z), state);
        return this;
    }

    public Stage put(int x, int y, int z, Block block) {
        return put(x, y, z, block.defaultBlockState());
    }

    /** Pose un bloc orienté. */
    public Stage put(int x, int y, int z, Block block, Direction facing) {
        return put(x, y, z, facing(block, facing));
    }

    /** Remplit un pavé, bornes comprises. */
    public Stage fill(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)
                .forEach(pos -> blocks.put(pos.immutable(), block.defaultBlockState()));
        return this;
    }

    /** @return le bloc tourné vers {@code facing}, pour les blocs à orientation horizontale ou libre */
    public static BlockState facing(Block block, Direction facing) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING)
                ? state.setValue(BlockStateProperties.FACING, facing)
                : state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    public int size() {
        return size;
    }

    /** @return le contenu du fichier de structure */
    public CompoundTag toNbt() {
        List<BlockState> palette = new ArrayList<>();
        ListTag entries = new ListTag();
        int height = 1;
        for (Map.Entry<BlockPos, BlockState> block : blocks.entrySet()) {
            if (!palette.contains(block.getValue())) {
                palette.add(block.getValue());
            }
            CompoundTag entry = new CompoundTag();
            entry.put("pos", vector(block.getKey()));
            entry.putInt("state", palette.indexOf(block.getValue()));
            entries.add(entry);
            height = Math.max(height, block.getKey().getY() + 1);
        }
        ListTag states = new ListTag();
        palette.forEach(state -> states.add(NbtUtils.writeBlockState(state)));

        CompoundTag root = new CompoundTag();
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        root.put("size", vector(new Vec3i(size, height, size)));
        root.put("palette", states);
        root.put("blocks", entries);
        root.put("entities", new ListTag());
        return root;
    }

    private static ListTag vector(Vec3i vector) {
        ListTag list = new ListTag();
        list.add(IntTag.valueOf(vector.getX()));
        list.add(IntTag.valueOf(vector.getY()));
        list.add(IntTag.valueOf(vector.getZ()));
        return list;
    }
}
