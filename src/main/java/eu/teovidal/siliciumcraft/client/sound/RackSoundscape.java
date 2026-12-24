package eu.teovidal.siliciumcraft.client.sound;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.audio.Channel;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.item.AudioCableItem;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackStatus;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPauseChangeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;

/**
 * Le son des racks de synthé, calculé chez chaque joueur (décision D121, {@code docs/15-AUDIO.md} §8). Relie le jeu à
 * {@link RackLanes} : où est l'oreille, quels racks sont autour, et quand tout s'arrête.
 */
@EventBusSubscriber(modid = SiliciumCraft.MODID, value = Dist.CLIENT)
public final class RackSoundscape {

    private static final int SCAN_PERIOD_TICKS = 5;
    /** Un haut-parleur s'entend de loin, et son rack peut être encore plus loin : à une longueur de câble. */
    private static final double SCAN_BLOCKS =
            RackVoice.RANGE_BLOCKS + AudioCableItem.MAX_LENGTH + RackLane.HYSTERESIS_BLOCKS;

    private static final RackLanes LANES =
            new RackLanes(voice -> Minecraft.getInstance().getSoundManager().play(voice));
    @Nullable
    private static ClientLevel heardLevel;
    private static int ticks;

    private RackSoundscape() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Ce que la façade montre : l'état de chaque module (joue, mesure en cours, refusé) et le niveau de sortie. À appeler
     * depuis le fil du jeu, à chaque image si l'on veut.
     *
     * @return vide si ce joueur n'entend pas ce rack : éteint, trop loin, sans haut-parleur, ou quatre autres plus près
     */
    public static Optional<RackStatus> status(BlockPos rack) {
        return LANES.status(rack);
    }

    /** Le bus d'un rack a changé, à cette date de l'horloge du rack. */
    public static void bus(BlockPos rack, long dateMs, BusWord word) {
        LANES.player(rack).ifPresent(player -> player.bus(dateMs, word));
    }

    /** Un autre joueur a changé de touche, à cette date de sa propre horloge. */
    public static void key(BlockPos rack, int dateMs, RackSignals.Key key) {
        LANES.player(rack).ifPresent(player -> player.key(dateMs, key));
    }

    /** Ce joueur-ci a changé de touche : il s'entend sans attendre le serveur. */
    public static void play(BlockPos rack, RackSignals.Key key) {
        LANES.player(rack).ifPresent(player -> player.play(key));
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != heardLevel) {
            // Autre monde, ou retour au menu : le jeu a déjà coupé tous ses sons.
            LANES.close();
            heardLevel = minecraft.level;
        }
        if (heardLevel == null || minecraft.isPaused()) {
            return;
        }
        Vec3 ear = minecraft.gameRenderer.getMainCamera().getPosition();
        if (++ticks % SCAN_PERIOD_TICKS == 0) {
            LANES.choose(around(heardLevel, ear), ear);
        }
        LANES.tick(pos -> heardLevel.getBlockEntity(pos) instanceof AudioRackView view ? view : null, ear,
                isAudible(minecraft));
    }

    /** Un flux vient de s'ouvrir. Le jeu appelle ceci depuis son fil du son. */
    @SubscribeEvent
    static void onStreamStart(PlayStreamingSourceEvent event) {
        if (event.getSound() instanceof RackVoice voice) {
            Channel channel = event.getChannel();
            voice.connect(event.getEngine().executor, () -> voice.refill(channel));
        }
    }

    /** En pause, le jeu fige les flux ; on cesse aussi de calculer, et le son reprend où il en était. */
    @SubscribeEvent
    static void onPauseChange(ClientPauseChangeEvent.Post event) {
        LANES.setPaused(event.isPaused());
    }

    /** Le jeu coupe un son dont le volume est à zéro : inutile d'en ouvrir un. */
    private static boolean isAudible(Minecraft minecraft) {
        return minecraft.options.getSoundSourceVolume(SoundSource.MASTER) > 0.0F
                && minecraft.options.getSoundSourceVolume(SoundSource.RECORDS) > 0.0F;
    }

    private static Map<BlockPos, AudioRackView> around(ClientLevel level, Vec3 ear) {
        Map<BlockPos, AudioRackView> racks = new HashMap<>();
        int fromX = SectionPos.blockToSectionCoord(ear.x - SCAN_BLOCKS);
        int toX = SectionPos.blockToSectionCoord(ear.x + SCAN_BLOCKS);
        int fromZ = SectionPos.blockToSectionCoord(ear.z - SCAN_BLOCKS);
        int toZ = SectionPos.blockToSectionCoord(ear.z + SCAN_BLOCKS);
        for (int chunkX = fromX; chunkX <= toX; chunkX++) {
            for (int chunkZ = fromZ; chunkZ <= toZ; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk != null) {
                    chunk.getBlockEntities().forEach((pos, entity) -> {
                        if (entity instanceof AudioRackView view) {
                            racks.put(pos, view);
                        }
                    });
                }
            }
        }
        return racks;
    }
}
