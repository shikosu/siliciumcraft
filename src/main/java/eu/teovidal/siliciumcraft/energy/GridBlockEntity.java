package eu.teovidal.siliciumcraft.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Base commune de tout élément du réseau posé dans le monde.
 *
 * <p>Notion NeoForge, <b>BlockEntity</b> : un {@code Block} est partagé par toutes ses
 * poses et ne stocke rien ; une {@code BlockEntity} est au contraire un objet créé pour
 * <i>chaque</i> bloc posé. C'est là que vivent les données propres à une position, ici la
 * dernière tension et le dernier courant calculés. Le jeu la sauvegarde avec son chunk.
 *
 * <p>Cette classe s'inscrit auprès du {@link GridManager} quand le bloc apparaît (pose ou
 * chargement du chunk) et s'en retire quand il disparaît (casse ou déchargement). Le
 * réseau ne contient donc jamais de bloc situé dans un chunk déchargé.
 */
public abstract class GridBlockEntity extends BlockEntity {

    private double voltageV;
    private double currentA;
    private long solveCount;

    protected GridBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** @return dernière tension calculée par rapport à la masse, en volts */
    public final double voltageV() {
        return voltageV;
    }

    /**
     * @return dernier courant calculé, en ampères : courant traversant pour un câble, débité
     *         pour une source (négatif si elle en absorbe), absorbé pour une charge
     */
    public final double currentA() {
        return currentA;
    }

    /** @return nombre de résultats de calcul reçus depuis le chargement (tests et diagnostic) */
    public final long solveCount() {
        return solveCount;
    }

    /** Enregistre le résultat du solveur. */
    protected final void setMeasurement(double newVoltageV, double newCurrentA) {
        this.voltageV = newVoltageV;
        this.currentA = newCurrentA;
        solveCount++;
    }

    /**
     * Marque le chunk à sauvegarder, sans le retenir en mémoire. {@code setChanged()} et
     * {@code Level.blockEntityChanged} passent par {@code getChunkAt}, qui pose un ticket de
     * chargement : appelé à chaque tick, il empêcherait le chunk d'un appareil actif de jamais se
     * décharger. {@code getChunkNow} ne renvoie que ce qui est déjà là, sans ticket.
     */
    protected final void markChunkUnsaved() {
        if (level instanceof ServerLevel serverLevel) {
            LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(
                    SectionPos.blockToSectionCoord(worldPosition.getX()),
                    SectionPos.blockToSectionCoord(worldPosition.getZ()));
            if (chunk != null) {
                chunk.setUnsaved(true);
            }
        }
    }

    final boolean connectsTo(Direction side) {
        return GridConnectable.canConnect(getBlockState(), side);
    }

    /**
     * Appelée par NeoForge au premier tick après la pose ou le chargement. Elle l'est aussi
     * côté client, d'où le test : seul le serveur ({@code ServerLevel}) calcule le réseau.
     */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            GridManager.get(serverLevel).add(this);
        }
    }

    /** Appelée quand le bloc est cassé, mais aussi quand son chunk est déchargé. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel serverLevel) {
            GridManager.get(serverLevel).remove(this);
        }
    }

    /**
     * Appelée quand l'état change sans que le bloc change (orientation, lampe allumée…).
     * Le réseau n'est reconstruit que si les prises ont bougé.
     */
    @Override
    @SuppressWarnings("deprecation") // dépréciée pour l'appel, pas pour la redéfinition
    public void setBlockState(BlockState newState) {
        BlockState oldState = getBlockState();
        super.setBlockState(newState);
        if (level instanceof ServerLevel serverLevel && portsMoved(oldState, newState)) {
            invalidateCapabilities(); // la prise FE d'un convertisseur a tourné avec lui
            GridManager.get(serverLevel).topologyChanged(worldPosition);
        }
    }

    private static boolean portsMoved(BlockState oldState, BlockState newState) {
        for (Direction side : Direction.values()) {
            if (GridConnectable.canConnect(oldState, side) != GridConnectable.canConnect(newState, side)) {
                return true;
            }
        }
        return false;
    }
}
