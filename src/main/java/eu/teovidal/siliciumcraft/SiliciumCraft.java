package eu.teovidal.siliciumcraft;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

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
     * automatiquement : ici {@link IEventBus} (le bus d'évènements du mod).
     * On peut aussi demander un {@code ModContainer}, quand on en aura besoin
     * (par exemple pour déclarer une configuration).
     *
     * @param modEventBus bus sur lequel s'abonner aux évènements de cycle de vie
     */
    public SiliciumCraft(IEventBus modEventBus) {
        modEventBus.addListener(this::commonSetup);
    }

    /** Initialisation commune, déclenchée une fois que tous les registres sont remplis. */
    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("SiliciumCraft : initialisation commune");
    }
}
