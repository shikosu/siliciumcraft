package eu.teovidal.siliciumcraft.datagen.quest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import com.google.common.hash.Hashing;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.quest.QuestBook;
import eu.teovidal.siliciumcraft.quest.QuestIds;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.SnbtPrinterTagVisitor;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.ItemLike;

/**
 * Écrit le livre de quêtes au format de FTB Quests : un fichier SNBT (le JSON de Minecraft, avec des types) par
 * chapitre et un par langue. Aucune classe de FTB n'est nécessaire : seul le format compte.
 */
public final class QuestBookProvider implements DataProvider {

    /** Version du format de FTB Quests 2101.1. Une version plus ancienne serait convertie, donc réécrite. */
    private static final int FORMAT_VERSION = 13;
    /** Espace entre deux cases de la carte, en fraction de case, pour l'éditeur de FTB Quests. */
    private static final double GRID_SCALE = 0.5;

    private final PackOutput output;
    /** Ce que demande chaque progrès du mod, par nom. */
    private final Map<String, Words> advancements;

    public QuestBookProvider(PackOutput output, Map<String, Words> advancements) {
        this.output = output;
        this.advancements = Map.copyOf(advancements);
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        return CompletableFuture.runAsync(() -> {
            List<Chapter> chapters = Chapters.all();
            QuestChecks.check(chapters, advancements.keySet());
            Path folder = output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve(SiliciumCraft.MODID)
                    .resolve(QuestBook.FOLDER);
            write(cache, folder.resolve("data.snbt"), settings());
            write(cache, folder.resolve("chapter_groups.snbt"), groups());
            for (int i = 0; i < chapters.size(); i++) {
                Chapter chapter = chapters.get(i);
                write(cache, folder.resolve("chapters").resolve(chapter.name() + ".snbt"), chapter(chapter, i));
            }
            write(cache, folder.resolve("lang").resolve("en_us.snbt"), texts(chapters, Words::english));
            write(cache, folder.resolve("lang").resolve("fr_fr.snbt"), texts(chapters, Words::french));
        }, Util.backgroundExecutor());
    }

    private static void write(CachedOutput cache, Path path, CompoundTag tag) {
        byte[] content = (new SnbtPrinterTagVisitor().visit(tag) + "\n").getBytes(StandardCharsets.UTF_8);
        try {
            cache.writeIfNeeded(path, content, Hashing.sha256().hashBytes(content));
        } catch (IOException exception) {
            throw new UncheckedIOException("Quêtes non écrites : " + path, exception);
        }
    }

