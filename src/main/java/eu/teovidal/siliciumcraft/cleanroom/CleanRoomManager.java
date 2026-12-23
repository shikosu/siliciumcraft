package eu.teovidal.siliciumcraft.cleanroom;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.sim.silicon.CleanAir;
import eu.teovidal.siliciumcraft.sim.silicon.RoomScanner;
import eu.teovidal.siliciumcraft.sim.silicon.ScanScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Salles blanches d'un monde, rangées dedans comme le {@code GridManager}. Les filtres s'inscrivent en se
 * chargeant ; chacun fait détecter la pièce où il souffle.
 *
 * <p>Coût par tick : au plus {@link #SCAN_CELLS_PER_TICK} cases lues pour tout le serveur (les parois sont
 * revérifiées toutes les {@link #RESCAN_TICKS}), les portes des salles connues, et une mise à jour de l'air
 * par seconde.
 */
public final class CleanRoomManager {

    /** Cases lues par tick, pour tous les mondes réunis. */
    public static final int SCAN_CELLS_PER_TICK = 512;
    /** Délai avant de revérifier une salle ou de réessayer après un échec, en ticks. */
    private static final int RESCAN_TICKS = 40;
    /**
     * Délai de secours d'une vérification lancée : si son filtre disparaît avant la fin, un autre la
     * relance après ce temps.
     */
    private static final int LOST_SCAN_TICKS = 600;
    /** Période de mise à jour de l'air, en ticks : une seconde. */
    private static final int AIR_UPDATE_TICKS = 20;
    private static final double AIR_UPDATE_S = 1.0;

    private final Map<BlockPos, CleanRoomFilterBlockEntity> filters = new LinkedHashMap<>();
    /** Dictionnaire case → salle : {@link #roomAt} est à coût constant. */
    private final Map<RoomScanner.Pos, Room> index = new HashMap<>();
    private final Set<Room> rooms = new LinkedHashSet<>();
    /** Seul celui du monde principal sert : le budget est commun au serveur. */
    private final ScanScheduler<CleanRoomFilterBlockEntity> scheduler = new ScanScheduler<>();

    public static CleanRoomManager get(ServerLevel level) {
        return level.getData(ModAttachments.CLEAN_ROOM_MANAGER);
    }

    public void add(CleanRoomFilterBlockEntity filter) {
        filters.put(filter.getBlockPos(), filter);
    }

    public void remove(CleanRoomFilterBlockEntity filter) {
        filters.remove(filter.getBlockPos(), filter);
    }

    @Nullable
    Room roomAt(BlockPos pos) {
        return rooms.isEmpty() ? null : index.get(cell(pos));
    }

    private static RoomScanner.Pos cell(BlockPos pos) {
        return new RoomScanner.Pos(pos.getX(), pos.getY(), pos.getZ());
    }

    /** @return ce que sait le filtre de sa pièce, pour le message au joueur */
    public RoomStatus status(CleanRoomFilterBlockEntity filter) {
        Room room = roomAt(filter.frontPos());
        if (room != null) {
            return new RoomStatus(RoomScanner.Result.ENCLOSED, room.particlesPerM3, room.volume.size(), room.leaks);
        }
        return new RoomStatus(filter.lastFailure(), CleanAir.OPEN_AIR_PER_M3, 0, 0);
    }

    /** Abonné au bus de jeu : fin de chaque tick du serveur. */
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!server.tickRateManager().runsNormally()) {
            return;
        }
        int now = server.getTickCount();
        ScanScheduler<CleanRoomFilterBlockEntity> scheduler = get(server.overworld()).scheduler;
        scheduler.removeIf(CleanRoomFilterBlockEntity::isRemoved);
        for (ServerLevel level : server.getAllLevels()) {
            get(level).requestScans(level, scheduler, now);
        }
        scheduler.tick(SCAN_CELLS_PER_TICK, (filter, scanner) -> {
            if (!filter.isRemoved() && filter.getLevel() instanceof ServerLevel level) {
                get(level).finished(filter, scanner, scheduler, now);
            }
        });
        for (ServerLevel level : server.getAllLevels()) {
            get(level).tickAir(level, now);
        }
    }

    private void requestScans(ServerLevel level, ScanScheduler<CleanRoomFilterBlockEntity> scheduler, int now) {
        for (CleanRoomFilterBlockEntity filter : filters.values()) {
            if (filter.scanPending()) {
                continue;
            }
            Room room = roomAt(filter.frontPos());
            if (room == null ? now >= filter.nextScanTick() : now >= room.nextScanTick) {
                if (room != null) {
                    // Un seul filtre par salle relance la vérification.
                    room.nextScanTick = now + LOST_SCAN_TICKS;
                }
                filter.setScanPending(true);
                scheduler.add(filter, cell(filter.frontPos()), new WorldProbe(level));
            }
        }
    }

    private void finished(CleanRoomFilterBlockEntity filter, RoomScanner scanner,
                          ScanScheduler<CleanRoomFilterBlockEntity> scheduler, int now) {
        filter.setScanPending(false);
        filter.setNextScanTick(now + RESCAN_TICKS);
        if (scanner.result() != RoomScanner.Result.ENCLOSED) {
            filter.setLastFailure(scanner.result());
            Room room = index.get(scanner.start());
            // Seule une pièce ouverte ou trop grande salit l'air. Un chunk manquant, ou un bloc posé devant
            // ce filtre, laisse la concentration sauvegardée.
            boolean contaminated = scanner.result() == RoomScanner.Result.OPEN
                    || scanner.result() == RoomScanner.Result.TOO_LARGE;
            if (contaminated) {
                filter.setParticlesPerM3(CleanAir.OPEN_AIR_PER_M3);
            }
            if (room == null) {
                return;
            }
            if (scanner.result() == RoomScanner.Result.UNLOADED) {
                // Un chunk déchargé ne change pas : la salle reste ce qu'elle était.
                room.nextScanTick = now + RESCAN_TICKS;
            } else if (scanner.result() == RoomScanner.Result.BLOCKED && hasOtherFilter(room, filter)) {
                // La case bouchée quitte la salle ; un autre filtre revérifie tout de suite le reste.
                index.remove(scanner.start(), room);
                room.nextScanTick = now;
            } else {
                dissolve(room, scanner.result(), contaminated, now);
            }
            return;
        }
        Room room = new Room(scanner, initialParticles(scanner.volume()), now + RESCAN_TICKS);
        Set<Room> replaced = new LinkedHashSet<>();
        for (RoomScanner.Pos pos : room.volume) {
            Room old = index.get(pos);
            if (old != null) {
                replaced.add(old);
            }
        }
        replaced.forEach(old -> {
            keepOpenTicks(old, room);
            forget(old);
        });
        rooms.add(room);
        room.volume.forEach(pos -> index.put(pos, room));
        for (CleanRoomFilterBlockEntity other : filtersIn(room)) {
            other.setLastFailure(RoomScanner.Result.SCANNING);
            other.setParticlesPerM3(room.particlesPerM3);
        }
        // Les autres filtres de la pièce n'ont plus besoin de leur propre balayage.
        scheduler.removeIf(other -> {
            boolean covered = other.getLevel() == filter.getLevel() && room.volume.contains(cell(other.frontPos()));
            if (covered) {
                other.setScanPending(false);
            }
            return covered;
        });
    }

    /** La vérification ne doit pas faire oublier le temps d'ouverture des portes déjà relevé. */
    private static void keepOpenTicks(Room old, Room room) {
        for (int i = 0; i < old.openTicks.length; i++) {
            int same = room.doorways.indexOf(old.doorways.get(i));
            if (same >= 0) {
                room.openTicks[same] = old.openTicks[i];
            }
        }
    }

    /**
     * Air d'une salle qui vient d'être détectée. Si elle recouvre des salles connues, leurs particules
     * sont conservées et les cases nouvelles apportent de l'air libre ; sinon (chargement du monde), on
     * reprend la valeur sauvegardée par les filtres.
     */
    private double initialParticles(Set<RoomScanner.Pos> volume) {
        double particles = 0;
        int known = 0;
        for (RoomScanner.Pos pos : volume) {
            Room old = index.get(pos);
            if (old != null) {
                particles += old.particlesPerM3;
                known++;
            }
        }
        if (known > 0) {
            return (particles + (volume.size() - known) * CleanAir.OPEN_AIR_PER_M3) / volume.size();
        }
        return filters.values().stream().filter(filter -> volume.contains(cell(filter.frontPos())))
                .mapToDouble(CleanRoomFilterBlockEntity::particlesPerM3).average()
                .orElse(CleanAir.OPEN_AIR_PER_M3);
    }

    private List<CleanRoomFilterBlockEntity> filtersIn(Room room) {
        return filters.values().stream().filter(filter -> room.volume.contains(cell(filter.frontPos()))).toList();
    }

    private boolean hasOtherFilter(Room room, CleanRoomFilterBlockEntity blocked) {
        BlockPos blockedPos = blocked.frontPos();
        return filters.values().stream().map(CleanRoomFilterBlockEntity::frontPos)
                .anyMatch(front -> !front.equals(blockedPos) && roomAt(front) == room);
    }

    private void dissolve(Room room, RoomScanner.Result reason, boolean contaminated, int now) {
        for (CleanRoomFilterBlockEntity filter : filtersIn(room)) {
            filter.setLastFailure(reason);
            filter.setNextScanTick(now + RESCAN_TICKS);
            if (contaminated) {
                filter.setParticlesPerM3(CleanAir.OPEN_AIR_PER_M3);
            }
        }
        forget(room);
    }

    private void forget(Room room) {
        rooms.remove(room);
        room.volume.forEach(pos -> index.remove(pos, room));
    }

    /** Relève les portes à chaque tick, met l'air à jour chaque seconde. */
    private void tickAir(ServerLevel level, int now) {
        if (now % AIR_UPDATE_TICKS == 0) {
            List.copyOf(filters.values()).forEach(CleanRoomFilterBlockEntity::updateLit);
        }
        if (rooms.isEmpty()) {
            return;
        }
        WorldProbe probe = new WorldProbe(level);
        for (Room room : rooms) {
            for (int i = 0; i < room.openTicks.length; i++) {
                if (probe.cell(room.doorways.get(i).door()) == RoomScanner.Cell.OPEN_DOOR) {
                    room.openTicks[i]++;
                }
            }
        }
        if (now % AIR_UPDATE_TICKS == 0) {
            updateAir(level);
        }
    }

    private void updateAir(ServerLevel level) {
        Map<Room, Double> filterFlows = new HashMap<>();
        for (CleanRoomFilterBlockEntity filter : filters.values()) {
            Room room = roomAt(filter.frontPos());
            if (room != null) {
                filterFlows.merge(room, filter.airFlowM3PerS(), Double::sum);
            }
        }
        // Une salle qui n'a plus de filtre n'est plus suivie.
        List.copyOf(rooms).stream().filter(room -> !filterFlows.containsKey(room)).forEach(this::forget);

        Map<Room, Double> personSources = new HashMap<>();
        for (ServerPlayer player : level.players()) {
            Room room = roomAt(player.blockPosition());
            if (room == null) {
                room = roomAt(BlockPos.containing(player.getEyePosition()));
            }
            if (room != null && !player.isSpectator()) {
                double emitted = CleanAir.PERSON_PARTICLES_PER_S
                        * (CleanSuit.isComplete(player) ? CleanAir.SUIT_PASS_FRACTION : 1.0);
                personSources.merge(room, emitted, Double::sum);
            }
        }

        // Toutes les nouvelles valeurs sont calculées avant d'être écrites : le résultat ne dépend pas
        // de l'ordre des salles.
        List<Room> ordered = new ArrayList<>(rooms);
        double[] next = new double[ordered.size()];
        for (int i = 0; i < next.length; i++) {
            Room room = ordered.get(i);
            double leakFlow = room.leaks * CleanAir.LEAK_FLOW_M3_PER_S;
            double flow = filterFlows.get(room) + leakFlow;
            double source = room.volumeM3() * CleanAir.ROOM_PARTICLES_PER_M3_S
                    + personSources.getOrDefault(room, 0.0) + leakFlow * CleanAir.OPEN_AIR_PER_M3;
            for (int door = 0; door < room.openTicks.length; door++) {
                double doorFlow = CleanAir.DOOR_CELL_FLOW_M3_PER_S * room.openTicks[door] / AIR_UPDATE_TICKS;
                room.openTicks[door] = 0;
                Room other = index.get(room.doorways.get(door).far());
                flow += doorFlow;
                source += doorFlow * (other == null ? CleanAir.OPEN_AIR_PER_M3 : other.particlesPerM3);
            }
            next[i] = CleanAir.evolve(room.particlesPerM3, room.volumeM3(), source, flow, AIR_UPDATE_S);
        }
        for (int i = 0; i < next.length; i++) {
            ordered.get(i).particlesPerM3 = next[i];
        }
        for (CleanRoomFilterBlockEntity filter : filters.values()) {
            Room room = roomAt(filter.frontPos());
            if (room != null) {
                filter.setParticlesPerM3(room.particlesPerM3);
            }
        }
    }
}
