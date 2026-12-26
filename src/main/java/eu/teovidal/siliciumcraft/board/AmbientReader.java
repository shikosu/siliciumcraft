package eu.teovidal.siliciumcraft.board;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.FluidTags;

/**
 * Traduit ce qui entoure une carte en grandeurs physiques pour ses capteurs ({@code docs/08-MONDE.md}).
 * Ne charge aucun chunk.
 */
public final class AmbientReader {

    /**
     * Éclairement de chaque niveau de lumière de Minecraft, de 0 à 15, en lux (valeurs de jeu calées sur des
     * ordres de grandeur réels : 0 le noir, 4 une nuit dégagée ≈ 1 lx, 14 une torche proche ≈ 1 000 lx,
     * 15 le plein jour ≈ 10 000 lx).
     */
    private static final double[] LUX_OF_LIGHT = {
            0.0, 0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 150.0, 250.0, 500.0, 1_000.0, 10_000.0};

    /* Température d'un biome : BASE + PENTE × température du biome (plaine 0,8 : 21 °C ; désert 2 : 45 °C). */
    private static final double BIOME_BASE_C = 5.0;
    private static final double BIOME_SLOPE_C = 20.0;
    /** Température du Nether, où l'eau s'évapore. */
    private static final double NETHER_C = 60.0;
    /** Altitude à partir de laquelle il fait plus froid, et refroidissement par bloc au-delà, en °C. */
    private static final int LAPSE_FROM_Y = 80;
    private static final double LAPSE_C_PER_BLOCK = 0.1;

    /** Portée des blocs chauds ou froids, en blocs ; leur effet est divisé par la distance. */
    private static final int REACH = 2;
    /* Écart de température au contact d'un bloc, en °C. */
    private static final double LAVA_C = 60.0;
    private static final double FIRE_C = 50.0;
    private static final double CAMPFIRE_C = 40.0;
    private static final double MAGMA_C = 30.0;
    private static final double FURNACE_C = 25.0;
    private static final double ICE_C = -15.0;
    private static final double SNOW_C = -8.0;

    private AmbientReader() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return l'éclairement à cet endroit : ciel (selon l'heure et le temps) et blocs lumineux, en lux */
    public static double lux(Level level, BlockPos pos) {
        return luxOfLight(level.getMaxLocalRawBrightness(pos));
    }

    /** @return l'éclairement d'un niveau de lumière de 0 à 15, en lux */
    public static double luxOfLight(int light) {
        return LUX_OF_LIGHT[Mth.clamp(light, 0, LUX_OF_LIGHT.length - 1)];
    }

    /**
     * @return la température à cet endroit, en °C : biome, altitude, puis le bloc le plus chauffant et le bloc
     *         le plus refroidissant à portée
     */
    public static double celsius(Level level, BlockPos pos) {
        double ambientC = level.dimensionType().ultraWarm() ? NETHER_C
                : BIOME_BASE_C + BIOME_SLOPE_C * level.getBiome(pos).value().getBaseTemperature();
        ambientC -= LAPSE_C_PER_BLOCK * Math.max(0, pos.getY() - LAPSE_FROM_Y);
        double warmest = 0.0;
        double coldest = 0.0;
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-REACH, -REACH, -REACH),
                pos.offset(REACH, REACH, REACH))) {
            if (!level.isLoaded(near)) {
                continue;
            }
            int distance = Math.max(1, Math.max(Math.abs(near.getX() - pos.getX()),
                    Math.max(Math.abs(near.getY() - pos.getY()), Math.abs(near.getZ() - pos.getZ()))));
            double effect = heatOf(level.getBlockState(near)) / distance;
            warmest = Math.max(warmest, effect);
            coldest = Math.min(coldest, effect);
        }
        return ambientC + warmest + coldest;
    }

    /** @return l'écart de température au contact de ce bloc, en °C */
    private static double heatOf(BlockState state) {
        if (state.isAir()) {
            return 0.0;
        }
        if (state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.LAVA_CAULDRON)) {
            return LAVA_C;
        }
        if (state.getBlock() instanceof BaseFireBlock) {
            return FIRE_C;
        }
        if (state.getBlock() instanceof CampfireBlock) {
            return state.getValue(CampfireBlock.LIT) ? CAMPFIRE_C : 0.0;
        }
        if (state.getBlock() instanceof AbstractFurnaceBlock) {
            return state.getValue(AbstractFurnaceBlock.LIT) ? FURNACE_C : 0.0;
        }
        if (state.is(Blocks.MAGMA_BLOCK)) {
            return MAGMA_C;
        }
        if (state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)) {
            return ICE_C;
        }
        if (state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SNOW) || state.is(Blocks.POWDER_SNOW)) {
            return SNOW_C;
        }
        return 0.0;
    }
}
