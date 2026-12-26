package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

/**
 * Branche nos tutoriels sur Ponder, le moteur de Create ({@code docs/13-DECISIONS.md}, D86) : le joueur maintient
 * une touche sur un item, et une scène en trois dimensions s'ouvre.
 */
public final class TutorialPlugin implements PonderPlugin {

    @Override
    public String getModId() {
        return SiliciumCraft.MODID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        // Le premier sujet d'un tutoriel est son sujet principal : ce bloc commence par lui.
        for (Tutorial tutorial : Tutorials.all()) {
            register(helper, tutorial, tutorial.subjects().getFirst());
        }
        for (Tutorial tutorial : Tutorials.all()) {
            tutorial.subjects().stream().skip(1).forEach(subject -> register(helper, tutorial, subject));
        }
    }

    private static void register(PonderSceneRegistrationHelper<ResourceLocation> helper, Tutorial tutorial,
                                 ItemLike subject) {
        helper.addStoryBoard(key(subject), tutorial.id(),
                (scene, util) -> new Director(tutorial, scene, util, (key, english, french) -> { }).play(),
                tutorial.topic().id());
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        for (TutorialTopic topic : TutorialTopic.values()) {
            helper.registerTag(topic.id())
                    .addToIndex()
                    .item(topic.icon())
                    .title(topic.title(false))
                    .description(topic.description(false))
                    .register();
        }
        for (Tutorial tutorial : Tutorials.all()) {
            tutorial.subjects().forEach(subject -> helper.addTagToComponent(key(subject), tutorial.topic().id()));
        }
    }

    private static ResourceLocation key(ItemLike item) {
        return BuiltInRegistries.ITEM.getKey(item.asItem());
    }
}
