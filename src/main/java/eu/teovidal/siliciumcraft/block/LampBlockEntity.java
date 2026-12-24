package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lampe posée : charge de résistance constante, allumée si elle reçoit assez de puissance.
 *
 * <p>Simplification : un filament réel a une résistance qui monte avec la température ; on
 * garde ici R_eq = U_nom² / P_nom ({@code docs/03-ENERGIE.md}).
 */
public class LampBlockEntity extends GridDeviceBlockEntity {

    /** Tension nominale en volts (ère 0 : 6 à 12 V). */
    private static final double NOMINAL_V = 12.0;

    /** Puissance nominale en watts. */
    private static final double NOMINAL_W = 10.0;

    /** Part de la puissance nominale à partir de laquelle la lampe éclaire (sans unité). */
    private static final double LIT_POWER_FRACTION = 0.5;

    /** R_eq = 12² / 10 = 14,4 Ω. */
    private static final GridTerminal LOAD = GridTerminal.Load.fromRating(NOMINAL_V, NOMINAL_W);

    public LampBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAMP.get(), pos, state);
    }

    @Override
    public GridTerminal terminal() {
        return LOAD;
    }

    @Override
    protected void onGridSolved(double voltageV, double currentA) {
        super.onGridSolved(voltageV, currentA);
        boolean lit = voltageV * currentA >= LIT_POWER_FRACTION * NOMINAL_W;
        BlockState state = getBlockState();
        // isLoaded : pendant le déchargement d'un grand réseau, ce chunk peut déjà être sorti de
        // la zone chargée ; setBlock le ferait alors recharger.
        if (!isRemoved() && level.isLoaded(worldPosition) && state.getValue(LampBlock.LIT) != lit) {
            // UPDATE_CLIENTS : envoie le nouvel état aux joueurs. UPDATE_KNOWN_SHAPE : ne consulte
            // pas les blocs voisins, ce qui chargerait leur chunk si la lampe est au bord de la
            // zone chargée (en contrepartie, un observateur ne voit pas la lampe changer).
            level.setBlock(worldPosition, state.setValue(LampBlock.LIT, lit),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (lit) {
                Milestone.LAMP_LIT.reachedAt(level, worldPosition);
            }
        }
    }
}
