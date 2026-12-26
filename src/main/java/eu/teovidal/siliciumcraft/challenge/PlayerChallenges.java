package eu.teovidal.siliciumcraft.challenge;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Défis réussis par un joueur, et ses meilleures mesures. Une copie du plan d'un autre y compte : c'est son carnet,
 * pas le classement du serveur. Valeur immuable, remplacée avec {@code setData}.
 *
 * @param passed un record par défi réussi ; les défis d'une autre version du mod y restent
 */
public record PlayerChallenges(Map<String, Progress> passed) {

    /**
     * @param version version du défi au moment des mesures
     * @param best    meilleure valeur de chaque grandeur, chacune avec son circuit
     */
    public record Progress(int version, Measures best) {

        static final Codec<Progress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("version").forGetter(Progress::version),
                ChallengeCodecs.MEASURES.fieldOf("best").forGetter(Progress::best)
        ).apply(instance, Progress::new));
    }

    public static final PlayerChallenges EMPTY = new PlayerChallenges(Map.of());

    /** Un défi illisible est écarté, pas tout le carnet. */
    public static final Codec<PlayerChallenges> CODEC = Codec.unboundedMap(Codec.STRING, Progress.CODEC)
            .promotePartial(error -> SiliciumCraft.LOGGER.error("Défi illisible ignoré : {}", error))
            .xmap(PlayerChallenges::new, PlayerChallenges::passed);

    public static final StreamCodec<ByteBuf, PlayerChallenges> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public PlayerChallenges {
        passed = Map.copyOf(passed);
    }

    /** @return vrai si ce défi a déjà été réussi, même dans une version précédente */
    public boolean hasPassed(Challenge challenge) {
        return passed.containsKey(challenge.id());
    }

    /** @return les records du joueur ; vides si le banc a changé depuis : ils ne se compareraient plus */
    public Measures best(Challenge challenge) {
        Progress progress = passed.get(challenge.id());
        return progress == null || progress.version() != challenge.version() ? Measures.NONE : progress.best();
    }

    /** @return le carnet complété par une réussite */
    public PlayerChallenges with(Challenge challenge, Measures measures) {
        Map<String, Progress> longer = new HashMap<>(passed);
        longer.put(challenge.id(), new Progress(challenge.version(), best(challenge).best(measures)));
        return new PlayerChallenges(longer);
    }

    public boolean hasPassedAll() {
        return ChallengeCatalog.all().stream().allMatch(this::hasPassed);
    }
}
