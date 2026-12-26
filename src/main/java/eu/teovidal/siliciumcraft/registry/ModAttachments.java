package eu.teovidal.siliciumcraft.registry;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.block.display.DisplayWalls;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.challenge.PlayerChallenges;
import eu.teovidal.siliciumcraft.cleanroom.CleanRoomManager;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.network.TerminalSession;
import eu.teovidal.siliciumcraft.progression.PlayerInventions;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Data attachments du mod.
 *
 * <p>Notion NeoForge, <b>data attachment</b> : un objet à nous, accroché à un objet du jeu
 * (monde, chunk, joueur, BlockEntity) sans modifier sa classe. Il vit et meurt avec lui.
 */
public final class ModAttachments {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, SiliciumCraft.MODID);

    /**
     * Réseaux d'énergie d'un monde. Pas de {@code serialize(...)} : rien n'est sauvegardé, les
     * réseaux sont reconstruits à partir des blocs quand leurs chunks sont chargés.
     */
    public static final Supplier<AttachmentType<GridManager>> GRID_MANAGER =
            ATTACHMENT_TYPES.register("grid_manager", () -> AttachmentType.builder(GridManager::new).build());

    /** Cartes en service dans un monde ; comme les réseaux, elles s'inscrivent en se chargeant. */
    public static final Supplier<AttachmentType<BoardManager>> BOARD_MANAGER =
            ATTACHMENT_TYPES.register("board_manager", () -> AttachmentType.builder(BoardManager::new).build());

    /** Panneaux d'afficheurs d'un monde ; non sauvegardés. */
    public static final Supplier<AttachmentType<DisplayWalls>> DISPLAY_WALLS =
            ATTACHMENT_TYPES.register("display_walls", () -> AttachmentType.builder(() -> new DisplayWalls()).build());

    /** Salles blanches d'un monde ; les filtres s'inscrivent en se chargeant. */
    public static final Supplier<AttachmentType<CleanRoomManager>> CLEAN_ROOM_MANAGER =
            ATTACHMENT_TYPES.register("clean_room_manager",
                    () -> AttachmentType.builder(CleanRoomManager::new).build());

    /** Programmes du monde. Rien à sauvegarder ici : ils sont déjà dans leurs propres fichiers. */
    public static final Supplier<AttachmentType<BlobStore>> BLOB_STORE =
            ATTACHMENT_TYPES.register("blob_store", () -> AttachmentType.builder(holder ->
                    BlobStore.open(((ServerLevel) holder).getServer())).build());

    /** Terminal regardé et envoi en cours d'un joueur ; non sauvegardé. */
    public static final Supplier<AttachmentType<TerminalSession>> TERMINAL_SESSION =
            ATTACHMENT_TYPES.register("terminal_session",
                    () -> AttachmentType.builder(() -> new TerminalSession()).build());

    /**
     * Inventions d'un joueur : sauvegardées avec lui, conservées à sa mort, et envoyées à son
     * seul client.
     */
    public static final Supplier<AttachmentType<PlayerInventions>> INVENTIONS =
            ATTACHMENT_TYPES.register("inventions", () -> AttachmentType.builder(() -> PlayerInventions.EMPTY)
                    .serialize(PlayerInventions.CODEC)
                    .copyOnDeath()
                    .sync((holder, to) -> holder == to, PlayerInventions.STREAM_CODEC)
                    .build());

    /**
     * Défis réussis par un joueur et ses records : sauvegardés avec lui, gardés à sa mort. Son client les reçoit du banc
     * de défis, à l'ouverture et après chaque essai.
     */
    public static final Supplier<AttachmentType<PlayerChallenges>> CHALLENGES =
            ATTACHMENT_TYPES.register("challenges", () -> AttachmentType.builder(() -> PlayerChallenges.EMPTY)
                    .serialize(PlayerChallenges.CODEC)
                    .copyOnDeath()
                    .build());

    /**
     * Expérience gagnée au banc de défis et pas encore versée, en points : celle d'un joueur mort pendant l'essai, qui
     * la perdrait avec son corps. Sauvegardée avec lui, et reprise à sa réapparition.
     */
    public static final Supplier<AttachmentType<Integer>> CHALLENGE_EXPERIENCE_OWED =
            ATTACHMENT_TYPES.register("challenge_experience_owed", () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT)
                    .copyOnDeath()
                    .build());

    /** Vrai une fois que le livre de quêtes a été montré à ce joueur ; sauvegardé, et gardé à sa mort. */
    public static final Supplier<AttachmentType<Boolean>> QUEST_BOOK_SHOWN =
            ATTACHMENT_TYPES.register("quest_book_shown", () -> AttachmentType.builder(() -> false)
                    .serialize(Codec.BOOL)
                    .copyOnDeath()
                    .build());

    private ModAttachments() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
