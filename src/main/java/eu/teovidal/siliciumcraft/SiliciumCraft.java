package eu.teovidal.siliciumcraft;


import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import eu.teovidal.siliciumcraft.board.BoardCompiler;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.certification.CertificationService;
import eu.teovidal.siliciumcraft.challenge.ChallengeService;
import eu.teovidal.siliciumcraft.challenge.LeaderboardRequests;
import eu.teovidal.siliciumcraft.cleanroom.CleanRoomManager;
import eu.teovidal.siliciumcraft.datagen.ModDataGenerators;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.network.ModNetworking;
import eu.teovidal.siliciumcraft.network.TerminalPayloadHandlers;
import eu.teovidal.siliciumcraft.progression.BenchService;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.quest.QuestBook;
import eu.teovidal.siliciumcraft.registry.ModArmorMaterials;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModCreativeTabs;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import eu.teovidal.siliciumcraft.registry.ModRecipes;
import eu.teovidal.siliciumcraft.registry.ModSounds;
import eu.teovidal.siliciumcraft.registry.ModTriggers;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Point d'entrée du mod, exécuté côté client <b>et</b> côté serveur.
 *
 * <p>L'annotation {@code @Mod} indique à NeoForge quelle classe instancier au
 * chargement. Sa valeur doit être identique au {@code modId} de
 * {@code META-INF/neoforge.mods.toml} (lui-même alimenté par {@code mod_id}
 * dans {@code gradle.properties}).
 */
@Mod(SiliciumCraft.MODID)
public class SiliciumCraft {

    /** Identifiant du mod : espace de noms de tous nos registres et ressources. */
    public static final String MODID = "siliciumcraft";

    /** Journal commun du mod (SLF4J, fourni par Minecraft). */
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Constructeur appelé une fois par NeoForge au chargement du mod.
     *
     * <p>NeoForge reconnaît certains types de paramètres et les fournit
     * automatiquement : ici {@link IEventBus} (le bus d'évènements du mod) et
     * {@link ModContainer} (la fiche du mod, qui porte ses configurations).
     *
     * <p>Il y a deux bus : celui du mod pour le démarrage (registres, capabilities,
     * datagen) et {@link NeoForge#EVENT_BUS} pour ce qui se passe en jeu (ticks…).
     *
     * @param modEventBus  bus sur lequel s'abonner aux évènements de cycle de vie
     * @param modContainer fiche du mod
     */
    public SiliciumCraft(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.register(modEventBus);
        ModArmorMaterials.register(modEventBus);
        ModItems.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModAttachments.register(modEventBus);
        ModDataComponents.register(modEventBus);
        ModMenus.register(modEventBus);
        ModRecipes.register(modEventBus);
        ModTriggers.register(modEventBus);
        ModSounds.register(modEventBus);
        modContainer.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(ModDataGenerators::gatherData);
        NeoForge.EVENT_BUS.addListener(GridManager::onLevelTick);
        modEventBus.addListener(ModNetworking::register);
        NeoForge.EVENT_BUS.addListener(BenchService.QUEUE::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(BenchService.QUEUE::onServerStopping);
        NeoForge.EVENT_BUS.addListener(ChallengeService.QUEUE::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(ChallengeService.QUEUE::onServerStopping);
        NeoForge.EVENT_BUS.addListener(ChallengeService::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(LeaderboardRequests::onServerTick);
        NeoForge.EVENT_BUS.addListener(LeaderboardRequests::onServerStopping);
        NeoForge.EVENT_BUS.addListener(TerminalPayloadHandlers.ASSEMBLY::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(TerminalPayloadHandlers.ASSEMBLY::onServerStopping);
        NeoForge.EVENT_BUS.addListener(BoardCompiler::onServerStopping);
        NeoForge.EVENT_BUS.addListener(BoardManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(BoardManager::onServerStopping);
        NeoForge.EVENT_BUS.addListener(CleanRoomManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, QuestBook::onServerStarted);
        NeoForge.EVENT_BUS.addListener(QuestBook::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                Milestone.recallInventions(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> CertificationService.SERVER.stop());
    }

    /** Initialisation commune, déclenchée une fois que tous les registres sont remplis. */
    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("SiliciumCraft : initialisation commune");
        QuestBook.install();
    }
}
