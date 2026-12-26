package eu.teovidal.siliciumcraft.block;

import com.mojang.serialization.MapCodec;

import eu.teovidal.siliciumcraft.sim.grid.CableSpec;

import eu.teovidal.siliciumcraft.energy.GridConnectable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;

/**
 * Câble de cuivre de 1,5 mm² (et base du câble de puissance, voir {@link PowerCableBlock}).
 *
 * <p>Ses bras servent à l'affichage et à la collision ; le calcul électrique, lui, est fait par le
 * réseau ({@code GridNetwork}) à partir de la même règle de raccordement.
 *
 * <p>Notion Minecraft, <b>BlockState</b> : un bloc et une valeur pour chacune de ses
 * propriétés. Toutes les combinaisons sont créées au démarrage (ici 2⁶ = 64) et un monde
 * ne stocke que leur numéro. {@code setValue} ne modifie donc rien : il renvoie un autre
 * état déjà existant, comme un {@code with} de C#.
 */
public class CableBlock extends ArmedCableBlock implements GridConnectable {

    /** Codec exigé par le jeu pour décrire le bloc en JSON ; aucun champ propre à ajouter. */
    public static final MapCodec<CableBlock> CODEC = simpleCodec(CableBlock::new);

    /** Demi-largeur du câble en blocs : 3/16, soit une section de 6×6 pixels. */
    private static final float APOTHEM = 3.0F / 16.0F;

    private final CableSpec spec;

    public CableBlock(Properties properties) {
        this(CableSpec.COPPER_1_5_MM2, APOTHEM, properties);
    }

    /** @param apothem demi-largeur du câble, en blocs */
    protected CableBlock(CableSpec spec, float apothem, Properties properties) {
        super(apothem, properties);
        this.spec = spec;
    }

    /** @return section et courant maximal de ce câble */
    public CableSpec spec() {
        return spec;
    }

    @Override
    protected MapCodec<? extends CableBlock> codec() {
        return CODEC;
    }

    /** Un câble se raccorde par toutes ses faces. */
    @Override
    public boolean connectsToGrid(BlockState state, Direction side) {
        return true;
    }

    @Override
    protected boolean reaches(Direction side, BlockState neighbour) {
        return neighbour.getBlock() instanceof GridConnectable block
                && block.showsCableArm(neighbour, side.getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CableBlockEntity(pos, state);
    }
}
