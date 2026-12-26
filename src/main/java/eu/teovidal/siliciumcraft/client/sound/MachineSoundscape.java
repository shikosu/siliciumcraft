package eu.teovidal.siliciumcraft.client.sound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.sound.MachineSound;
import eu.teovidal.siliciumcraft.sound.VoiceBudget;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Bruit de fond de l'atelier et de l'usine, calculé chez le joueur seulement : le serveur montre déjà quelles
 * machines travaillent (propriété {@code lit}), il n'a rien à envoyer de plus.
 *
 * <p>Quatre fois par seconde, on relève les machines en marche autour du joueur, on garde les plus proches
 * ({@link VoiceBudget}), et chacune reçoit une voix ({@link MachineVoice}).
 */
@EventBusSubscriber(modid = SiliciumCraft.MODID, value = Dist.CLIENT)
public final class MachineSoundscape {

    private static final int SCAN_PERIOD_TICKS = 5;
    private static final VoiceBudget BUDGET = new VoiceBudget(2, 10);
    private static final int MAX_RANGE_BLOCKS = maxRange();

    private static final Map<Source, MachineVoice> VOICES = new HashMap<>();
    @Nullable
    private static ClientLevel heardLevel;
    private static int ticks;

    /** Une machine qui travaille : la même machine qui change de bruit devient une autre source. */
    private record Source(MachineSound sound, BlockPos pos) {
    }

    private record Heard(Source source, Vec3 at, double distanceSqr) {
    }

    private MachineSoundscape() {
        // Classe utilitaire : pas d'instance.
    }

    private static int maxRange() {
        int range = 0;
        for (MachineSound sound : MachineSound.values()) {
            range = Math.max(range, sound.rangeBlocks());
        }
        return range;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != heardLevel) {
            // Autre monde, ou retour au menu : le jeu a déjà coupé tous ses sons.
            VOICES.clear();
            heardLevel = minecraft.level;
        }
        if (heardLevel == null || minecraft.isPaused() || ++ticks % SCAN_PERIOD_TICKS != 0) {
            return;
        }
        update(minecraft, heardLevel);
    }

    private static void update(Minecraft minecraft, ClientLevel level) {
        Vec3 ear = minecraft.gameRenderer.getMainCamera().getPosition();
        Set<Source> chosen = new HashSet<>();
        for (Heard heard : BUDGET.choose(around(level, ear), one -> one.source().sound(), Heard::distanceSqr)) {
            chosen.add(heard.source());
        }
        VOICES.values().removeIf(MachineVoice::isStopped);
        VOICES.forEach((source, voice) -> {
            if (!chosen.contains(source)) {
                voice.leave();
            }
        });
        for (Source source : chosen) {
            MachineVoice playing = VOICES.get(source);
            if (playing != null && minecraft.getSoundManager().isActive(playing)) {
                playing.stay();
                continue;
            }
            // Pas encore de voix, ou une voix coupée de force : le joueur a rechargé les ressources, par exemple.
            MachineVoice voice = new MachineVoice(source.sound(), source.pos().asLong(), () -> position(level, source));
            VOICES.put(source, voice);
            minecraft.getSoundManager().play(voice);
        }
    }

    /** Toutes les machines en marche à portée d'oreille. */
    private static List<Heard> around(ClientLevel level, Vec3 ear) {
        List<Heard> heard = new ArrayList<>();
        int fromX = SectionPos.blockToSectionCoord(ear.x - MAX_RANGE_BLOCKS);
        int toX = SectionPos.blockToSectionCoord(ear.x + MAX_RANGE_BLOCKS);
        int fromZ = SectionPos.blockToSectionCoord(ear.z - MAX_RANGE_BLOCKS);
        int toZ = SectionPos.blockToSectionCoord(ear.z + MAX_RANGE_BLOCKS);
        for (int chunkX = fromX; chunkX <= toX; chunkX++) {
            for (int chunkZ = fromZ; chunkZ <= toZ; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk != null) {
                    chunk.getBlockEntities().values().forEach(entity -> listen(level, entity, ear, heard));
                }
            }
        }
        return heard;
    }

    private static void listen(ClientLevel level, BlockEntity entity, Vec3 ear, List<Heard> heard) {
        MachineSound.of(entity.getBlockState()).ifPresent(sound -> {
            Source source = new Source(sound, entity.getBlockPos());
            Vec3 at = position(level, source);
            double distanceSqr = at.distanceToSqr(ear);
            if (distanceSqr < sound.rangeBlocks() * sound.rangeBlocks()) {
                heard.add(new Heard(source, at, distanceSqr));
            }
        });
    }

    /** @return d'où vient le son : le chariot de plafond s'éloigne de sa station */
    private static Vec3 position(ClientLevel level, Source source) {
        Vec3 center = source.pos().getCenter();
        return source.sound() == MachineSound.HOIST
                && level.getBlockEntity(source.pos()) instanceof HoistDockBlockEntity dock
                ? center.add(dock.view(0).offset()) : center;
    }
}
