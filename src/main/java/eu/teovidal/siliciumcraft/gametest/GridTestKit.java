package eu.teovidal.siliciumcraft.gametest;

import eu.teovidal.siliciumcraft.block.GridMachineBlock;
import eu.teovidal.siliciumcraft.block.LampBlock;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Outils communs aux GameTests du réseau d'énergie. Les positions sont relatives à la structure. */
final class GridTestKit {

    /** Structure vide partagée par tous les tests ({@code data/siliciumcraft/structure/empty.nbt}). */
    static final String EMPTY = "empty";

    private GridTestKit() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return l'état d'une machine dont l'avant regarde vers {@code facing} */
    static BlockState machine(Block block, Direction facing) {
        return block.defaultBlockState().setValue(GridMachineBlock.FACING, facing);
    }

    /** Pose des câbles en ligne le long de x, bornes comprises. */
    static void cableLine(GameTestHelper helper, int fromX, int toX, int y, int z) {
        for (int x = fromX; x <= toX; x++) {
            helper.setBlock(new BlockPos(x, y, z), ModBlocks.COPPER_CABLE.get());
        }
    }

    static boolean isLit(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).getValue(LampBlock.LIT);
    }

    static void assertLit(GameTestHelper helper, BlockPos pos, boolean lit) {
        helper.assertTrue(isLit(helper, pos) == lit,
                "Lampe " + pos.toShortString() + " : attendue " + (lit ? "allumée" : "éteinte"));
    }

    /** @return le tampon FE de la machine, vu sans face précise */
    static IEnergyStorage energy(GameTestHelper helper, BlockPos pos) {
        IEnergyStorage storage = helper.getLevel()
                .getCapability(Capabilities.EnergyStorage.BLOCK, helper.absolutePos(pos), null);
        helper.assertTrue(storage != null, "Aucun tampon FE en " + pos.toShortString());
        return storage;
    }

    /** Remplit un tampon comme le ferait un autre mod, par appels successifs. */
    static void fill(IEnergyStorage storage) {
        // Borne fixe : un tampon qui refuse tout ne doit pas bloquer le serveur.
        for (int i = 0; i < 100 && storage.receiveEnergy(Integer.MAX_VALUE, false) > 0; i++) {
            continue;
        }
    }

    /** Charge des données sauvegardées dans la BlockEntity, comme le fait la lecture d'un chunk. */
    static void load(GameTestHelper helper, BlockEntity blockEntity, CompoundTag tag) {
        blockEntity.loadCustomOnly(tag, helper.getLevel().registryAccess());
    }
}
