package eu.teovidal.siliciumcraft.challenge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.Leaderboard;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

/**
 * Classements du serveur, un par défi, enregistrés avec le monde principal.
 *
 * <p>La sauvegarde d'un classement porte la version de son défi. Un classement d'un défi inconnu, ou d'une version plus
 * récente, est gardé tel quel et réécrit : revenir un moment à une version précédente du mod ne l'efface pas. Celui
 * d'une version plus ancienne est abandonné, car ses mesures viennent d'un autre banc.
 */
public final class ChallengeRegistry extends SavedData {

    static final String FILE = SiliciumCraft.MODID + "_challenges";
    private static final String LIST_KEY = "challenges";
    private static final String ID_KEY = "id";
    private static final String VERSION_KEY = "version";
    private static final String RECORDS_KEY = "records";
    private static final String KNOWN_KEY = "known";
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<String, Leaderboard> boards = new HashMap<>();
    /** Classements que cette version du mod ne sait pas lire. */
    private final List<CompoundTag> foreign = new ArrayList<>();

    ChallengeRegistry() {
    }

    public static ChallengeRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ChallengeRegistry::new, ChallengeRegistry::load), FILE);
    }

    Leaderboard board(Challenge challenge) {
        return boards.computeIfAbsent(challenge.id(), id -> new Leaderboard());
    }

    /** Inscrit la réussite d'un joueur. */
    public Leaderboard.Outcome submit(Challenge challenge, ServerPlayer player, Measures measures, String signature) {
        setDirty();
        return board(challenge).submit(player.getUUID(), player.getGameProfile().getName(), measures, signature,
                System.currentTimeMillis());
    }

    /** Efface le classement d'un défi. Pour les GameTests, dont le monde survit d'un lancement à l'autre. */
    public void forget(Challenge challenge) {
        boards.remove(challenge.id());
        setDirty();
    }

    /** @return le classement tel que ce joueur a le droit de le voir */
    public LeaderboardView view(Challenge challenge, ServerPlayer player) {
        return LeaderboardView.of(challenge, board(challenge), player.getUUID());
    }

    // ---- Sauvegarde ----------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Challenge challenge : ChallengeCatalog.all()) {
            Leaderboard board = boards.get(challenge.id());
            if (board == null || board.known().isEmpty()) {
                continue;
            }
            CompoundTag saved = new CompoundTag();
            saved.putString(ID_KEY, challenge.id());
            saved.putInt(VERSION_KEY, challenge.version());
            CompoundTag records = new CompoundTag();
            for (Metric metric : challenge.metrics()) {
                records.put(metric.name(), write(ChallengeCodecs.ENTRY, board.entries(metric)));
            }
            saved.put(RECORDS_KEY, records);
            saved.put(KNOWN_KEY, write(ChallengeCodecs.KNOWN, board.known()));
            list.add(saved);
        }
        list.addAll(foreign);
        tag.put(LIST_KEY, list);
        return tag;
    }

    private static <T> ListTag write(Codec<T> codec, Iterable<T> values) {
        ListTag list = new ListTag();
        values.forEach(value -> codec.encodeStart(NbtOps.INSTANCE, value)
                .resultOrPartial(error -> LOGGER.error("Record non écrit : {}", error)).ifPresent(list::add));
        return list;
    }

    static ChallengeRegistry load(CompoundTag tag, HolderLookup.Provider registries) {
        ChallengeRegistry registry = new ChallengeRegistry();
        for (Tag entry : tag.getList(LIST_KEY, Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) entry;
            Optional<Challenge> known = ChallengeCatalog.find(saved.getString(ID_KEY));
            int version = saved.getInt(VERSION_KEY);
            if (known.isEmpty() || version > known.get().version()) {
                registry.foreign.add(saved.copy());
            } else if (version < known.get().version()) {
                LOGGER.info("Le banc du défi {} a changé : son ancien classement est abandonné", known.get().id());
            } else {
                registry.read(known.get(), saved);
            }
        }
        return registry;
    }

    /** Un record illisible est ignoré, pas le classement. */
    private void read(Challenge challenge, CompoundTag saved) {
        Leaderboard board = board(challenge);
        CompoundTag records = saved.getCompound(RECORDS_KEY);
        for (Metric metric : challenge.metrics()) {
            board.restore(metric, read(ChallengeCodecs.ENTRY, records.getList(metric.name(), Tag.TAG_COMPOUND)));
        }
        board.restoreKnown(read(ChallengeCodecs.KNOWN, saved.getList(KNOWN_KEY, Tag.TAG_COMPOUND)));
    }

    private static <T> List<T> read(Codec<T> codec, ListTag list) {
        List<T> values = new ArrayList<>();
        for (Tag entry : list) {
            codec.parse(NbtOps.INSTANCE, entry)
                    .resultOrPartial(error -> LOGGER.warn("Record illisible, ignoré : {}", error))
                    .ifPresent(values::add);
        }
        return values;
    }
}
