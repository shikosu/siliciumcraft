package eu.teovidal.siliciumcraft.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.AudioPeripheralBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlock;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlockEntity;
import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ArmStatus;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorSorterBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.cleanroom.CleanRooms;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioBench;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.example.DrumDrawings;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSource;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmResult;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ExampleProgram;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.silicon.CleanAir;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Outil de développement, hors du mod livré : bâtit la carte de démonstration, un monde plat où chaque usine du guide,
 * chaque montage de synthé et chaque ordinateur est posé sur un quadrillage d'un mètre. Lancé par
 * {@code tools/carte/carte.sh} ; la propriété {@code carte.mode} vaut {@code generer} ou {@code verifier}.
 */
@EventBusSubscriber(modid = SiliciumCraft.MODID)
public final class CarteUsines {

    private static final String MODE = System.getProperty("carte.mode", "");
    private static final Path DOSSIER = Path.of(System.getProperty("carte.dossier", "."));
    private static final UUID AUTEUR = new UUID(0, 1);

    /** Première couche d'air du monde plat, et couche du sol. */
    private static final int AIR_Y = -60;
    private static final int SOL_Y = AIR_Y - 1;
    /** Entre deux montages d'une rangée : la place du panneau, à l'ouest de chacun. */
    private static final int ECART_X = 10;
    /** Entre deux rangées : bordure, cote et allée. */
    private static final int ALLEE_Z = 8;
    private static final int RECHARGES = 2;
    private static final int CASES_TONNEAU = 27;
    private static final int TONNEAUX = 3;
    private static final int TICKS_DE_REPOS = 100;
    /** Vitesse de la vérification, en ticks par seconde : le serveur va aussi vite qu'il peut. */
    private static final int SPRINT_TICKS = 40_000;

    /** Un fichier par famille de montages, à côté de celui-ci. Leurs rangées suivent celles de {@code carte.json}. */
    private static final List<FamilleDeMontages> FAMILLES = List.of(new MontagesMachines(), new MontagesEnergie(),
            new MontagesCapteurs(), new MontagesBancs());
    /** Pour la mise au point : seulement ces plans, séparés par des virgules. Vide : toute la carte. */
    private static final Set<String> SEULEMENT = Set.copyOf(java.util.Arrays.stream(
            System.getProperty("carte.seulement", "").split(",")).filter(id -> !id.isBlank()).toList());

    private static final Map<String, Integer> CASES = cases();
    /** Contenus qui ne s'usent pas : un seul exemplaire dans le coffre de recharge. */
    private static final Set<String> DURABLES = Set.of("plan", "stencil", "masks", "chipplan", "plan_ram",
            "contact_aligner");

    /** Un montage posé : coin du plan dans le monde et rectangle occupé au sol, en cases du monde. */
    private record Site(String id, JsonObject fiche, JsonObject plan, BlockPos origine, int minX, int maxX, int minZ,
                        int maxZ, int hauteur, int blocs) {

        int largeur() {
            return maxX - minX + 1;
        }

        int profondeur() {
            return maxZ - minZ + 1;
        }

        int aire() {
            return largeur() * profondeur();
        }

        String nom() {
            return fiche.get("nom").getAsString();
        }

        BlockPos at(JsonElement element) {
            return pos(origine, element);
        }
    }

    private static final List<Site> SITES = new ArrayList<>();
    /** Titre de chaque rangée posée, du sud vers le nord. */
    private static final List<String> TITRES = new ArrayList<>();
    /** Titres des rangées de {@code carte.json}, dans l'ordre. */
    private static final List<String> TITRES_DES_USINES = List.of("bases, centrale, atelier, ligne de surface",
            "lignes traversante et complète, composants", "silicium, salle blanche", "synthés, échecs, cube 3D");
    private static int ticks = -1;
    private static final Map<String, Integer> FINIS = new TreeMap<>();
    /** Étape en cours de chaque montage, et tick où elle a commencé. */
    private static final Map<String, Integer> ETAPES = new HashMap<>();
    private static final Map<String, Integer> DEBUTS = new HashMap<>();
    /** Mots différents reçus par le rack du séquenceur depuis que RUN est à 1, sans aucun fil inconnu. */
    private static final Set<BusWord> MOTS = new HashSet<>();
    private static final int NOTES_DU_SEQUENCEUR = 8;
    /** Défauts du dernier lot arrivé au testeur de l'usine de puces : la salle blanche doit les faire baisser. */
    private static int defauts = -1;

    private CarteUsines() {
    }

    // ---- Déroulement ------------------------------------------------------------------------------------

    @SubscribeEvent
    static void started(ServerStartedEvent event) throws Exception {
        if (MODE.isEmpty()) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        placer(level);
        for (Site site : SITES) {
            forcer(level, site, true);
        }
        if (MODE.equals("generer")) {
            regler(event.getServer(), level);
            dessinerSol(level);
            for (Site site : SITES) {
                batir(level, site);
                habiller(level, site);
            }
            galerie(level);
            accueil(level);
            say("bâti");
        } else {
            level.getServer().tickRateManager().requestGameToSprint(SPRINT_TICKS);
        }
        ticks = 0;
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (ticks < 0) {
            return;
        }
        ticks++;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        if (MODE.equals("generer")) {
            if (ticks == TICKS_DE_REPOS) {
                for (Site site : SITES) {
                    forcer(level, site, false);
                }
                level.setDayTime(6000);
                server.saveEverything(false, true, true);
                say("monde enregistré");
                ticks = -1;
                server.halt(false);
            }
            return;
        }
        if (verifier(level) || ticks >= SPRINT_TICKS) {
            SITES.forEach(site -> {
                if (!FINIS.containsKey(site.id())) {
                    say("ECHEC " + site.id() + " : " + etat(level, site));
                }
            });
            say("BILAN " + FINIS.size() + " / " + SITES.size() + " montages en marche");
            ticks = -1;
            server.halt(false);
        }
    }

    private static void say(String line) {
        System.out.println("CARTE " + line);
    }

    // ---- Plan de la carte -------------------------------------------------------------------------------

    private static JsonObject lire(String fichier) throws IOException {
        return JsonParser.parseString(Files.readString(DOSSIER.resolve(fichier))).getAsJsonObject();
    }

    /** Rangées de {@code carte.json}, puis une ou plusieurs par famille ({@code rangees/<famille>.json}). */
    private static List<JsonArray> rangees() throws IOException {
        List<JsonArray> toutes = new ArrayList<>();
        List<String> titres = new ArrayList<>(TITRES_DES_USINES);
        lire("carte.json").getAsJsonArray("rangees").forEach(ligne -> toutes.add(ligne.getAsJsonArray()));
        for (FamilleDeMontages famille : FAMILLES) {
            for (JsonElement ligne : lire("rangees/" + famille.nom() + ".json").getAsJsonArray("rangees")) {
                toutes.add(ligne.getAsJsonArray());
                titres.add(famille.titre());
            }
        }
        List<JsonArray> gardees = new ArrayList<>();
        for (int i = 0; i < toutes.size(); i++) {
            JsonArray ligne = toutes.get(i);
            JsonArray gardee = new JsonArray();
            ligne.forEach(fiche -> {
                if (SEULEMENT.isEmpty() || SEULEMENT.contains(fiche.getAsJsonObject().get("plan").getAsString())) {
                    gardee.add(fiche);
                }
            });
            if (!gardee.isEmpty()) {
                gardees.add(gardee);
                TITRES.add(titres.get(i));
            }
        }
        return gardees;
    }

