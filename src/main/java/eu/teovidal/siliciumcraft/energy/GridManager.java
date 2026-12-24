package eu.teovidal.siliciumcraft.energy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import eu.teovidal.siliciumcraft.ServerConfig;
import eu.teovidal.siliciumcraft.block.CableBlockEntity;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Tous les réseaux d'énergie d'un monde (une dimension). Il en existe un par
 * {@link ServerLevel}, donc uniquement côté serveur.
 *
 * <p>Il est rangé <i>dans</i> le {@code ServerLevel} sous forme de data attachment (voir
 * {@link ModAttachments}) et non dans une table statique : quand le monde est déchargé, il
 * disparaît avec lui et rien ne reste en mémoire.
 *
 * <p>Les blocs ne font que <b>signaler</b> un changement ; tout le calcul a lieu en une
 * fois à la fin du tick ({@link #tick}). Charger un chunk de 500 câbles provoque ainsi une
 * seule reconstruction, et un monde où rien ne change ne coûte rien.
 */
public final class GridManager {

    /** Durée d'un tick de jeu, en secondes (20 ticks par seconde). */
    public static final double TICK_S = 0.05;

    private final NetworkIndex<GridBlockEntity, GridNetwork> index = new NetworkIndex<>();
    /** Réseaux dont une source ou une charge a varié. */
    private final Set<GridNetwork> networksToSolve = new LinkedHashSet<>();

    /** @return le gestionnaire de ce monde, créé au premier appel */
    public static GridManager get(ServerLevel level) {
        return level.getData(ModAttachments.GRID_MANAGER);
    }

    /** Abonné au bus de jeu dans le constructeur du mod ; déclenché à la fin de chaque tick d'un monde. */
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            get(level).tick(level);
        }
    }

    /**
     * @return vrai si le bloc à cette position fait partie des blocs de réseau chargés (pour
     *         les tests et le diagnostic)
     */
    public boolean isTracked(BlockPos pos) {
        return index.contains(pos);
    }

    // ---- Signalements des blocs ------------------------------------------------

    void add(GridBlockEntity node) {
        index.add(node);
    }

    void remove(GridBlockEntity node) {
        index.remove(node);
    }

    void topologyChanged(BlockPos pos) {
        index.changed(pos);
    }

    void valuesChanged(BlockPos pos) {
        GridNetwork network = index.networkAt(pos);
        if (network != null) { // sinon l'appareil n'est pas encore rattaché : il sera résolu avec son réseau
            networksToSolve.add(network);
        }
    }

    // ---- Travail de fin de tick --------------------------------------------------

    private void tick(ServerLevel level) {
        rebuildChangedNetworks();
        for (GridNetwork network : index.networks()) {
            if (network.supplyChanged()) {
                networksToSolve.add(network);
            }
        }
        solvePendingNetworks();
        // « /tick freeze » arrête les machines : la chaleur doit s'arrêter aussi.
        if (level.tickRateManager().runsNormally()) {
            updateCableHeat(level, ServerConfig.CABLE_OVERHEAT.get());
        }
    }

    private void rebuildChangedNetworks() {
        Set<BlockPos> failedBefore = new HashSet<>();
        List<GridNetwork> built = index.rebuild(GridNetwork::new, dissolved -> {
            networksToSolve.remove(dissolved);
            if (dissolved.failureLogged()) {
                dissolved.nodes().forEach(node -> failedBefore.add(node.getBlockPos()));
            }
        });
        for (GridNetwork network : built) {
            networksToSolve.add(network);
            if (network.nodes().stream().anyMatch(node -> failedBefore.contains(node.getBlockPos()))) {
                network.setFailureLogged(true); // panne déjà journalisée : ne pas la répéter
            }
        }
    }

    private void solvePendingNetworks() {
        if (networksToSolve.isEmpty()) {
            return;
        }
        // Copie : allumer une lampe modifie le monde, ce qui peut signaler d'autres changements.
        // Ils seront traités au tick suivant, donc pas de boucle sans fin dans un même tick.
        List<GridNetwork> pending = List.copyOf(networksToSolve);
        networksToSolve.clear();
        pending.forEach(GridNetwork::solve);
    }

    /** @param overheat option du serveur ; désactivée, les câbles ne font que refroidir */
    private void updateCableHeat(ServerLevel level, boolean overheat) {
        List<CableBlockEntity> melting = new ArrayList<>();
        List<CircuitBreakerBlockEntity> tripping = new ArrayList<>();
        for (GridNetwork network : index.networks()) {
            CableBlockEntity cable = network.updateHeat(TICK_S, overheat, tripping);
            if (cable != null) {
                melting.add(cable);
            }
        }
        // Après le parcours : ouvrir un disjoncteur change la topologie, reconstruite au tick suivant.
        tripping.forEach(CircuitBreakerBlockEntity::trip);
        for (CableBlockEntity cable : melting) {
            // Hors de la zone simulée, rien ne se casse : retirer le bloc préviendrait ses
            // voisins, ce qui peut recharger un chunk en cours de déchargement.
            if (level.shouldTickBlocksAt(cable.getBlockPos())) {
                melt(level, cable.getBlockPos());
            }
        }
    }

    /** Détruit un câble sans rien lâcher, avec fumée et grésillement. */
    private static void melt(ServerLevel level, BlockPos pos) {
        final int SMOKE_PARTICLES = 20;
        final double SPREAD_BLOCKS = 0.2;
        final double SMOKE_SPEED = 0.02;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                SMOKE_PARTICLES, SPREAD_BLOCKS, SPREAD_BLOCKS, SPREAD_BLOCKS, SMOKE_SPEED);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.4F);
        level.removeBlock(pos, false);
    }
}
