package eu.teovidal.siliciumcraft.energy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Range les blocs reliés entre eux en réseaux (composantes connexes), pour l'énergie comme pour les
 * bus. Les blocs ne font que signaler un changement ; {@link #rebuild}, appelée une fois par tick, ne
 * refait que les réseaux touchés.
 *
 * @param <B> bloc de réseau
 * @param <N> réseau ; sa topologie est figée à sa construction
 */
public final class NetworkIndex<B extends BlockEntity, N extends NetworkIndex.Network<B>> {

    /** Un ensemble de blocs tous reliés entre eux. */
    public interface Network<B> {
        List<B> nodes();
    }

    /** Blocs de réseau actuellement chargés. */
    private final Map<BlockPos, B> members = new HashMap<>();
    private final Map<BlockPos, N> networkAt = new HashMap<>();
    private final Set<N> networks = new LinkedHashSet<>();
    /** Positions où un bloc est apparu, a disparu ou a tourné depuis la dernière reconstruction. */
    private final Set<BlockPos> changedPositions = new LinkedHashSet<>();

    public void add(B node) {
        members.put(node.getBlockPos(), node);
        changed(node.getBlockPos());
    }

    public void remove(B node) {
        // Ne retire que CETTE BlockEntity : elle a pu être déjà remplacée à la même position.
        if (members.remove(node.getBlockPos(), node)) {
            changed(node.getBlockPos());
        }
    }

    /** Signale que les raccordements de cette position, ou de ses voisines, ont pu changer. */
    public void changed(BlockPos pos) {
        changedPositions.add(pos);
    }

    public boolean contains(BlockPos pos) {
        return members.containsKey(pos);
    }

    /** @return le réseau de ce bloc ; {@code null} s'il n'est pas encore rattaché */
    public N networkAt(BlockPos pos) {
        return networkAt.get(pos);
    }

    public Collection<N> networks() {
        return Collections.unmodifiableCollection(networks);
    }

    /**
     * Dissout les réseaux touchés par un changement, puis les reconstruit à partir de leurs blocs.
     *
     * @param builder     construit le réseau qui contient un bloc, à partir de tous les blocs chargés
     * @param onDissolved prévenu de chaque réseau qui disparaît, avant toute construction
     * @return les nouveaux réseaux
     */
    public List<N> rebuild(BiFunction<B, Map<BlockPos, B>, N> builder, Consumer<N> onDissolved) {
        if (changedPositions.isEmpty()) {
            return List.of();
        }
        Set<BlockPos> toScan = new LinkedHashSet<>();
        for (BlockPos pos : changedPositions) {
            toScan.add(pos);
            dissolve(networkAt.get(pos), toScan, onDissolved);
            for (Direction side : Direction.values()) {
                dissolve(networkAt.get(pos.relative(side)), toScan, onDissolved);
            }
        }
        changedPositions.clear();

        List<N> built = new ArrayList<>();
        for (BlockPos pos : toScan) {
            B start = members.get(pos);
            if (start == null || networkAt.containsKey(pos)) {
                continue; // bloc disparu, ou déjà atteint depuis un autre point de départ
            }
            N network = builder.apply(start, members);
            networks.add(network);
            network.nodes().forEach(node -> networkAt.put(node.getBlockPos(), network));
            built.add(network);
        }
        return built;
    }

    private void dissolve(N network, Set<BlockPos> toScan, Consumer<N> onDissolved) {
        if (network == null) {
            return;
        }
        networks.remove(network);
        for (B node : network.nodes()) {
            networkAt.remove(node.getBlockPos());
            toScan.add(node.getBlockPos());
        }
        onDissolved.accept(network);
    }
}