    /** Range les montages : les rangées vont du sud (z = 0) vers le nord, centrées sur x = 0. */
    private static void placer(ServerLevel level) throws IOException {
        int avant = -ALLEE_Z;
        for (JsonArray ligne : rangees()) {
            List<Site> rangee = new ArrayList<>();
            int longueur = -ECART_X;
            for (JsonElement fiche : ligne) {
                Site site = mesurer(level, fiche.getAsJsonObject());
                rangee.add(site);
                longueur += ECART_X + site.largeur();
            }
            int x = -(longueur - ECART_X) / 2;
            int fond = 0;
            for (Site site : rangee) {
                int dx = x - site.minX();
                int dz = avant - site.maxZ();
                SITES.add(new Site(site.id(), site.fiche(), site.plan(), site.origine().offset(dx, 0, dz),
                        site.minX() + dx, site.maxX() + dx, site.minZ() + dz, site.maxZ() + dz, site.hauteur(),
                        site.blocs()));
                x += site.largeur() + ECART_X;
                fond = Math.max(fond, site.profondeur());
            }
            avant -= fond + ALLEE_Z;
        }
        SITES.forEach(site -> say("PLAN " + site.id() + " " + site.largeur() + "x" + site.profondeur() + " h="
                + site.hauteur() + " blocs=" + site.blocs() + " x=" + site.minX() + ".." + site.maxX() + " z="
                + site.minZ() + ".." + site.maxZ()));
    }

    /** Emprise d'un plan posé en (0, 0), machines de plusieurs cases comprises. */
    private static Site mesurer(ServerLevel level, JsonObject fiche) throws IOException {
        String id = fiche.get("plan").getAsString();
        JsonObject plan = lire("plans/" + id + ".json");
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        Set<BlockPos> cells = new HashSet<>();
        for (JsonElement element : plan.getAsJsonArray("blocks")) {
            JsonObject block = element.getAsJsonObject();
            cells.addAll(cells(BlockPos.ZERO, block, state(block)));
            if (!block.has("room")) {
                minY = Math.min(minY, block.getAsJsonArray("at").get(1).getAsInt());
            }
        }
        for (BlockPos cell : cells) {
            minX = Math.min(minX, cell.getX());
            maxX = Math.max(maxX, cell.getX());
            minZ = Math.min(minZ, cell.getZ());
            maxZ = Math.max(maxZ, cell.getZ());
            maxY = Math.max(maxY, cell.getY());
        }
        // Le sol de la salle blanche n'est pas posé (voir batir) ; les ajouts de la fiche le sont.
        int ground = minY;
        int occupied = (int) cells.stream().filter(cell -> cell.getY() >= ground).count()
                + (fiche.has("ajouts") ? fiche.getAsJsonArray("ajouts").size() : 0);
        return new Site(id, fiche, plan, new BlockPos(0, AIR_Y - minY, 0), minX, maxX, minZ, maxZ, maxY - minY + 1,
                occupied);
    }

    private static void forcer(ServerLevel level, Site site, boolean on) {
        for (int cx = site.minX() - 2 >> 4; cx <= site.maxX() + 2 >> 4; cx++) {
            for (int cz = site.minZ() - 2 >> 4; cz <= site.maxZ() + 2 >> 4; cz++) {
                level.setChunkForced(cx, cz, on);
                level.getChunk(cx, cz);
            }
        }
    }

