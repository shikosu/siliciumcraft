package eu.teovidal.siliciumcraft.client.sound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.sim.audio.rack.ModuleWorkshop;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackPlayer;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackStatus;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Les racks que l'on entend dans un monde : {@value #MAX_RACKS} au plus, les plus proches d'abord. Possède le fil de
 * calcul, qui n'existe que s'il y a un rack à jouer, et l'atelier, qui garde ses mesures jusqu'au changement de monde.
 * Tout s'appelle depuis le fil du jeu.
 */
final class RackLanes implements AutoCloseable {

    static final int MAX_RACKS = 4;

    private record Near(BlockPos rack, BlockPos speaker, double distance) {
    }

    private final Consumer<RackVoice> starter;
    private final Map<BlockPos, RackLane> lanes = new LinkedHashMap<>();
    @Nullable
    private RackSoundThread soundThread;
    @Nullable
    private ModuleWorkshop workshop;

    /** @param starter fait jouer un son par le jeu */
    RackLanes(Consumer<RackVoice> starter) {
        this.starter = starter;
    }

    /** Choisit les racks à jouer parmi ceux qui sont autour du joueur. Inutile de le faire à chaque tick. */
    void choose(Map<BlockPos, AudioRackView> around, Vec3 ear) {
        List<Near> near = new ArrayList<>();
        around.forEach((rack, view) -> {
            if (view.isPlaying()) {
                RackLane.nearest(view.speakers(), ear).ifPresent(speaker -> {
                    // Un rack qui joue déjà garde sa place face à un autre à peine plus proche.
                    double head = lanes.containsKey(rack) ? RackLane.HYSTERESIS_BLOCKS : 0.0;
                    double distance = Math.sqrt(speaker.getCenter().distanceToSqr(ear)) - head;
                    if (distance < RackVoice.RANGE_BLOCKS) {
                        near.add(new Near(rack.immutable(), speaker, distance));
                    }
                });
            }
        });
        near.sort(Comparator.comparingDouble(Near::distance));
        Set<BlockPos> chosen = new HashSet<>();
        for (Near one : near.subList(0, Math.min(MAX_RACKS, near.size()))) {
            chosen.add(one.rack());
            if (!lanes.containsKey(one.rack()) && lanes.size() < MAX_RACKS) { // sinon, au prochain choix
                lanes.put(one.rack(), open(one));
            }
        }
        lanes.forEach((rack, lane) -> lane.choose(chosen.contains(rack)));
    }

    private RackLane open(Near near) {
        if (soundThread == null) {
            soundThread = new RackSoundThread();
        }
        if (workshop == null) {
            workshop = new ModuleWorkshop();
        }
        return new RackLane(near.rack(), near.speaker(), workshop, soundThread, starter);
    }

    /**
     * @param find    rend le rack à cette place, ou {@code null}
     * @param audible faux si le joueur a mis le volume à zéro
     */
    void tick(Function<BlockPos, AudioRackView> find, Vec3 ear, boolean audible) {
        lanes.forEach((rack, lane) -> lane.tick(find.apply(rack), ear, audible));
        lanes.values().removeIf(lane -> {
            if (lane.isOver()) {
                lane.close();
                return true;
            }
            return false;
        });
        if (lanes.isEmpty()) {
            stopSoundThread(); // l'atelier reste, avec ses mesures : le joueur va souvent revenir
        }
    }

    private void stopSoundThread() {
        if (soundThread != null) {
            soundThread.close();
            soundThread = null;
        }
    }

    void setPaused(boolean paused) {
        if (soundThread != null) {
            soundThread.setPaused(paused);
        }
    }

    /** @return ce que la façade de ce rack montre de son son ; vide s'il ne joue pas pour ce joueur */
    Optional<RackStatus> status(BlockPos rack) {
        return Optional.ofNullable(lanes.get(rack)).map(RackLane::status);
    }

    /** @return le lecteur de ce rack ; vide si on ne l'entend pas */
    Optional<RackPlayer> player(BlockPos rack) {
        return Optional.ofNullable(lanes.get(rack)).map(RackLane::player);
    }

    /** Coupe tout, sans fondu : le monde n'est plus là. Les fils s'arrêtent. */
    @Override
    public void close() {
        lanes.values().forEach(RackLane::close);
        lanes.clear();
        stopSoundThread();
        if (workshop != null) {
            workshop.close();
            workshop = null;
        }
    }
}
