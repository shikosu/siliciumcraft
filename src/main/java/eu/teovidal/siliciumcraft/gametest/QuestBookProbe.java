package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.AdvancementTask;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import dev.ftb.mods.ftbquests.quest.translation.TranslationManager;
import dev.ftb.mods.ftbquests.util.FTBQuestsInventoryListener;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Le livre tel que FTB Quests l'a lu. La machine virtuelle ne charge cette classe que si un test l'appelle, donc jamais
 * quand FTB Quests manque.
 */
final class QuestBookProbe {

    /**
     * @param chapter identifiant de son chapitre
     * @param icon l'objet que la quête montre
     * @param before identifiants des quêtes à finir avant celle-ci
     * @param texts   par langue, le titre puis les lignes de la description
     */
    record Seen(String id, String chapter, String title, Item icon, List<Item> items, List<String> advancements,
                int tasks, Set<String> before, Map<String, List<String>> texts) {
    }

    private QuestBookProbe() {
    }

    private static ServerQuestFile book() {
        return ServerQuestFile.getInstance().orElseThrow();
    }

    static List<Seen> quests(HolderLookup.Provider registries, Collection<String> locales) {
        List<Seen> seen = new ArrayList<>();
        book().forAllQuests(quest -> seen.add(see(quest, registries, locales)));
        return seen;
    }

    private static Seen see(Quest quest, HolderLookup.Provider registries, Collection<String> locales) {
        List<Item> items = new ArrayList<>();
        List<String> advancements = new ArrayList<>();
        for (Task task : quest.getTasks()) {
            if (task instanceof ItemTask item) {
                items.add(item.getItemStack().getItem());
            } else if (task instanceof AdvancementTask) {
                CompoundTag tag = new CompoundTag();
                task.writeData(tag, registries);
                advancements.add(tag.getString("advancement"));
            }
        }
        CompoundTag saved = new CompoundTag();
        quest.writeData(saved, registries);
        Item icon = BuiltInRegistries.ITEM.get(ResourceLocation.parse(saved.getCompound("icon").getString("id")));
        Set<String> before = new HashSet<>();
        quest.streamDependencies().forEach(other -> before.add(other.getCodeString()));
        Map<String, List<String>> texts = new HashMap<>();
        locales.forEach(locale -> texts.put(locale, texts(quest, locale)));
        return new Seen(quest.getCodeString(), quest.getChapter().getCodeString(), quest.getRawTitle(), icon, items,
                advancements, quest.getTasks().size(), before, texts);
    }

    private static List<String> texts(QuestObjectBase object, String locale) {
        TranslationManager translations = book().getTranslationManager();
        List<String> texts = new ArrayList<>();
        translations.getStringTranslation(object, locale, TranslationKey.TITLE).ifPresent(texts::add);
        translations.getStringListTranslation(object, locale, TranslationKey.QUEST_DESC).ifPresent(texts::addAll);
        return texts;
    }

    /** Réécrit le livre comme le fait FTB Quests après l'avoir lu. */
    static void save() {
        book().markDirty();
        book().saveNow();
    }

    static int chapters() {
        return book().getAllChapters().size();
    }

    /** Regarde l'inventaire tout de suite : FTB Quests attend sinon une seconde réelle, ici des centaines de tics. */
    static void look(ServerPlayer player) {
        FTBQuestsInventoryListener.detect(player, ItemStack.EMPTY, 0);
    }

    /** Le joueur clique sur cette tâche dans le livre. */
    static void click(ServerPlayer player, String task) {
        book().getTask(Long.parseLong(task, 16)).submitTask(data(player), player);
    }

    static boolean isCompleted(ServerPlayer player, String quest) {
        return data(player).isCompleted(book().getQuest(Long.parseLong(quest, 16)));
    }

    private static TeamData data(ServerPlayer player) {
        return book().getTeamData(player).orElseThrow();
    }

    /** @return ce que le joueur a déjà fait de cette tâche */
    static long progress(ServerPlayer player, String task) {
        return data(player).getProgress(Long.parseLong(task, 16));
    }
}
