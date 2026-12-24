package eu.teovidal.siliciumcraft.gametest;

import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.CableBlockEntity;
import eu.teovidal.siliciumcraft.block.HandCrankDynamoBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Comportement aux limites de la zone simulée. Ces tests travaillent loin de leur parcelle,
 * avec des chunks qu'ils forcent eux-mêmes : un chunk forcé simule ses blocs, comme son
 * voisin immédiat ; le chunk situé à deux chunks est chargé mais <b>pas simulé</b>.
 */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class ChunkGameTests {

    private static final int Y = 100;

    private static final double INITIAL_HEAT_J = 100_000.0;

    /** Une source dans un chunk chargé mais non simulé ne doit rien fournir. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 1200)
    public static void sourceOutsideSimulationGivesNoEnergy(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos home = new ChunkPos(2000, 2000);
        ChunkPos far = new ChunkPos(home.x + 2, home.z);
        level.setChunkForced(home.x, home.z, true);
        // Deux lignes indépendantes : une dynamo, et un convertisseur FE plein.
        BlockPos dynamoSink = new BlockPos(home.getMinBlockX() + 15, Y, home.getMinBlockZ() + 2);
        BlockPos feSink = dynamoSink.south(4);
        BlockPos dynamo = new BlockPos(far.getMinBlockX(), Y, dynamoSink.getZ());
        BlockPos feSource = new BlockPos(far.getMinBlockX(), Y, feSink.getZ());

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isSimulated(level, dynamoSink), "Chunk pas encore actif"))
                .thenExecute(() -> {
                    // Le monde de test est conservé d'un lancement à l'autre : on repart de vide.
                    clear(level, dynamoSink, dynamo);
                    clear(level, feSink, feSource);
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    buildLine(level, dynamoSink, dynamo);
                    level.setBlockAndUpdate(dynamo,
                            GridTestKit.machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.EAST));
                    buildLine(level, feSink, feSource);
                    level.setBlockAndUpdate(feSource,
                            GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.WEST));
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(!isSimulated(level, dynamo), "Le chunk lointain est simulé");
                    ((HandCrankDynamoBlockEntity) level.getBlockEntity(dynamo)).crank();
                    CompoundTag full = new CompoundTag();
                    full.putInt("energy_fe", 10_000);
                    full.putInt("setpoint_v", 12);
                    full.putBoolean("delivering", true);
                    level.getBlockEntity(feSource).loadCustomOnly(full, level.registryAccess());
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertValueEqual(storedFe(level, dynamoSink), 0, "FE tirés d'une dynamo figée");
                    helper.assertValueEqual(storedFe(level, feSink), 0, "FE tirés d'un convertisseur figé");
                    level.setChunkForced(far.x, far.z, true); // le joueur s'approche
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(storedFe(level, dynamoSink) > 0, "La dynamo ne repart pas");
                    helper.assertTrue(storedFe(level, feSink) > 0, "Le convertisseur FE ne repart pas");
                })
                .thenExecute(() -> {
                    level.setChunkForced(home.x, home.z, false);
                    level.setChunkForced(far.x, far.z, false);
                })
                .thenSucceed();
    }

    /** Déchargement réel puis rechargement : ni réseau fantôme, ni donnée perdue. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100_000)
    public static void unloadedChunkLeavesNoNetworkAndRestoresState(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(2400, 2400);
        level.setChunkForced(chunk.x, chunk.z, true);
        BlockPos dynamo = new BlockPos(chunk.getMinBlockX() + 2, Y, chunk.getMinBlockZ() + 2);
        BlockPos cable = dynamo.east();
        BlockPos source = dynamo.south(3);
        List<BlockPos> all = List.of(dynamo, cable, source);
        BlockEntity[] before = new BlockEntity[2];

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(isSimulated(level, dynamo), "Chunk pas encore actif"))
                .thenExecute(() -> all.forEach(pos -> level.removeBlock(pos, false)))
                .thenIdle(2)
                .thenExecute(() -> {
                    level.setBlockAndUpdate(dynamo,
                            GridTestKit.machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.WEST));
                    level.setBlockAndUpdate(cable, ModBlocks.COPPER_CABLE.get().defaultBlockState());
                    level.setBlockAndUpdate(source,
                            GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    all.forEach(pos -> helper.assertTrue(GridManager.get(level).isTracked(pos), "Non suivi : " + pos));
                    ((HandCrankDynamoBlockEntity) level.getBlockEntity(dynamo)).crank();
                    CompoundTag hot = new CompoundTag();
                    // Bien au-delà de la limite, pour qu'il en reste après le déchargement (lent en
                    // ticks sur ce serveur). Sans courant, le câble ne fond pas : il refroidit.
                    hot.putDouble("heat_j", INITIAL_HEAT_J);
                    level.getBlockEntity(cable).loadCustomOnly(hot, level.registryAccess());
                    level.getChunkAt(cable).setUnsaved(true);
                    before[1] = level.getBlockEntity(cable);
                    level.getCapability(Capabilities.EnergyStorage.BLOCK, source, null).receiveEnergy(777, false);
                    before[0] = level.getBlockEntity(dynamo);
                    level.setChunkForced(chunk.x, chunk.z, false);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(before[0].isRemoved(), "Chunk pas encore déchargé");
                    all.forEach(pos -> helper.assertTrue(!GridManager.get(level).isTracked(pos),
                            "Réseau fantôme : " + pos));
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    SiliciumCraft.LOGGER.info("[gametest] chunk déchargé au tick {}", helper.getTick());
                    helper.assertTrue(!level.hasChunk(chunk.x, chunk.z), "Le réseau a rechargé le chunk");
                    level.setChunkForced(chunk.x, chunk.z, true);
                })
                .thenWaitUntil(() -> all.forEach(pos ->
                        helper.assertTrue(GridManager.get(level).isTracked(pos), "Non rechargé : " + pos)))
                .thenExecute(() -> {
                    HandCrankDynamoBlockEntity reloaded = (HandCrankDynamoBlockEntity) level.getBlockEntity(dynamo);
                    helper.assertTrue(reloaded != before[0], "La BlockEntity n'a pas été recréée");
                    int spin = reloaded.saveWithFullMetadata(level.registryAccess()).getInt("spin_ticks");
                    helper.assertTrue(spin > 0 && spin <= 200, "Rotation relue : " + spin);
                    double heatJ = ((CableBlockEntity) level.getBlockEntity(cable)).heatJ();
                    // Ce qui est relu correspond à ce que valait le câble en partant (à quelques
                    // ticks de refroidissement près), et non à zéro ni à la valeur initiale.
                    double atUnloadJ = ((CableBlockEntity) before[1]).heatJ();
                    helper.assertTrue(atUnloadJ > 0.0 && heatJ >= 0.95 * atUnloadJ && heatJ < INITIAL_HEAT_J,
                            "Chaleur relue : " + heatJ + ", au déchargement : " + atUnloadJ);
                    helper.assertValueEqual(storedFe(level, source), 777, "FE relus");
                    level.setChunkForced(chunk.x, chunk.z, false);
                })
                .thenSucceed();
    }

    /** Récepteur FE en {@code sink}, puis câbles jusqu'au bloc précédant {@code source}. */
    private static void buildLine(ServerLevel level, BlockPos sink, BlockPos source) {
        level.setBlockAndUpdate(sink,
                GridTestKit.machine(ModBlocks.GRID_TO_FE_CONVERTER.get(), Direction.WEST));
        for (BlockPos pos = sink.east(); pos.getX() < source.getX(); pos = pos.east()) {
            level.setBlockAndUpdate(pos, ModBlocks.COPPER_CABLE.get().defaultBlockState());
        }
    }

    private static void clear(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos = from; pos.getX() <= to.getX(); pos = pos.east()) {
            level.removeBlock(pos, false);
        }
    }

    private static boolean isSimulated(ServerLevel level, BlockPos pos) {
        return level.shouldTickBlocksAt(pos) && level.areEntitiesLoaded(ChunkPos.asLong(pos));
    }

    private static int storedFe(ServerLevel level, BlockPos pos) {
        IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, null);
        return storage == null ? -1 : storage.getEnergyStored();
    }
}
