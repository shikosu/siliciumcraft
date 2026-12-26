package eu.teovidal.siliciumcraft.gametest;

import java.util.UUID;
import java.util.function.BooleanSupplier;

import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Joueurs sans client, mais connus du serveur.
 *
 * <p>Comme {@code GameTestHelper.makeMockServerPlayerInLevel}, à une différence près : les canaux de la connexion sont
 * déclarés avant l'entrée dans le monde. Sinon, le premier mod qui envoie un paquet à l'arrivée d'un joueur, comme
 * FTB Quests avec ses textes, fait échouer le test.
 */
final class MockPlayers {

    /** Nom de tous ces joueurs. */
    static final String NAME = "test-player";

    private MockPlayers() {
        // Classe utilitaire : pas d'instance.
    }

    static ServerPlayer join(GameTestHelper helper) {
        return join(helper, () -> false);
    }

    /** @param spectator relu à chaque question : un test peut changer d'avis en route */
    static ServerPlayer join(GameTestHelper helper, BooleanSupplier spectator) {
        CommonListenerCookie cookie = cookie();
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public boolean isSpectator() {
                return spectator.getAsBoolean();
            }

            @Override
            public boolean isCreative() {
                return true;
            }
        };
        return enter(helper, player, cookie);
    }

    /**
     * Un {@code ServerPlayer} tout simple. Architectury prend toute classe dérivée pour un faux joueur, que FTB Quests
     * ignore alors.
     */
    static ServerPlayer joinAsPerson(GameTestHelper helper) {
        CommonListenerCookie cookie = cookie();
        return enter(helper, new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(),
                cookie.clientInformation()), cookie);
    }

    /** Le même joueur se déconnecte, puis revient : il est relu de sa sauvegarde. */
    static ServerPlayer rejoin(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
        return enter(helper, new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(),
                cookie.clientInformation()), cookie);
    }

    private static CommonListenerCookie cookie() {
        return CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), NAME), false);
    }

    private static ServerPlayer enter(GameTestHelper helper, ServerPlayer player, CommonListenerCookie cookie) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }
}