    private static CompoundTag settings() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", FORMAT_VERSION);
        tag.putString("progression_mode", "flexible"); // une tâche faite en avance compte (décision D81)
        tag.putString("default_autoclaim_rewards", "enabled");
        tag.putBoolean("default_consume_items", false);
        tag.putBoolean("default_reward_team", false);
        tag.putString("default_quest_shape", Quest.Role.STEP.shape);
        tag.putBoolean("default_quest_disable_jei", false);
        tag.putInt("emergency_items_cooldown", 0);
        tag.putBoolean("drop_loot_crates", false);
        tag.putBoolean("drop_book_on_death", false);
        tag.putBoolean("disable_gui", false);
        tag.putBoolean("pause_game", false);
        tag.putDouble("grid_scale", GRID_SCALE);
        tag.putString("lock_message", "");
        tag.putString("fallback_locale", "en_us");
        return tag;
    }

    private static CompoundTag groups() {
        ListTag list = new ListTag();
        for (Chapter.Group group : Chapter.Group.values()) {
            if (group != Chapter.Group.NONE) {
                CompoundTag tag = new CompoundTag();
                tag.putString("id", groupId(group));
                list.add(tag);
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.put("chapter_groups", list);
        return tag;
    }

    private static CompoundTag chapter(Chapter chapter, int order) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", chapterId(chapter));
        tag.putString("group", chapter.group() == Chapter.Group.NONE ? "" : groupId(chapter.group()));
        tag.putInt("order_index", order);
        tag.putString("filename", chapter.name());
        tag.put("icon", stack(chapter.icon()));
        tag.putString("default_quest_shape", "");
        tag.putBoolean("default_hide_dependency_lines", false);
        ListTag quests = new ListTag();
        chapter.quests().forEach(quest -> quests.add(quest(chapter, quest)));
        tag.put("quests", quests);
        tag.put("quest_links", new ListTag());
        return tag;
    }

    private static CompoundTag quest(Chapter chapter, Quest quest) {
        String name = chapter.name() + "." + quest.name;
        CompoundTag tag = new CompoundTag();
        tag.putString("id", QuestIds.quest(name));
        tag.putDouble("x", quest.x);
        tag.putDouble("y", quest.y);
        tag.putString("shape", quest.role.shape);
        tag.putDouble("size", quest.role.size);
        tag.put("icon", stack(quest.icon));
        if (quest.role == Quest.Role.DETOUR) {
            tag.putBoolean("optional", true);
        }
        ListTag dependencies = new ListTag();
        quest.after.forEach(before ->
                dependencies.add(StringTag.valueOf(QuestIds.quest(fullName(chapter, before)))));
        tag.put("dependencies", dependencies);
        ListTag tasks = new ListTag();
        for (int i = 0; i < quest.tasks.size(); i++) {
            CompoundTag task = task(quest.tasks.get(i));
            task.putString("id", QuestIds.task(name, i));
            tasks.add(task);
        }
        tag.put("tasks", tasks);
        ListTag rewards = new ListTag();
        if (quest.xp() > 0) {
            CompoundTag reward = new CompoundTag();
            reward.putString("id", QuestIds.reward(name));
            reward.putString("type", "xp");
            reward.putInt("xp", quest.xp());
            rewards.add(reward);
        }
        tag.put("rewards", rewards);
        return tag;
    }

    private static CompoundTag task(Task task) {
        CompoundTag tag = new CompoundTag();
        switch (task) {
            case Task.Own own -> {
                tag.putString("type", "item");
                tag.put("item", stack(own.item()));
                tag.putLong("count", own.count());
            }
            case Task.Achieve achieve -> {
                tag.putString("type", "advancement");
                tag.putString("advancement", SiliciumCraft.MODID + ":" + achieve.advancement());
                tag.putString("criterion", ""); // vide : le progrès entier
            }
            case Task.Read read -> tag.putString("type", "checkmark");
        }
        return tag;
    }

    private static CompoundTag stack(ItemLike item) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", BuiltInRegistries.ITEM.getKey(item.asItem()).toString());
        tag.putInt("count", 1);
        return tag;
    }

    /** Un fichier de langue : une clé par texte, faite du type et de l'identifiant de l'objet. */
    private CompoundTag texts(List<Chapter> chapters, Function<Words, String> language) {
        CompoundTag tag = new CompoundTag();
        for (Chapter.Group group : Chapter.Group.values()) {
            if (group != Chapter.Group.NONE) {
                tag.putString("chapter_group." + groupId(group) + ".title", language.apply(group.title()));
            }
        }
        Map<String, String> titles = new HashMap<>();
        chapters.forEach(chapter -> chapter.quests().forEach(quest ->
                titles.put(chapter.name() + "." + quest.name, language.apply(quest.title))));
        for (Chapter chapter : chapters) {
            String key = "chapter." + chapterId(chapter);
            tag.putString(key + ".title", language.apply(chapter.title()));
            tag.put(key + ".chapter_subtitle", lines(List.of(language.apply(chapter.subtitle()))));
            for (Quest quest : chapter.quests()) {
                String name = chapter.name() + "." + quest.name;
                tag.putString("quest." + QuestIds.quest(name) + ".title", language.apply(quest.title));
                List<QuestText.Link> links = quest.links.stream().map(target -> fullName(chapter, target))
                        .map(target -> new QuestText.Link(titles.get(target), QuestIds.quest(target))).toList();
                tag.put("quest." + QuestIds.quest(name) + ".quest_desc", lines(QuestText.lines(
                        language.apply(quest.text), language.apply(quest.socket), links)));
                for (int i = 0; i < quest.tasks.size(); i++) {
                    String taskKey = "task." + QuestIds.task(name, i) + ".title";
                    taskTitle(quest.tasks.get(i)).ifPresent(title -> tag.putString(taskKey, language.apply(title)));
                }
            }
        }
        return tag;
    }

    /** @return vide pour un objet : son propre nom est déjà traduit */
    private Optional<Words> taskTitle(Task task) {
        return switch (task) {
            case Task.Own own -> Optional.empty();
            case Task.Achieve achieve -> Optional.of(advancements.get(achieve.advancement()));
            case Task.Read read -> Optional.of(new Words("Got it: click here", "Compris : cliquez ici"));
        };
    }

    private static ListTag lines(List<String> lines) {
        ListTag list = new ListTag();
        lines.forEach(line -> list.add(StringTag.valueOf(line)));
        return list;
    }

    private static String chapterId(Chapter chapter) {
        return QuestIds.chapter(chapter.name());
    }

    private static String groupId(Chapter.Group group) {
        return QuestIds.of("group:" + group.name());
    }

    /** Dans son chapitre, une quête s'appelle par son nom court. */
    static String fullName(Chapter chapter, String quest) {
        return quest.contains(".") ? quest : chapter.name() + "." + quest;
    }

    @Override
    public String getName() {
        return "Livre de quêtes";
    }
}
