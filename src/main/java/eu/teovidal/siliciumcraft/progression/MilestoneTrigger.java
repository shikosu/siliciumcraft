package eu.teovidal.siliciumcraft.progression;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.registry.ModTriggers;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

/**
 * Déclencheur de progrès « étape franchie ».
 *
 * <p>Notion Minecraft, <b>progrès</b> (advancement) : un fichier JSON liste des critères, et chaque
 * critère nomme un déclencheur. Le jeu fournit les plus courants (« a tel item ») ; celui-ci est le
 * nôtre. Le déclencheur garde la liste des joueurs qui attendent encore : une fois le progrès
 * obtenu, l'appeler ne coûte presque rien.
 */
public final class MilestoneTrigger extends SimpleCriterionTrigger<MilestoneTrigger.Instance> {

    @Override
    public Codec<Instance> codec() {
        return Instance.CODEC;
    }

    void trigger(ServerPlayer player, Milestone reached) {
        trigger(player, instance -> instance.milestone() == reached);
    }

    /** Ce qu'un critère attend : une étape, et au besoin une condition sur le joueur. */
    public record Instance(Optional<ContextAwarePredicate> player, Milestone milestone)
            implements SimpleCriterionTrigger.SimpleInstance {

        static final Codec<Instance> CODEC = RecordCodecBuilder.create(fields -> fields.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(Instance::player),
                Milestone.CODEC.fieldOf("milestone").forGetter(Instance::milestone)).apply(fields, Instance::new));
    }

    public static Criterion<Instance> reached(Milestone milestone) {
        return ModTriggers.MILESTONE.get().createCriterion(new Instance(Optional.empty(), milestone));
    }
}
