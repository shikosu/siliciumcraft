package eu.teovidal.siliciumcraft.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.gametest.QuestBookProbe.Seen;
import eu.teovidal.siliciumcraft.quest.QuestBook;
import eu.teovidal.siliciumcraft.quest.QuestBookFiles;
import eu.teovidal.siliciumcraft.quest.QuestIds;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Le livre de quêtes, lu par FTB Quests lui-même. Sans ce mod, ces tests n'ont rien à vérifier. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class QuestBookGameTests {

    private static final Set<String> LOCALES = Set.of("en_us", "fr_fr");
    private static final Set<String> NAMESPACES = Set.of("minecraft", SiliciumCraft.MODID);

    private QuestBookGameTests() {
    }

    /** @return vrai s'il n'y a rien à tester, faute de FTB Quests */
    private static boolean skipped(GameTestHelper helper) {
        if (!ModList.get().isLoaded(QuestBook.READER)) {
            helper.succeed();
            return true;
        }
        helper.assertTrue(QuestBook.isInstalled(), "le livre lu n'est pas celui du mod : " + QuestBook.installed());
        return false;
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void theReaderAcceptsTheBook(GameTestHelper helper) throws IOException, CommandSyntaxException {
        if (skipped(helper)) {
            return;
        }
        List<Seen> quests = QuestBookProbe.quests(helper.getLevel().registryAccess(), LOCALES);
        List<CompoundTag> chapters = shippedChapters();
        List<CompoundTag> shipped = chapters.stream().flatMap(chapter -> list(chapter, "quests").stream())
                .map(CompoundTag.class::cast).toList();
        helper.assertValueEqual(QuestBookProbe.chapters(), chapters.size(), "chapitres");
        helper.assertValueEqual(quests.size(), shipped.size(), "quêtes");
        helper.assertValueEqual(quests.stream().mapToInt(Seen::tasks).sum(), count(shipped, "tasks"), "tâches");
        helper.assertValueEqual(quests.stream().mapToInt(quest -> quest.before().size()).sum(),
                count(shipped, "dependencies"), "flèches");
        Map<String, CompoundTag> languages = new HashMap<>();
        for (String locale : LOCALES) {
            languages.put(locale, parse(QuestBook.shipped().resolve("lang").resolve(locale + ".snbt")));
        }
        for (Seen quest : quests) {
            for (String locale : LOCALES) {
                helper.assertValueEqual(quest.texts().get(locale), texts(quest, languages.get(locale)),
                        "texte de " + quest.title() + " en " + locale);
            }
            for (Item item : quest.items()) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                helper.assertTrue(NAMESPACES.contains(id.getNamespace()), quest.title() + " : objet perdu, " + id);
            }
            for (String advancement : quest.advancements()) {
                helper.assertTrue(helper.getLevel().getServer().getAdvancements()
                        .get(ResourceLocation.parse(advancement)) != null, "progrès absent : " + advancement);
            }
        }
        helper.succeed();
    }

    private static List<CompoundTag> shippedChapters() throws IOException, CommandSyntaxException {
        List<CompoundTag> chapters = new ArrayList<>();
        try (Stream<Path> files = Files.list(QuestBook.shipped().resolve("chapters"))) {
            for (Path file : files.toList()) {
                chapters.add(parse(file));
            }
        }
        return chapters;
    }

    private static CompoundTag parse(Path file) throws IOException, CommandSyntaxException {
        return TagParser.parseTag(Files.readString(file));
    }

    /** @return le titre et la description de cette quête, tels que le mod les a écrits */
    private static List<String> texts(Seen quest, CompoundTag language) {
        String key = "quest." + quest.id();
        List<String> texts = new ArrayList<>(List.of(language.getString(key + ".title")));
        list(language, key + ".quest_desc").forEach(line -> texts.add(line.getAsString()));
        return texts;
    }

    private static ListTag list(CompoundTag tag, String key) {
        return (ListTag) Objects.requireNonNull(tag.get(key), key);
    }

    private static int count(List<CompoundTag> quests, String key) {
        return quests.stream().mapToInt(quest -> list(quest, key).size()).sum();
    }

    /** Le lecteur réécrit le livre à sa façon : le mod ne doit pas le croire modifié, sinon plus de mises à jour. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aRewrittenBookIsStillOurs(GameTestHelper helper) throws IOException {
        if (skipped(helper)) {
            return;
        }
        QuestBookProbe.save();
        helper.assertValueEqual(QuestBook.files().install(), QuestBookFiles.Outcome.UP_TO_DATE,
                "état du livre au prochain lancement");
        helper.succeed();
    }

    /**
     * Ce qu'une quête demande ne doit jamais dépendre d'un objet présenté ailleurs que sur le chemin qui y mène :
     * on retire tour à tour chaque objet du livre, et on regarde quelles quêtes deviennent impossibles en survie.
     * Le chapitre d'accueil n'est pas concerné : il résume, et renvoie aux autres pour le détail.
     */
    @GameTest(template = GridTestKit.EMPTY)
    public static void thePathShowsEveryPrerequisite(GameTestHelper helper) {
        if (skipped(helper)) {
            return;
        }
        List<Seen> quests = QuestBookProbe.quests(helper.getLevel().registryAccess(), LOCALES);
        Map<String, Seen> byId = new HashMap<>();
        quests.forEach(quest -> byId.put(quest.id(), quest));
        Set<Item> shown = new HashSet<>();
        quests.forEach(quest -> shown.addAll(quest.items()));
        shown.removeIf(item -> !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(SiliciumCraft.MODID));
        List<String> faults = new ArrayList<>();
        for (Item needed : shown) {
            Set<Item> reached = SurvivalGameTests.reachable(helper, Set.of(needed));
            for (Seen quest : quests) {
                if (quest.chapter().equals(QuestIds.chapter("start"))) {
                    continue;
                }
                boolean blocked = quest.items().stream().anyMatch(item -> shown.contains(item)
                        && item != needed && !reached.contains(item));
                if (blocked && !path(quest, byId).contains(needed)) {
                    faults.add(quest.title() + " demande sans le dire " + BuiltInRegistries.ITEM.getKey(needed));
                }
            }
        }
        helper.assertTrue(faults.isEmpty(), faults.size() + " fautes : " + String.join(" ; ", faults));
        helper.succeed();
    }

    /** @return les objets que montrent cette quête et toutes celles qui la précèdent */
    private static Set<Item> path(Seen quest, Map<String, Seen> byId) {
        Set<Item> items = new HashSet<>();
        Set<String> visited = new HashSet<>();
        List<Seen> toVisit = new ArrayList<>(List.of(quest));
        while (!toVisit.isEmpty()) {
            Seen next = toVisit.removeLast();
            if (visited.add(next.id())) {
                items.addAll(next.items());
                items.add(next.icon());
                next.before().forEach(id -> toVisit.add(byId.get(id)));
            }
        }
        return items;
    }

    /**
     * Un objet en poche et une étape franchie comptent, sans rien consommer, même pour qui n'a pas ouvert le livre.
     * Les deux pages d'accueil lues, ce qui était fait en avance se valide d'un coup, et l'expérience arrive seule.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200, batch = "quests")
    public static void aPlayerMovesForward(GameTestHelper helper) {
        if (skipped(helper)) {
            return;
        }
        ServerPlayer player = MockPlayers.joinAsPerson(helper);
        player.getInventory().add(ModItems.COPPER_WIRE.toStack(6));
        MilestoneGameTests.award(player, "lamp");
        QuestBookProbe.look(player);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    player.doTick(); // c'est d'habitude la connexion du client qui fait vivre un joueur
                    helper.assertValueEqual(QuestBookProbe.progress(player, QuestIds.task("power.wire", 0)), 6L,
                            "fils comptés");
                    helper.assertValueEqual(QuestBookProbe.progress(player, QuestIds.task("start.power", 0)), 1L,
                            "lampe allumée");
                })
                .thenExecute(() -> {
                    helper.assertTrue(!QuestBookProbe.isCompleted(player, QuestIds.quest("start.power")),
                            "l'accueil n'est pas encore lu");
                    QuestBookProbe.click(player, QuestIds.task("start.welcome", 0));
                    QuestBookProbe.click(player, QuestIds.task("start.help", 0));
                    helper.assertTrue(QuestBookProbe.isCompleted(player, QuestIds.quest("start.power")),
                            "quête faite en avance");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(player.totalExperience, 50, "expérience reçue"))
                .thenExecute(() -> helper.assertValueEqual(
                        player.getInventory().countItem(ModItems.COPPER_WIRE.get()), 6, "fils gardés"))
                .thenExecute(() -> helper.getLevel().getServer().getPlayerList().remove(player))
                .thenSucceed();
    }
}
