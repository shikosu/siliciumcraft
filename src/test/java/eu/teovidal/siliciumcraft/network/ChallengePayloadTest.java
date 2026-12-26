package eu.teovidal.siliciumcraft.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.challenge.LeaderboardView;
import eu.teovidal.siliciumcraft.challenge.PlayerChallenges;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;

/** Aller-retour réseau des paquets du banc de défis, quel que soit l'ordre de chargement des classes. */
public class ChallengePayloadTest {

    private static final String ROOT = "eu.teovidal.siliciumcraft.";
    /** Les classes des défis. Celles qui enregistrent du contenu dans le jeu ne se chargent pas sans lui. */
    private static final List<String> PACKAGES = List.of("sim.challenge", "sim.challenge.reference", "challenge");

    private static <T> void roundTrips(StreamCodec<ByteBuf, T> codec, T sent) {
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, sent);
        assertEquals(sent, codec.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    /** Publique : {@link #anyLoadingOrder} l'appelle à travers un autre chargeur de classes. */
    public static void roundTripAll() {
        BlockPos pos = new BlockPos(1, -2, 3);
        Challenge challenge = ChallengeCatalog.find("alu").orElseThrow();
        PlayerChallenges book = PlayerChallenges.EMPTY.with(challenge, challenge.reference());
        roundTrips(OpenChallengesPayload.STREAM_CODEC, new OpenChallengesPayload(pos, PlayerChallenges.EMPTY));
        roundTrips(OpenChallengesPayload.STREAM_CODEC, new OpenChallengesPayload(pos, book));
        roundTrips(ChallengeResultPayload.STREAM_CODEC, new ChallengeResultPayload(challenge.id(),
                new ChallengeOutcome.Passed(challenge.reference(), Measures.NONE, false, 400), book));
        roundTrips(LeaderboardPayload.STREAM_CODEC, new LeaderboardPayload(new LeaderboardView(challenge.id(),
                List.of(new LeaderboardView.Board(Metric.PARTS, List.of(), 0, List.of(1_246.0))))));
        roundTrips(SubmitChallengePayload.STREAM_CODEC, new SubmitChallengePayload(pos, challenge.id(), 40));
        roundTrips(RequestLeaderboardPayload.STREAM_CODEC, new RequestLeaderboardPayload(pos, challenge.id()));
    }

    @Test
    @DisplayName("Paquets du banc de défis : aller-retour")
    void everyPacketTravels() {
        roundTripAll();
    }

    /**
     * Deux classes dont les champs statiques s'attendent l'une l'autre : la première chargée voit {@code null} chez
     * l'autre, sans erreur. Le jeu charge {@link PlayerChallenges} en premier, les tests non : le défaut n'apparaissait
     * qu'en jeu. Ici chaque classe passe la première à son tour.
     */
    @Test
    @DisplayName("Paquets du banc de défis : aller-retour, quelle que soit la première classe chargée")
    void anyLoadingOrder() throws Exception {
        List<String> firsts = challengeClasses();
        assertFalse(firsts.isEmpty());
        Map<String, String> broken = new TreeMap<>();
        for (String first : firsts) {
            FreshLoader loader = new FreshLoader();
            try {
                Class.forName(first, true, loader);
                loader.loadClass(ChallengePayloadTest.class.getName()).getMethod("roundTripAll").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                Throwable cause = e;
                while (cause.getCause() != null) {
                    cause = cause.getCause();
                }
                broken.put(first, cause.toString());
            }
        }
        assertEquals(Map.of(), broken);
    }

    private static List<String> challengeClasses() throws Exception {
        Path root = Path.of(PlayerChallenges.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> names = new ArrayList<>();
        for (String name : PACKAGES) {
            try (Stream<Path> files = Files.list(root.resolve((ROOT + name).replace('.', '/')))) {
                files.map(file -> file.getFileName().toString()).filter(file -> file.endsWith(".class"))
                        .map(file -> ROOT + name + "." + file.substring(0, file.length() - ".class".length()))
                        .sorted().forEach(names::add);
            }
        }
        return names;
    }

    /** Recharge les classes du mod à neuf ; celles du jeu et des bibliothèques restent communes. */
    private static final class FreshLoader extends ClassLoader {

        FreshLoader() {
            super(ChallengePayloadTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith(ROOT)) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                return loaded != null ? loaded : define(name);
            }
        }

        private Class<?> define(String name) throws ClassNotFoundException {
            try (InputStream file = getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (file == null) {
                    throw new ClassNotFoundException(name);
                }
                byte[] bytes = file.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }
}
