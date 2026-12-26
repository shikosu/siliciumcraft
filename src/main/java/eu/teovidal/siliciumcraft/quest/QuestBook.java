package eu.teovidal.siliciumcraft.quest;

import java.io.IOException;
import java.nio.file.Path;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Le livre de quêtes du mod, lu par FTB Quests s'il est installé (décision D116). Sans lui, rien ne se passe :
 * l'arbre des progrès guide seul le joueur.
 */
public final class QuestBook {

    /** Identifiant du mod qui lit le livre. */
    public static final String READER = "ftbquests";
    /** Dossier du livre dans les données du mod. */
    public static final String FOLDER = "quest_book";

    public static final String WELCOME_KEY = "message.siliciumcraft.quest_book.welcome";
    public static final String OPEN_KEY = "message.siliciumcraft.quest_book.open";
    public static final String OPEN_TIP_KEY = "message.siliciumcraft.quest_book.open.tip";

    /** Commande de FTB Quests, permise à tous les joueurs. */
    private static final String OPEN_COMMAND = "/ftbquests open_book";

    /** Vrai si le livre que lira le serveur est celui du mod. Écrit au chargement du jeu, puis de chaque monde. */
    private static volatile boolean ours;

    private QuestBook() {
        // Classe utilitaire : pas d'instance.
    }

    /** Pose ou met à jour le livre ; au chargement du jeu, donc avant qu'un monde ne le lise. */
    public static void install() {
        if (!ModList.get().isLoaded(READER)) {
            return;
        }
        Path folder = installed();
        try {
            QuestBookFiles.Outcome outcome = files().install();
            ours = outcome != QuestBookFiles.Outcome.KEPT;
            if (ours) {
                SiliciumCraft.LOGGER.info("Livre de quêtes : {}", outcome);
            } else {
                SiliciumCraft.LOGGER.info("Livre de quêtes : {} contient un autre livre, ou le nôtre modifié. Il est "
                        + "laissé tel quel ; supprimez ce dossier pour retrouver celui du mod", folder);
            }
        } catch (IOException e) { // disque plein, dossier protégé : le jeu se passe des quêtes
            SiliciumCraft.LOGGER.error("Livre de quêtes non installé dans {}", folder, e);
        }
    }

    /**
     * Le serveur est prêt, et FTB Quests a lu le livre ({@code EventPriority.HIGH}) : il le réécrirait à la première
     * sauvegarde du monde. On le lui fait faire tout de suite, tant qu'aucun joueur n'a pu le modifier.
     */
    public static void onServerStarted(ServerStartedEvent event) {
        if (!ours) {
            return;
        }
        try {
            ours = files().seal(QuestReader::save);
        } catch (IOException e) { // au pire, le livre passera pour modifié et ne sera plus mis à jour
            SiliciumCraft.LOGGER.error("Livre de quêtes : empreintes non relevées dans {}", installed(), e);
        }
    }

    public static QuestBookFiles files() {
        return new QuestBookFiles(shipped(), installed(),
                installed().resolveSibling(SiliciumCraft.MODID + "_quests.sha256"));
    }

    /** @return le livre tel que le mod le livre, dans son jar */
    public static Path shipped() {
        return ModList.get().getModFileById(SiliciumCraft.MODID).getFile()
                .findResource("data", SiliciumCraft.MODID, FOLDER);
    }

    /** @return le dossier où FTB Quests lit le livre, pour tous les mondes */
    public static Path installed() {
        return FMLPaths.CONFIGDIR.get().resolve(READER).resolve("quests");
    }

    /** @return vrai si FTB Quests est là et lit le livre du mod, que personne n'a modifié */
    public static boolean isInstalled() {
        return ours;
    }

    /** Une fois par joueur et par monde : FTB Quests n'attribue aucune touche à son livre, il faut le montrer. */
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (ours && event.getEntity() instanceof ServerPlayer player
                && !player.getData(ModAttachments.QUEST_BOOK_SHOWN)) {
            player.setData(ModAttachments.QUEST_BOOK_SHOWN, true);
            Component open = Component.translatable(OPEN_KEY).withStyle(style -> style
                    .withColor(ChatFormatting.GOLD).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, OPEN_COMMAND))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                            Component.translatable(OPEN_TIP_KEY))));
            player.sendSystemMessage(Component.translatable(WELCOME_KEY, open));
        }
    }
}
