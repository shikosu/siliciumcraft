package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.sim.grid.CableSpec;

/** Câble de puissance de 6 mm² : plus épais, il se raccorde au câble de cuivre comme à lui-même. */
public class PowerCableBlock extends CableBlock {

    public static final MapCodec<PowerCableBlock> CODEC = simpleCodec(PowerCableBlock::new);

    /** Demi-largeur en blocs : 5/16, soit une section de 10×10 pixels. */
    private static final float APOTHEM = 5.0F / 16.0F;

    public PowerCableBlock(Properties properties) {
        super(CableSpec.COPPER_6_MM2, APOTHEM, properties);
    }

    @Override
    protected MapCodec<PowerCableBlock> codec() {
        return CODEC;
    }
}