    /** Plein jour, pas de monstres, créatif, commandes permises. */
    private static void regler(MinecraftServer server, ServerLevel level) throws Exception {
        GameRules rules = level.getGameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, server);
        rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, server);
        rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, server);
        rules.getRule(GameRules.RULE_SPAWN_RADIUS).set(0, server);
        level.setWeatherParameters(1_000_000, 0, false, false);
        level.setDayTime(6000);
        level.setDefaultSpawnPos(new BlockPos(0, AIR_Y, 3), 0.0F);
        // Un serveur dédié interdit les commandes dans level.dat : on les permet pour la partie solo.
        Object data = server.getWorldData();
        Field field = data.getClass().getDeclaredField("settings");
        field.setAccessible(true);
        LevelSettings old = (LevelSettings) field.get(data);
        field.set(data, new LevelSettings(lire("carte.json").get("titre").getAsString(), old.gameType(), false,
                old.difficulty(), true, old.gameRules(), old.getDataConfiguration()));
    }

    // ---- Décor : sol, cotes, panneaux ----------------------------------------------------------------------

    private static void sol(ServerLevel level, int x, int z, Block block) {
        level.setBlock(new BlockPos(x, SOL_Y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Allées grises, bordure jaune, et un damier dont chaque case fait 1 m². */
    private static void dessinerSol(ServerLevel level) {
        int west = SITES.stream().mapToInt(Site::minX).min().orElseThrow() - ECART_X;
        int east = SITES.stream().mapToInt(Site::maxX).max().orElseThrow() + 5;
        int north = SITES.stream().mapToInt(Site::minZ).min().orElseThrow() - 5 - 4 * GALERIE_PAS;
        for (int x = west; x <= east; x++) {
            for (int z = north; z <= 16; z++) {
                sol(level, x, z, Blocks.SMOOTH_STONE);
            }
        }
        for (Site site : SITES) {
            for (int x = site.minX() - 1; x <= site.maxX() + 1; x++) {
                for (int z = site.minZ() - 1; z <= site.maxZ() + 1; z++) {
                    boolean edge = x < site.minX() || x > site.maxX() || z < site.minZ() || z > site.maxZ();
                    sol(level, x, z, edge ? Blocks.YELLOW_CONCRETE
                            : (x - site.minX() + z - site.minZ()) % 2 == 0 ? Blocks.WHITE_CONCRETE
                            : Blocks.LIGHT_GRAY_CONCRETE);
                }
            }
        }
    }

    /** Texte flottant (entité {@code text_display}). */
    private static void texte(ServerLevel level, double x, double y, double z, float yaw, float pitch, double scale,
                              String billboard, String align, int width, int background, Component text) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:text_display");
        tag.putString("text", Component.Serializer.toJson(text, level.registryAccess()));
        tag.putString("billboard", billboard);
        tag.putString("alignment", align);
        tag.putInt("line_width", width);
        tag.putInt("background", background);
        tag.putFloat("view_range", 2.0F);
        CompoundTag light = new CompoundTag();
        light.putInt("sky", 15);
        light.putInt("block", 15);
        tag.put("brightness", light);
        CompoundTag transform = new CompoundTag();
        transform.put("translation", floats(0, 0, 0));
        transform.put("scale", floats(scale, scale, scale));
        transform.put("left_rotation", floats(0, 0, 0, 1));
        transform.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", transform);
        var entity = EntityType.loadEntityRecursive(tag, level, made -> {
            made.moveTo(x, y, z, yaw, pitch);
            return made;
        });
        if (entity == null || !level.addFreshEntity(entity)) {
            throw new IllegalStateException("texte refusé : " + text.getString());
        }
    }

    private static ListTag floats(double... values) {
        ListTag list = new ListTag();
        for (double value : values) {
            list.add(FloatTag.valueOf((float) value));
        }
        return list;
    }

    private static void repere(ServerLevel level, BlockPos at, String text) {
        texte(level, at.getX() + 0.5, at.getY() + 1.35, at.getZ() + 0.5, 0, 0, 0.7, "center", "center", 200,
                0xC0202020, Component.literal("§e" + text + "\n§e▼"));
    }

    /** Titre, cotes au sol, panneau d'emploi, repères et tonneau de recharge d'un montage. */
    private static void habiller(ServerLevel level, Site site) {
        double middleX = (site.minX() + site.maxX() + 1) / 2.0;
        double middleZ = (site.minZ() + site.maxZ() + 1) / 2.0;
        String size = site.largeur() + " × " + site.profondeur() + " = " + site.aire() + " m²";
        texte(level, middleX, AIR_Y + site.hauteur() + 1.6, middleZ, 0, 0, 1.8, "vertical", "center", 400, 0xB0101010,
                Component.literal("§l" + site.nom() + "\n§e" + size));
        texte(level, middleX, AIR_Y + 0.03, site.maxZ() + 3.3, 0, -90, 2.0, "fixed", "center", 400, 0,
                Component.literal("§0§l← " + site.largeur() + " blocs →"));
        texte(level, site.maxX() + 3.3, AIR_Y + 0.03, middleZ, -90, -90, 2.0, "fixed", "center", 400, 0,
                Component.literal("§0§l← " + site.profondeur() + " blocs →"));

        StringBuilder panel = new StringBuilder("§6§l" + site.nom() + "§r\n§bEmprise : " + size + "\n§bHauteur : "
                + site.hauteur() + (site.hauteur() == 1 ? " bloc · " : " blocs · ") + site.blocs() + " cases occupées§r");
        int step = 1;
        for (JsonElement line : site.fiche().getAsJsonArray("texte")) {
            panel.append("\n§e").append(step++).append(".§f ").append(line.getAsString());
        }
        double panelX = site.minX() - 4.5;
        texte(level, panelX, AIR_Y + 1.2, site.maxZ() + 0.5, 0, 0, 0.75, "fixed", "left", 300, 0xE0102030,
                Component.literal(panel.toString()));

        List<ItemStack> refill = recharge(site);
        if (refill.size() > TONNEAUX * CASES_TONNEAU) {
            throw new IllegalStateException(site.id() + " : " + refill.size() + " piles, trop pour les tonneaux");
        }
        for (int first = 0, barrel = 0; first < refill.size(); first += CASES_TONNEAU, barrel++) {
            BlockPos at = BlockPos.containing(panelX - 1 + barrel, AIR_Y, site.maxZ());
            level.setBlock(at, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP),
                    Block.UPDATE_ALL);
            Container container = (Container) level.getBlockEntity(at);
            for (int slot = 0; slot < CASES_TONNEAU && first + slot < refill.size(); slot++) {
                container.setItem(slot, refill.get(first + slot));
            }
            container.setChanged();
        }

        for (JsonElement element : site.plan().getAsJsonArray("blocks")) {
            JsonObject block = element.getAsJsonObject();
            BlockPos at = site.at(block.get("at"));
            switch (block.get("id").getAsString()) {
                case "siliciumcraft:circuit_breaker" -> repere(level, at, "Disjoncteur");
                case "siliciumcraft:supervision_station" -> repere(level, at, "Poste : bouton ▶");
                default -> {
                }
            }
        }
        if (site.plan().has("phases")) {
            Set<BlockPos> outputs = new HashSet<>();
            for (JsonElement phase : site.plan().getAsJsonArray("phases")) {
                if (phase.getAsJsonObject().has("expect")) {
                    phase.getAsJsonObject().getAsJsonArray("expect").forEach(expect ->
                            outputs.add(site.at(expect.getAsJsonObject().get("at"))));
                }
            }
            outputs.forEach(at -> repere(level, at, "Sortie"));
        }
        if (site.fiche().has("repere")) {
            site.fiche().getAsJsonArray("repere").forEach(mark ->
                    repere(level, site.at(mark.getAsJsonArray().get(0)), mark.getAsJsonArray().get(1).getAsString()));
        }
    }

    /** De quoi recommencer : deux fois les matières du plan, une fois ce qui ne s'use pas, et du charbon s'il en faut. */
    private static List<ItemStack> recharge(Site site) {
        List<ItemStack> list = new ArrayList<>();
        boolean fuel = false;
        if (site.fiche().has("plus")) {
            site.fiche().getAsJsonArray("plus").forEach(spec -> list.add(stack(spec.getAsString())));
        }
        for (JsonElement element : site.plan().getAsJsonArray("blocks")) {
            JsonObject block = element.getAsJsonObject();
            if (block.get("id").getAsString().equals("siliciumcraft:combustion_generator")) {
                fuel = true;
                continue;
            }
            if (!block.has("fill")) {
                continue;
            }
            for (JsonElement entry : block.getAsJsonArray("fill")) {
                String spec = entry.getAsJsonArray().get(1).getAsString();
                String name = spec.startsWith("@") ? spec.substring(1).split("[:*]")[0]
                        : spec.substring(spec.indexOf(':') + 1).split("\\*")[0];
                boolean lasting = DURABLES.contains(name);
                for (int i = 0; i < (lasting ? 1 : RECHARGES); i++) {
                    list.add(stack(spec));
                }
            }
        }
        if (fuel) {
            list.addFirst(new ItemStack(Blocks.COAL_BLOCK, 64));
        }
        return list;
    }

    // ---- Accueil et galerie ----------------------------------------------------------------------------

    private static final int GALERIE_PAS = 5;
    private static final int GALERIE_COLONNES = 18;
    private static final double ECHELLE_TABLEAU = 0.75;
    /** Du centre de l'accueil au centre de chaque moitié du tableau. */
    private static final double DEMI_TABLEAU_X = 11.0;
    private static final double TABLEAU_Z = 9.0;
    /** Chaque moitié est tournée vers le point d'arrivée, en degrés. */
    private static final float ANGLE_TABLEAU = 45;

    /** Tableau des superficies, face au point d'arrivée. */
    private static void accueil(ServerLevel level) throws IOException {
        List<Site> sorted = new ArrayList<>(SITES);
        sorted.sort(java.util.Comparator.comparingInt(Site::aire).reversed());
        // Un nouveau joueur arrive tourné vers le sud : le mode d'emploi lui fait face, les usines sont dans son dos.
        int half = (sorted.size() + 1) / 2;
        int total = sorted.stream().mapToInt(Site::aire).sum();
        tableau(level, DEMI_TABLEAU_X, 180 - ANGLE_TABLEAU, sorted.subList(0, half), "");
        tableau(level, -DEMI_TABLEAU_X, 180 + ANGLE_TABLEAU, sorted.subList(half, sorted.size()),
                "§b§lTotal\n§b§l" + total + " m²");
        double z = 10.5;
        texte(level, 0.5, AIR_Y + 4.4, z, 180, 0, 1.4, "fixed", "center", 500, 0xE0102030, Component.literal(
                "§6§l" + lire("carte.json").get("titre").getAsString() + "\n§f" + sorted.size()
                        + " montages · 1 case du damier = 1 bloc = 1 m²"));
        texte(level, 3.4, AIR_Y + 1.0, z, 180, 0, 0.8, "fixed", "left", 210, 0xE0102030, Component.literal(
                "§6§lMode d'emploi§r"
                        + "\n§e1.§f Tout est éteint : ferme les disjoncteurs d'un montage, s'il en a, pour le démarrer."
                        + "\n§e2.§f Suis le panneau à gauche de chaque montage."
                        + "\n§e3.§f Le tonneau au pied du panneau contient de quoi recommencer."
                        + "\n§e4.§f Double-saut pour voler : les surfaces se lisent mieux d'en haut."));
        StringBuilder rows = new StringBuilder("§6§lDemi-tour : tout est derrière toi§r");
        for (int i = 0; i < TITRES.size(); i++) {
            int last = i;
            while (last + 1 < TITRES.size() && TITRES.get(last + 1).equals(TITRES.get(i))) {
                last++;
            }
            rows.append("\n§e").append(i + 1).append(i == 0 ? "re" : "e").append(last > i ? " et " + (last + 1) + "e" : "")
                    .append(" :§f ").append(TITRES.get(i));
            i = last;
        }
        texte(level, -2.4, AIR_Y + 1.0, z, 180, 0, 0.8, "fixed", "left", 210, 0xE0102030,
                Component.literal(rows.append("\n§eAu fond :§f chaque bloc du mod, seul").toString()));
    }

    /** Une moitié du tableau d'accueil, tournée vers le joueur ; {@code foot} finit la colonne des aires. */
    private static void tableau(ServerLevel level, double x, float yaw, List<Site> sites, String foot) {
        StringBuilder names = new StringBuilder("§6§lMontage");
        StringBuilder sizes = new StringBuilder("§6§lEmprise");
        StringBuilder areas = new StringBuilder("§6§lAire");
        StringBuilder heights = new StringBuilder("§6§lHauteur");
        for (Site site : sites) {
            names.append("\n§f").append(site.nom());
            sizes.append("\n§f").append(site.largeur()).append(" × ").append(site.profondeur());
            areas.append("\n§e").append(site.aire()).append(" m²");
            heights.append("\n§f").append(site.hauteur()).append(site.hauteur() == 1 ? " bloc" : " blocs");
        }
        double[] offset = {2.6, -0.4, -2.0, -3.6};
        // Vecteur qui va vers la gauche du lecteur.
        double leftX = -Math.cos(Math.toRadians(yaw));
        double leftZ = -Math.sin(Math.toRadians(yaw));
        StringBuilder[] columns = {names, sizes, areas, heights};
        for (int i = 0; i < columns.length; i++) {
            // Le texte grandit vers le haut : des lignes vides gardent les titres des deux moitiés à la même hauteur.
            int lines = sites.size() + 1;
            String[] end = foot.isEmpty() || columns[i] != areas ? new String[0] : foot.split("\n");
            for (String line : end) {
                columns[i].append('\n').append(line);
            }
            for (int line = lines + end.length; line < (SITES.size() + 1) / 2 + 3; line++) {
                columns[i].append("\n ");
            }
            texte(level, x + 0.5 + leftX * offset[i], AIR_Y + 0.6, TABLEAU_Z + leftZ * offset[i], yaw, 0,
                    ECHELLE_TABLEAU, "fixed", i == 0 ? "left" : "center", 400, 0xE0102030,
                    Component.literal(columns[i].toString()));
        }
    }

    /** Au nord : chaque bloc du mod posé seul, avec son nom et sa taille. */
    private static void galerie(ServerLevel level) {
        int z = SITES.stream().mapToInt(Site::minZ).min().orElseThrow() - ALLEE_Z;
        texte(level, 0.5, AIR_Y + 4, z + 2.5, 0, 0, 1.6, "vertical", "center", 400, 0xB0101010,
                Component.literal("§lGalerie : chaque bloc du mod, seul"));
        List<Block> blocks = BuiltInRegistries.BLOCK.stream()
                .filter(block -> BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(SiliciumCraft.MODID))
                .filter(block -> block.asItem() != net.minecraft.world.item.Items.AIR).toList();
        int x0 = -GALERIE_COLONNES * GALERIE_PAS / 2;
        int column = 0;
        int row = 0;
        for (Block block : blocks) {
            int cells = CASES.getOrDefault(BuiltInRegistries.BLOCK.getKey(block).toString(), 1);
            BlockPos at = new BlockPos(x0 + column * GALERIE_PAS, AIR_Y, z - row * GALERIE_PAS);
            BlockState state = block.defaultBlockState();
            Property<?> facing = block.getStateDefinition().getProperty("facing");
            if (facing != null && facing.getPossibleValues().contains(Direction.SOUTH)) {
                state = with(state, facing, "south");
            }
            List<BlockPos> placed = cells(at, cells, state);
            // Une machine longue part vers l'ouest ou l'est selon sa façade : on la garde dans sa case.
            int shift = at.getX() - 1 - placed.stream().mapToInt(BlockPos::getX).min().orElseThrow();
            for (int part = 0; part < cells; part++) {
                BlockPos cell = placed.get(part).offset(shift, 0, 0);
                sol(level, cell.getX(), cell.getZ(), Blocks.LIGHT_BLUE_CONCRETE);
                level.setBlock(cell, block instanceof AssemblyMachineBlock
                        ? state.setValue(AssemblyMachineBlock.PART, part) : state,
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            texte(level, at.getX() - 0.5 + (cells - 1) / 2.0, AIR_Y + 1.5, at.getZ() + 0.5, 0, 0, 0.6, "vertical",
                    "center", 150, 0xB0101010, Component.empty().append(block.getName())
                            .append(Component.literal("\n§e" + cells + " × 1")));
            if (++column == GALERIE_COLONNES) {
                column = 0;
                row++;
            }
        }
        say("galerie : " + blocks.size() + " blocs");
    }

    // ---- Construction d'un plan -------------------------------------------------------------------------

    private static Map<String, Integer> cases() {
        Map<String, Integer> map = new HashMap<>();
        for (AssemblyKind kind : AssemblyKind.values()) {
            map.put(SiliciumCraft.MODID + ":" + kind.getSerializedName(), kind.cells());
        }
        return map;
    }

    private static BlockPos pos(BlockPos origin, JsonElement element) {
        JsonArray a = element.getAsJsonArray();
        return origin.offset(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    private static BlockState state(JsonObject block) {
        ResourceLocation id = ResourceLocation.parse(block.get("id").getAsString());
        if (!BuiltInRegistries.BLOCK.containsKey(id)) {
            throw new IllegalStateException("bloc inconnu " + block);
        }
        Block type = BuiltInRegistries.BLOCK.get(id);
        BlockState state = type.defaultBlockState();
        if (block.has("facing")) {
            state = with(state, type.getStateDefinition().getProperty("facing"), block.get("facing").getAsString());
        }
        if (block.has("props")) {
            for (Map.Entry<String, JsonElement> prop : block.getAsJsonObject("props").entrySet()) {
                state = with(state, type.getStateDefinition().getProperty(prop.getKey()), prop.getValue().getAsString());
            }
        }
        // Tout est éteint au départ : rien ne se vide avant que le joueur soit là.
        return type instanceof CircuitBreakerBlock ? state.setValue(CircuitBreakerBlock.CLOSED, false) : state;
    }

    private static List<BlockPos> cells(BlockPos at, int cells, BlockState state) {
        List<BlockPos> list = new ArrayList<>();
        for (int part = 0; part < cells; part++) {
            list.add(cells == 1 ? at : at.relative(AssemblyMachineBlock.flow(state), part));
        }
        return list;
    }

    private static List<BlockPos> cells(BlockPos origin, JsonObject block, BlockState state) {
        int cells = CASES.getOrDefault(block.get("id").getAsString(), 1);
        List<BlockPos> list = new ArrayList<>();
        run(origin, block).forEach(at -> list.addAll(cells(at, cells, state)));
        return list;
    }

    private static List<BlockPos> run(BlockPos origin, JsonObject block) {
        BlockPos from = pos(origin, block.get("at"));
        List<BlockPos> list = new ArrayList<>();
        BlockPos.betweenClosed(from, block.has("to") ? pos(origin, block.get("to")) : from)
                .forEach(p -> list.add(p.immutable()));
        return list;
    }

    /** Pose tous les blocs, puis applique les réglages et les contenus. */
    private static void batir(ServerLevel level, Site site) throws IOException {
        List<JsonObject> blocks = new ArrayList<>();
        site.plan().getAsJsonArray("blocks").forEach(element -> blocks.add(element.getAsJsonObject()));
        if (site.fiche().has("ajouts")) {
            site.fiche().getAsJsonArray("ajouts").forEach(element -> blocks.add(element.getAsJsonObject()));
        }
        List<BlockPos> placed = new ArrayList<>();
        for (JsonObject block : blocks) {
            BlockState state = state(block);
            int cells = CASES.getOrDefault(block.get("id").getAsString(), 1);
            for (BlockPos at : run(site.origine(), block)) {
                List<BlockPos> list = cells(at, cells, state);
                for (int part = 0; part < cells; part++) {
                    if (list.get(part).getY() == SOL_Y) {
                        continue; // sol de la salle blanche : le damier, tout aussi plein, le remplace
                    }
                    level.setBlock(list.get(part), state.getBlock() instanceof AssemblyMachineBlock
                            ? state.setValue(AssemblyMachineBlock.PART, part) : state,
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    placed.add(list.get(part));
                }
            }
        }
        for (BlockPos at : placed) {
            BlockState state = level.getBlockState(at);
            BlockState shaped = Block.updateFromNeighbourShapes(state, level, at);
            if (shaped != state) {
                level.setBlock(at, shaped, Block.UPDATE_ALL);
            }
            level.updateNeighborsAt(at, shaped.getBlock());
        }
        for (JsonObject block : blocks) {
            for (BlockPos at : run(site.origine(), block)) {
                configure(level, site, at, block);
            }
        }
        if (site.plan().has("liens")) {
            for (JsonElement link : site.plan().getAsJsonArray("liens")) {
                BlockPos rack = site.at(link.getAsJsonArray().get(0));
                BlockPos device = site.at(link.getAsJsonArray().get(1));
                AudioPeripheralBlockEntity end = (AudioPeripheralBlockEntity) level.getBlockEntity(device);
                if (!end.addTo((AudioRackBlockEntity) level.getBlockEntity(rack))) {
                    throw new IllegalStateException("câble audio refusé " + link);
                }
                end.setRack(rack);
            }
        }
        for (BlockPos at : placed) {
            if (level.getBlockState(at).isAir()) {
                throw new IllegalStateException(site.id() + " : bloc perdu en " + at.subtract(site.origine()));
            }
        }
    }

    private static void reload(ServerLevel level, BlockEntity be, java.util.function.Consumer<CompoundTag> edit) {
        CompoundTag tag = be.saveCustomOnly(level.registryAccess());
        edit.accept(tag);
        be.loadCustomOnly(tag, level.registryAccess());
        be.setChanged();
    }

    private static void configure(ServerLevel level, Site site, BlockPos at, JsonObject block) throws IOException {
        BlockEntity be = level.getBlockEntity(at);
        if (block.has("design")) {
            ItemStack board = ModItems.PCB.toStack();
            BoardStacks.write(board, design(block.get("design").getAsString()));
            be.applyComponentsFromItemStack(board);
            be.setChanged();
        }
        if (block.has("fill")) {
            for (JsonElement entry : block.getAsJsonArray("fill")) {
                String spec = entry.getAsJsonArray().get(1).getAsString();
                // Une pile entière de charbon est une réserve de générateur : dix fois plus d'énergie dans la même case.
                put(level, at, entry.getAsJsonArray().get(0).getAsInt(),
                        spec.equals("minecraft:coal*64") ? new ItemStack(Blocks.COAL_BLOCK, 64) : stack(spec));
            }
        }
        if (block.has("volts")) {
            int volts = block.get("volts").getAsInt();
            if (be instanceof CombustionGeneratorBlockEntity generator) {
                for (int i = 0; i < 4 && generator.setpointV() != volts; i++) {
                    generator.selectNextVoltage();
                }
                if (generator.setpointV() != volts) {
                    throw new IllegalStateException("tension impossible " + block);
                }
            } else {
                reload(level, be, tag -> tag.putInt("voltage_v", volts));
            }
        }
        if (block.has("rating")) {
            reload(level, be, tag -> tag.putInt("rating_a", block.get("rating").getAsInt()));
        }
        if (block.has("filters")) {
            ConveyorSorterBlockEntity sorter = (ConveyorSorterBlockEntity) be;
            block.getAsJsonObject("filters").entrySet().forEach(e ->
                    sorter.setFilter(Direction.byName(e.getKey()), stack(e.getValue().getAsString())));
        }
        if (block.has("moves")) {
            teach(site, (RoboticArmBlockEntity) be, block.getAsJsonArray("moves"));
        }
        if (block.has("remote")) {
            switch (be) {
                case RoboticArmBlockEntity arm -> arm.toggleRemote();
                case AssemblyMachineBlockEntity machine -> machine.toggleRemote();
                case HoistDockBlockEntity dock -> dock.toggleRemote();
                default -> throw new IllegalStateException("pas de mode Distance : " + block);
            }
        }
        if (block.has("orders")) {
            SupervisionStationBlockEntity station = (SupervisionStationBlockEntity) be;
            for (JsonElement element : block.getAsJsonArray("orders")) {
                JsonObject order = element.getAsJsonObject();
                int slot = order.get("slot").getAsInt();
                station.items().setStackInSlot(slot, stack(order.get("plan").getAsString()));
                if (order.has("requested")) {
                    station.addRequested(slot, order.get("requested").getAsInt() - station.order(slot).requested());
                }
            }
        }
        if (block.has("programme")) {
            chassis(level, (ChassisBlockEntity) be, block.get("programme").getAsString());
        }
        if (be instanceof AudioRackBlockEntity rack) {
            patch(rack, site.fiche().getAsJsonObject("rack"));
        }
        for (FamilleDeMontages famille : FAMILLES) {
            famille.regler(level, at, block);
        }
    }

    private static void teach(Site site, RoboticArmBlockEntity arm, JsonArray moves) {
        for (int index = 0; index < moves.size(); index++) {
            JsonObject move = moves.get(index).getAsJsonObject();
            BlockPos pick = site.at(move.get("pick"));
            BlockPos place = site.at(move.get("place"));
            if (arm.reach(pick).isEmpty() || arm.reach(place).isEmpty() || !arm.canUse(pick) || !arm.canUse(place)
                    || !arm.teach(pick, place)) {
                throw new IllegalStateException(site.id() + " : mouvement impossible " + move);
            }
            if (move.has("filter")) {
                arm.setFilter(index, stack(move.get("filter").getAsString()));
            }
        }
    }

    private static void put(ServerLevel level, BlockPos at, int slot, ItemStack stack) {
        BlockEntity be = level.getBlockEntity(at);
        switch (be) {
            case AssemblyMachineBlockEntity machine -> machine.items().setStackInSlot(slot, stack);
            case MachineBlockEntity machine -> machine.items().setStackInSlot(slot, stack);
            case CombustionGeneratorBlockEntity generator -> generator.fuel().setStackInSlot(slot, stack);
            case SupervisionStationBlockEntity station -> station.items().setStackInSlot(slot, stack);
            case Container container -> container.setItem(slot, stack);
            case null, default -> throw new IllegalStateException("rien à remplir en " + at + " : " + be);
        }
        be.setChanged();
    }

    // ---- Objets --------------------------------------------------------------------------------------------

    private static BoardDesign design(String name) {
        return switch (name) {
            case "inverter" -> BoardTestKit.inverter();
            case "mixed" -> BoardTestKit.analog(TechnologyGameTests.vibrator());
            case "astable" -> astable();
            case "sequenceur" -> SequencerDrawing.board();
            default -> FAMILLES.stream().flatMap(famille -> famille.carte(name).stream()).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("carte inconnue " + name));
        };
    }

    /** Clignotant : deux NPN, quatre résistances, deux condensateurs. */
    private static BoardDesign astable() {
        List<Part> sheet = new ArrayList<>();
        BoardTestKit.wired(sheet, "resistor", "R1", Map.of("ohms", 1000.0), "VCC", "QA");
        BoardTestKit.wired(sheet, "resistor", "R2", Map.of("ohms", 100000.0), "VCC", "BB");
        BoardTestKit.wired(sheet, "resistor", "R3", Map.of("ohms", 100000.0), "VCC", "BA");
        BoardTestKit.wired(sheet, "resistor", "R4", Map.of("ohms", 1000.0), "VCC", "QB");
        BoardTestKit.wired(sheet, "capacitor", "C1", Map.of("farads", 1.0e-5), "QA", "BB");
        BoardTestKit.wired(sheet, "capacitor", "C2", Map.of("farads", 1.0e-5), "QB", "BA");
        BoardTestKit.wired(sheet, "npn", "Q1", Map.of(), "BA", "QA", "0");
        BoardTestKit.wired(sheet, "npn", "Q2", Map.of(), "BB", "QB", "0");
        return BoardTestKit.analog(BoardTestKit.schematic("CLIGNOTANT", "RTL", sheet));
    }

    /** {@code "objet*n"}, ou {@code "@sorte:détail*n"} pour un objet qui porte un plan. */
    private static ItemStack stack(String spec) {
        int count = 1;
        int star = spec.lastIndexOf('*');
        if (star > 0) {
            count = Integer.parseInt(spec.substring(star + 1));
            spec = spec.substring(0, star);
        }
        if (!spec.startsWith("@")) {
            return new ItemStack(item(spec), count);
        }
        String[] part = spec.substring(1).split(":");
        ItemStack stack = switch (part[0]) {
            case "plan" -> AssemblyGameTests.plan(design(part[1]));
            case "panel" -> AssemblyGameTests.marked(item(SiliciumCraft.MODID + ":" + part[1]), design(part[2]));
            case "stencil" -> AssemblyGameTests.marked(ModItems.STENCIL.get(), design(part[1]));
            case "reel" -> AssemblyGameTests.reel(item(SiliciumCraft.MODID + ":" + part[1]), count);
            case "masks" -> LotGameTests.maskItem();
            case "chipplan" -> SiliconGameTests.plan(SiliconGameTests.design(10_000));
            case "wafer" -> {
                ItemStack wafer = ModItems.WAFER.toStack();
                wafer.set(ModDataComponents.WAFER, WaferState.blank(50));
                yield wafer;
            }
            default -> {
                String name = spec.substring(1);
                yield FAMILLES.stream().flatMap(famille -> famille.objet(name).stream()).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("objet inconnu @" + name));
            }
        };
        if (!part[0].equals("reel")) {
            stack.setCount(count);
        }
        return stack;
    }

    private static Item item(String id) {
        ResourceLocation key = ResourceLocation.parse(id);
        if (!BuiltInRegistries.ITEM.containsKey(key)) {
            throw new IllegalArgumentException("objet inconnu " + id);
        }
        return BuiltInRegistries.ITEM.get(key);
    }

    // ---- Ordinateur --------------------------------------------------------------------------------------

    private static ItemStack craft(ServerLevel level, ItemStack... grid) {
        List<ItemStack> cells = new ArrayList<>(List.of(grid));
        while (cells.size() < 9) {
            cells.add(ItemStack.EMPTY);
        }
        CraftingInput input = CraftingInput.of(3, 3, cells);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value()
                .assemble(input, level.registryAccess());
    }

    private static ItemStack memory(ServerLevel level, ItemStack blank, MacroKind kind) {
        ItemStack chip = ComputerTestKit.chip(MacroSpec.memory(kind));
        return craft(level, blank, chip.copy(), chip.copy(), chip.copy(), chip.copy());
    }

    /** Le texte d'un programme livré avec le mod : la carte montre ce que le joueur peut ouvrir dans l'éditeur. */
    private static String programme(String file) {
        for (ExampleProgram example : ExampleProgram.values()) {
            if (example.fileName().equals(file)) {
                return example.source();
            }
        }
        throw new IllegalArgumentException("programme absent du mod : " + file);
    }

    private static void chassis(ServerLevel level, ChassisBlockEntity chassis, String program) throws IOException {
        AsmResult built = Assembler.assemble(programme(program + ".s"));
        if (!built.errors().isEmpty()) {
            throw new IllegalStateException(program + " : " + built.errors());
        }
        ItemStack rom = memory(level, ModItems.ROM_CARD.toStack(), MacroKind.ROM);
        rom.set(ModDataComponents.PROGRAM,
                BlobStore.get(level.getServer()).put(AUTEUR, built.image(), program).orElseThrow());
        List<ItemStack> cards = List.of(ModItems.POWER_CARD.toStack(),
                craft(level, ModItems.CPU_CARD.toStack(), ComputerTestKit.chip(ComputerTestKit.CPU)),
                memory(level, ModItems.RAM_CARD.toStack(), MacroKind.RAM), rom, ModItems.IO_CARD.toStack());
        for (int slot = 0; slot < cards.size(); slot++) {
            chassis.items().setStackInSlot(slot, cards.get(slot));
        }
        chassis.setChanged();
    }

    // ---- Synthé ------------------------------------------------------------------------------------------

    private static SchematicDesign with(SchematicDesign design, Map<String, Double> changes) {
        return design.withParts(design.parts().stream().map(part -> {
            Double value = changes.get(part.ref());
            if (value == null) {
                return part;
            }
            Map<String, Double> values = new HashMap<>(part.values());
            values.put(values.containsKey("farads") ? "farads" : "ohms", value);
            return new Part(part.kind(), part.x(), part.y(), part.orientation(), part.ref(), values);
        }).toList());
    }

    private static SchematicDesign module(String name) {
        return switch (name) {
            case "relaxation" -> ModuleExample.RELAXATION.design().withName("Oscillateur à relaxation");
            case "vco" -> ModuleExample.VCO.design().withName("VCO");
            case "vcf" -> ModuleExample.VCF.design().withName("VCF");
            case "vca" -> ModuleExample.VCA.design().withName("VCA");
            case "adsr" -> ModuleExample.ADSR.design().withName("ADSR");
            case "converter" -> ModuleExample.CONVERTER.design().withName("Convertisseur");
            case "grosse_caisse" -> DrumDrawings.kick(0.5, 0.5, 0.5, 1.0).withName("Grosse caisse");
            // Mêmes montages que le guide du synthé, ralentis pour battre la mesure.
            case "lfo-rythme" -> with(ModuleExample.RELAXATION.design(), Map.of("R3", 1.0e5, "C1", 2.2e-6))
                    .withName("Oscillateur lent");
            case "vco-lent" -> with(ModuleExample.VCO.design(), Map.of("C1", 1.0e-6)).withName("VCO lent");
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Emplacement compté à partir de 1 dans la fiche, ou prise du panneau. */
    private static int origin(String from) {
        return Character.isDigit(from.charAt(0)) ? Integer.parseInt(from) - 1 : RackSource.valueOf(from).origin();
    }

    private static void edit(AudioRackBlockEntity rack, RackEdit edit) {
        if (rack.state().edit(edit).isEmpty()) {
            throw new IllegalStateException("geste refusé par le rack : " + edit);
        }
        rack.apply(edit);
    }

    private static void patch(AudioRackBlockEntity rack, JsonObject patch) {
        JsonArray modules = patch.getAsJsonArray("modules");
        for (int slot = 0; slot < modules.size(); slot++) {
            SchematicDesign design = module(modules.get(slot).getAsString());
            if (!(AudioBench.test(design) instanceof AudioReport.Accepted accepted)) {
                throw new IllegalStateException("module refusé au banc : " + design.name());
            }
            ItemStack stack = ModItems.RACK_MODULE.toStack();
            stack.set(ModDataComponents.AUDIO_INVENTION,
                    new AudioInvention(UUID.randomUUID(), "Carte", accepted.module(), design));
            rack.insert(slot, stack);
        }
        patch.getAsJsonArray("cordons").forEach(cord -> edit(rack, new RackEdit.Plug(
                origin(cord.getAsJsonArray().get(0).getAsString()), origin(cord.getAsJsonArray().get(1).getAsString()),
                JackSignal.valueOf(cord.getAsJsonArray().get(2).getAsString()))));
        patch.getAsJsonArray("boutons").forEach(knob -> edit(rack, new RackEdit.SetLevel(
                origin(knob.getAsJsonArray().get(0).getAsString()),
                JackSignal.valueOf(knob.getAsJsonArray().get(1).getAsString()),
                knob.getAsJsonArray().get(2).getAsDouble())));
        edit(rack, new RackEdit.PlugOutput(patch.get("sortie").getAsInt() - 1));
        rack.setChanged();
    }

    // ---- Vérification : on joue le rôle du joueur dans le monde rechargé ----------------------------------

    /** Clic main vide, comme un joueur. */
    private static void click(ServerLevel level, BlockPos at) {
        var player = FakePlayerFactory.getMinecraft(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        level.getBlockState(at).useWithoutItem(level, player,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static void eachBlock(Site site, String id, java.util.function.BiConsumer<BlockPos, JsonObject> action) {
        site.plan().getAsJsonArray("blocks").forEach(element -> {
            JsonObject block = element.getAsJsonObject();
            if (block.get("id").getAsString().equals(id)) {
                action.accept(site.at(block.get("at")), block);
            }
        });
    }

    /** @return vrai quand tous les montages ont donné ce qu'on attend d'eux */
    private static boolean verifier(ServerLevel level) {
        if (ticks == 40) {
            for (Site site : SITES) {
                eachBlock(site, "siliciumcraft:circuit_breaker", (at, block) -> {
                    if (level.getBlockState(at).getValue(CircuitBreakerBlock.CLOSED)) {
                        say("ATTENTION " + site.id() + " : disjoncteur déjà fermé en " + at);
                    } else {
                        click(level, at);
                    }
                });
            }
        }
        if (ticks >= 80 && ticks < SPRINT_TICKS) {
            for (Site site : SITES) {
                // L'usine de puces attend que ses filtres aient gagné une classe : environ 100 s.
                boolean ready = site.id().equals("lots") ? !DEBUTS.containsKey("lots")
                        && CleanRooms.isoClass(level, site.origine().offset(3, 2, 0)) < CleanAir.OPEN_AIR_ISO
                        : ticks == 80;
                if (ready) {
                    lancer(level, site);
                }
            }
        }
        if (ticks > 80) {
            SITES.stream().filter(site -> site.id().equals("sequenceur")).forEach(site -> ecouter(level, site));
            for (Site site : SITES) {
                FAMILLES.forEach(famille -> famille.jouer(level, site.id(), site.origine(), ticks));
            }
        }
        SITES.stream().filter(site -> site.id().equals("lots")).forEach(site ->
                eachBlock(site, "siliciumcraft:wafer_prober", (at, block) -> {
                    PodContent lot = ((AssemblyMachineBlockEntity) level.getBlockEntity(at)).inside()
                            .get(ModDataComponents.POD);
                    defauts = lot == null ? defauts : lot.wafer().defects();
                }));
        if (ticks > 80 && ticks % 10 == 0) {
            for (Site site : SITES) {
                if (site.plan().has("auto_cycle") && level.getBlockEntity(site.at(site.plan().get("auto_cycle")))
                        instanceof RoboticArmBlockEntity arm && arm.status() == ArmStatus.READY) {
                    arm.requestCycle();
                }
                if (!FINIS.containsKey(site.id()) && reussi(level, site)) {
                    say("OK " + site.id() + " en " + (ticks - DEBUTS.getOrDefault(site.id(), 80)) + " ticks : "
                            + etat(level, site));
                    int next = ETAPES.merge(site.id(), 1, Integer::sum);
                    JsonArray phases = site.plan().getAsJsonArray("phases");
                    if (phases == null || next >= phases.size()) {
                        FINIS.put(site.id(), ticks);
                    } else {
                        int wait = phases.get(next).getAsJsonObject().has("wait")
                                ? phases.get(next).getAsJsonObject().get("wait").getAsInt() : 0;
                        DEBUTS.put(site.id(), ticks + wait);
                    }
                }
                if (ETAPES.containsKey(site.id()) && DEBUTS.getOrDefault(site.id(), -1) == ticks) {
                    etape(level, site, site.plan().getAsJsonArray("phases").get(ETAPES.get(site.id())).getAsJsonObject());
                }
            }
        }
        return FINIS.size() == SITES.size();
    }

    /** Lance au poste les commandes prévues par le plan. */
    private static void lancer(ServerLevel level, Site site) {
        eachBlock(site, "siliciumcraft:supervision_station", (at, block) -> {
            DEBUTS.put(site.id(), ticks);
            block.getAsJsonArray("orders").forEach(order -> {
                if (order.getAsJsonObject().get("start").getAsBoolean()) {
                    ((SupervisionStationBlockEntity) level.getBlockEntity(at))
                            .toggle(order.getAsJsonObject().get("slot").getAsInt());
                }
            });
        });
    }

    /** Lève RUN quand les bascules sont sorties de l'état inconnu, puis note chaque mot que reçoit le rack. */
    private static void ecouter(ServerLevel level, Site site) {
        BusWord[] word = new BusWord[1];
        eachBlock(site, "siliciumcraft:audio_rack", (at, block) ->
                word[0] = ((AudioRackBlockEntity) level.getBlockEntity(at)).signals().bus());
        eachBlock(site, "minecraft:lever", (at, block) -> {
            if (level.getBlockState(at).getValue(BlockStateProperties.POWERED)) {
                if (word[0].unknown() != 0) {
                    MOTS.clear();
                } else {
                    MOTS.add(word[0]);
                }
            } else if (word[0].unknown() == 0 && (word[0].low() | word[0].high()) != 0) { // la carte émet, sans X
                say("séquenceur : RUN à 1 au tick " + ticks + ", bus " + word[0]);
                click(level, at);
            }
        });
    }

    /** Gestes d'une étape suivante : ouvrir un disjoncteur, remettre des matières, lancer une autre commande. */
    private static void etape(ServerLevel level, Site site, JsonObject phase) {
        say("ETAPE " + site.id() + " : " + phase.get("name").getAsString());
        if (phase.has("open_breaker")) {
            click(level, site.at(phase.get("open_breaker")));
        }
        if (phase.has("fill")) {
            for (JsonElement element : phase.getAsJsonArray("fill")) {
                JsonObject fill = element.getAsJsonObject();
                put(level, site.at(fill.get("at")), fill.get("slot").getAsInt(), stack(fill.get("item").getAsString()));
            }
        }
        if (phase.has("start_order")) {
            JsonObject order = phase.getAsJsonObject("start_order");
            ((SupervisionStationBlockEntity) level.getBlockEntity(site.at(order.get("at"))))
                    .toggle(order.get("slot").getAsInt());
        }
    }

    private static int count(ServerLevel level, BlockPos at, Item item) {
        int count = 0;
        if (level.getBlockEntity(at) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                count += container.getItem(slot).is(item) ? container.getItem(slot).getCount() : 0;
            }
        }
        return count;
    }

    private static final PreuvesUsines PREUVES = new PreuvesUsines();

    private static boolean reussi(ServerLevel level, Site site) {
        boolean[] ok = {FAMILLES.stream().allMatch(famille -> famille.reussi(level, site.id(), site.origine(), ticks))};
        eachBlock(site, "siliciumcraft:audio_rack", (at, block) ->
                ok[0] &= ticks > 400 && level.getBlockEntity(at) instanceof AudioRackBlockEntity rack && rack.isPlaying()
                        && !rack.speakers().isEmpty() && !rack.state().isOverloaded());
        if (site.id().equals("sequenceur")) {
            ok[0] &= MOTS.size() >= NOTES_DU_SEQUENCEUR;
        }
        eachBlock(site, "siliciumcraft:terminal", (at, block) ->
                ok[0] &= ticks > 400 && level.getBlockEntity(at) instanceof TerminalBlockEntity terminal
                        && !ecran(terminal).isBlank());
        if (PREUVES.concerne(site.id())) {
            // Ces montages ont leur propre preuve ; celle du silicium compte aussi les wafers polis.
            return ok[0] && PREUVES.prouve(level, site.id(), site.origine(),
                    new BlockPos(site.minX(), AIR_Y, site.maxZ()), MOTS, ticks);
        }
        if (site.id().equals("lots")) {
            eachBlock(site, "siliciumcraft:supervision_station", (at, block) ->
                    ok[0] &= ((SupervisionStationBlockEntity) level.getBlockEntity(at)).order(0).finished() == 25);
        } else if (site.plan().has("phases")) {
            if (ticks < DEBUTS.getOrDefault(site.id(), 0)) {
                return false;
            }
            JsonObject phase = site.plan().getAsJsonArray("phases").get(ETAPES.getOrDefault(site.id(), 0))
                    .getAsJsonObject();
            for (JsonElement element : phase.getAsJsonArray("expect")) {
                JsonObject expect = element.getAsJsonObject();
                ok[0] &= count(level, site.at(expect.get("at")), item(expect.get("item").getAsString()))
                        >= expect.get("count").getAsInt();
            }
        }
        return ok[0];
    }

    private static String ecran(TerminalBlockEntity terminal) {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < TerminalBuffer.ROWS; row++) {
            text.append(terminal.screen().line(row).stripTrailing()).append('\n');
        }
        return text.toString();
    }

    private static String etat(ServerLevel level, Site site) {
        StringBuilder text = new StringBuilder();
        FAMILLES.forEach(famille -> text.append(famille.etat(level, site.id(), site.origine())));
        text.append(PREUVES.etat(site.id()));
        if (site.id().equals("lots")) {
            text.append("commande lancée au tick ").append(DEBUTS.get(site.id())).append(", air ISO ")
                    .append(CleanRooms.isoClass(level, site.origine().offset(3, 2, 0)))
                    .append(", défauts d'un wafer fini : ").append(defauts).append(" centièmes par cm²");
        }
        for (JsonElement element : site.plan().getAsJsonArray("blocks")) {
            JsonObject block = element.getAsJsonObject();
            BlockEntity be = level.getBlockEntity(site.at(block.get("at")));
            if (be instanceof CircuitBreakerBlockEntity breaker && breaker.isTripped()) {
                text.append(" [DISJONCTÉ ").append(block.get("at")).append(']');
            }
            if (be instanceof GridDeviceBlockEntity device && !(be instanceof CircuitBreakerBlockEntity)) {
                text.append(String.format(java.util.Locale.ROOT, " [%s %.1f V %.2f A", block.get("id").getAsString()
                        .substring(14), device.voltageV(), device.currentA()));
                if (be instanceof AssemblyMachineBlockEntity machine) {
                    text.append(' ').append(machine.status());
                } else if (be instanceof ChassisBlockEntity chassis) {
                    text.append(' ').append(chassis.status()).append(' ').append(chassis.assembly().issues());
                } else if (be instanceof AudioRackBlockEntity rack) {
                    text.append(" joue=").append(rack.isPlaying()).append(" hp=").append(rack.speakers().size())
                            .append(" clavier=").append(rack.keyboard().isPresent()).append(' ')
                            .append(rack.state().powerW()).append(" W bus=").append(rack.signals().bus())
                            .append(site.id().equals("sequenceur") ? " mots=" + MOTS : "");
                }
                text.append(']');
            }
            if (be instanceof TerminalBlockEntity terminal) {
                text.append('\n').append(ecran(terminal));
            }
            if (be instanceof Container container && !container.isEmpty()) {
                text.append(" [").append(block.get("at")).append(' ');
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    if (!container.getItem(slot).isEmpty()) {
                        text.append(container.getItem(slot)).append(' ');
                    }
                }
                text.append(']');
            }
        }
        return text.toString();
    }
}
