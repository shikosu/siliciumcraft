package eu.teovidal.siliciumcraft.datagen;

import static eu.teovidal.siliciumcraft.progression.MilestoneTrigger.reached;
import static net.minecraft.advancements.AdvancementType.CHALLENGE;
import static net.minecraft.advancements.AdvancementType.GOAL;
import static net.minecraft.advancements.AdvancementType.TASK;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.data.AdvancementProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

/**
 * L'arbre des progrès : il montre au joueur l'ordre des ères de {@code docs/02-PROGRESSION.md}. Il ne
 * donne rien et ne bloque rien.
 */
final class ModAdvancements implements AdvancementProvider.AdvancementGenerator {

    private static final String ROOT = "root";
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(
            SiliciumCraft.MODID, "textures/gui/advancements/circuit.png");

    /**
     * Un progrès et ses textes.
     *
     * @param parent nom du progrès précédent, déclaré plus haut dans la liste
     */
    record Step(String name, String parent, ItemLike icon, AdvancementType type, Criterion<?> criterion,
                String englishTitle, String frenchTitle, String english, String french) {

        String titleKey() {
            return "advancements." + SiliciumCraft.MODID + "." + name + ".title";
        }

        String descriptionKey() {
            return "advancements." + SiliciumCraft.MODID + "." + name + ".description";
        }
    }

    private static Criterion<?> has(ItemLike item) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(item);
    }

    private static Criterion<?> hasAny(ItemLike... items) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate.Builder.item().of(items));
    }

    private static Step task(String name, String parent, ItemLike item, String englishTitle, String frenchTitle,
                             String english, String french) {
        return new Step(name, parent, item, TASK, has(item), englishTitle, frenchTitle, english, french);
    }

    /** Une méthode, pas une constante : les items n'existent qu'une fois les registres remplis. */
    static List<Step> steps() {
        return List.of(
                new Step(ROOT, "", ModItems.PCB, TASK, has(Items.COPPER_INGOT), "SiliciumCraft", "SiliciumCraft",
                        "It all starts with a bit of copper", "Tout commence par un peu de cuivre"),

                // ---- Ère 0 : électricité ----
                task("dynamo", ROOT, ModItems.HAND_CRANK_DYNAMO, "Elbow Grease", "Huile de coude",
                        "Craft a hand-crank dynamo: 12 V, as long as you keep turning",
                        "Fabriquez une dynamo à manivelle : 12 V, tant que vous tournez"),
                new Step("lamp", "dynamo", ModItems.LAMP, TASK, reached(Milestone.LAMP_LIT),
                        "Let There Be Light", "Que la lumière soit",
                        "Light a lamp through copper cables", "Allumez une lampe au bout de vos câbles de cuivre"),
                task("multimeter", "dynamo", ModItems.MULTIMETER, "Measure First", "Mesurer d'abord",
                        "Craft a multimeter: it reads the voltage, current and power of a block",
                        "Fabriquez un multimètre : il lit la tension, le courant et la puissance d'un bloc"),
                task("battery", "lamp", ModItems.LEAD_BATTERY, "Rainy-Day Volts", "Garder une réserve",
                        "Craft a lead-acid accumulator", "Fabriquez un accumulateur au plomb"),
                task("breaker", "battery", ModItems.CIRCUIT_BREAKER, "Better Tripped Than Melted",
                        "Couper plutôt que fondre", "Craft a circuit breaker to protect your cables",
                        "Fabriquez un disjoncteur pour protéger vos câbles"),
                task("workbench", ROOT, ModItems.ELECTRONIC_WORKBENCH, "Back to the Drawing Board",
                        "Sur le papier", "Craft an electronic workbench, then open a schematic plan on it",
                        "Fabriquez un établi électronique, puis ouvrez-y un plan électronique"),
                task("pcb", "workbench", ModItems.PCB, "Going Green", "Vernis vert",
                        "Turn a plan into a board: press, etch, drill, solder",
                        "Faites d'un plan une carte : presser, graver, percer, souder"),
                new Step("board_running", "pcb", ModItems.SOLDERING_STATION, GOAL, reached(Milestone.BOARD_RUNNING),
                        "It's Alive", "En service", "Place a board and power it",
                        "Posez une carte et alimentez-la"),

                // ---- Ère 1 : relais ----
                task("coil_winder", "workbench", ModItems.COIL_WINDER, "Many Turns", "Tours et détours",
                        "Craft a coil winder", "Fabriquez une bobineuse"),
                task("relay", "coil_winder", ModItems.RELAY, "Remote Contact", "Contact à distance",
                        "Make a relay: a small current that switches another one",
                        "Fabriquez un relais : un petit courant qui en commande un autre"),
                new Step("relay_click", "relay", ModItems.CONTACTOR, GOAL, reached(Milestone.RELAY_CLICKED),
                        "Click-Clack", "Clic-clac", "Hear a relay click on one of your boards",
                        "Entendez un relais claquer sur l'une de vos cartes"),

                // ---- Ère 2 : tubes ----
                task("vacuum_pump", "relay", ModItems.VACUUM_PUMP, "Nothing Inside", "Du vide en boîte",
                        "Craft a vacuum pump", "Fabriquez une pompe à vide"),
                task("triode", "vacuum_pump", ModItems.TRIODE, "Third Electrode", "La troisième électrode",
                        "Make a triode: the first part that amplifies",
                        "Fabriquez une triode : le premier composant qui amplifie"),
                new Step("tubes_warm", "triode", ModItems.VACUUM_DIODE, GOAL, reached(Milestone.TUBES_WARM),
                        "Warming Up", "Laisser chauffer", "Wait for the tubes of a board to get hot",
                        "Attendez que les tubes d'une carte soient chauds"),

                // ---- Ère 3 : transistors ----
                task("diffusion_furnace", "workbench", ModItems.DIFFUSION_FURNACE, "Useful Impurities",
                        "Impuretés utiles", "Craft a diffusion furnace to dope silicon",
                        "Fabriquez un four à diffusion pour doper le silicium"),
                new Step("transistor", "diffusion_furnace", ModItems.NPN, TASK,
                        hasAny(ModItems.NPN, ModItems.PNP, ModItems.NMOS, ModItems.PMOS),
                        "Turning Point", "Le tournant", "Make a transistor", "Fabriquez un transistor"),
                new Step("part_burnt", "transistor", Items.BLAZE_POWDER, TASK, reached(Milestone.PART_BURNT),
                        "Magic Smoke", "La fumée magique",
                        "Let it out of a part: it cannot be put back in",
                        "Laissez-la s'échapper d'un composant : elle n'y rentre plus"),
                new Step("gate", "transistor", ModItems.INVENTION_SHEET, GOAL, reached(Milestone.GATE_INVENTED),
                        "Eureka!", "Eurêka !", "Wire a logic gate and have it accepted by the test bench",
                        "Câblez une porte logique et faites-la accepter par le banc de test"),
                new Step("nand", "gate", ModItems.NMOS, TASK, reached(Milestone.NAND_INVENTED),
                        "Universal Gate", "Bonne à tout faire",
                        "Invent a NAND: every other gate can be built from it",
                        "Inventez une NAND : toutes les autres portes peuvent se faire avec elle"),
                task("logic_workbench", "gate", ModItems.LOGIC_WORKBENCH, "Black Boxes", "Boîtes noires",
                        "Craft a logic workbench to assemble your gates",
                        "Fabriquez un établi logique pour assembler vos portes"),
                new Step("memory", "gate", ModItems.QUARTZ_CRYSTAL, GOAL, reached(Milestone.MEMORY_INVENTED),
                        "One Bit to Remember", "Un bit pour se souvenir", "Invent a latch or a flip-flop",
                        "Inventez un verrou ou une bascule"),

                // ---- Branche facultative : le synthé modulaire ----
                new Step("synth_module", "transistor", ModItems.JACK, GOAL, reached(Milestone.MODULE_INVENTED),
                        "First Module", "Premier module",
                        "Wire a sound circuit and have it accepted by the test bench",
                        "Câblez un circuit sonore et faites-le accepter par le banc de test"),
                new Step("synth_rack", "synth_module", ModItems.AUDIO_SPEAKER, GOAL, reached(Milestone.RACK_PLAYING),
                        "Can You Hear It?", "Vous entendez ?",
                        "Have a synth rack play one of your modules through a speaker",
                        "Faites jouer l'un de vos modules par un rack, sur un haut-parleur"),
                new Step("synth_sequencer", "synth_rack", ModItems.AUDIO_RACK, GOAL,
                        reached(Milestone.SEQUENCER_PLAYING), "Machine Music", "La machine joue seule",
                        "Open a gate of the rack from the bus of one of your boards",
                        "Ouvrez une porte du rack depuis le bus de l'une de vos cartes"),

                // ---- Ère 4 : circuits intégrés ----
                task("ingot", "logic_workbench", ModItems.SILICON_INGOT, "Single Crystal", "Un seul cristal",
                        "Pull a silicon ingot", "Tirez un lingot de silicium"),
                task("wafer", "ingot", ModItems.WAFER, "Mirror Finish", "Poli comme un miroir",
                        "Slice and polish a wafer", "Sciez et polissez un wafer"),
                task("clean_room", "wafer", ModItems.CLEAN_ROOM_FILTER, "War on Dust", "Chasse à la poussière",
                        "Craft a filter unit: one speck of dust can kill a chip",
                        "Fabriquez une unité de filtration : un seul grain de poussière peut tuer une puce"),
                task("mask_set", "wafer", ModItems.MASK_SET, "Negatives", "Négatifs",
                        "Get a mask set made from one of your plans",
                        "Obtenez un jeu de masques tiré de l'un de vos plans"),
                new Step("chip", "mask_set", ModItems.CHIP, GOAL, has(ModItems.CHIP), "Set in Silicon",
                        "Gravé dans le silicium", "Get a tested and packaged chip",
                        "Obtenez une puce testée et mise en boîtier"),
                new Step("analog_chip", "chip", ModItems.OP_AMP, TASK, hasAny(ModItems.REGULATOR,
                        ModItems.OP_AMP, ModItems.OP_AMP_AUDIO, ModItems.OTA),
                        "Neither 0 nor 1", "Ni 0 ni 1", "Make a 5 V regulator, an op-amp or an OTA",
                        "Fabriquez un régulateur 5 V, un AOP ou un OTA"),

                // ---- Ère 5 : processeurs ----
                new Step("reference_cpu", "chip", ModItems.MACRO_PLAN, TASK, reached(Milestone.REFERENCE_CPU),
                        "Brain in a Kit", "Un cerveau en kit",
                        "Invent the three CMOS gates that open the plan of the reference processor",
                        "Inventez les trois portes CMOS qui ouvrent le plan du processeur de référence"),
                task("chassis", "chip", ModItems.CHASSIS, "Backplane", "Fond de panier",
                        "Craft a computer chassis", "Fabriquez un châssis d'ordinateur"),
                new Step("computer", "chassis", ModItems.TERMINAL, GOAL, reached(Milestone.COMPUTER_RUNNING),
                        "Hello, World!", "Bonjour, monde !", "Have a computer run a program",
                        "Faites exécuter un programme à un ordinateur"),
                new Step("cpu_certified", "computer", ModItems.CERTIFICATION_BENCH, CHALLENGE,
                        reached(Milestone.CPU_CERTIFIED), "By the Book", "Conforme",
                        "Have a processor of your own design certified as RV32I",
                        "Faites certifier RV32I un processeur que vous avez dessiné"),
                new Step("own_cpu", "cpu_certified", ModItems.CPU_CARD, CHALLENGE,
                        reached(Milestone.OWN_CPU_RUNNING), "From Copper to Code", "Du cuivre au code",
                        "Run a program on a processor drawn gate by gate",
                        "Exécutez un programme sur un processeur dessiné porte par porte"),

                // ---- Défis notés ----
                new Step("challenge_passed", "workbench", ModItems.CHALLENGE_BENCH, GOAL,
                        reached(Milestone.CHALLENGE_PASSED), "Up to Spec", "Dans les clous",
                        "Have a circuit accepted by the challenge bench",
                        "Faites accepter un circuit par le banc de défis"),
                new Step("reference_beaten", "challenge_passed", Items.TARGET, GOAL,
                        reached(Milestone.REFERENCE_BEATEN), "Better Than the Book", "Mieux que le corrigé",
                        "Beat the reference circuit of a challenge on one measure",
                        "Battez le circuit de référence d'un défi sur une mesure"),
                new Step("all_challenges", "reference_beaten", Items.DIAMOND, CHALLENGE,
                        reached(Milestone.ALL_CHALLENGES), "Nothing Left to Prove", "Plus rien à prouver",
                        "Pass every challenge of the bench", "Réussissez tous les défis du banc"));
    }

    @Override
    public void generate(HolderLookup.Provider registries, Consumer<AdvancementHolder> saver,
                         ExistingFileHelper files) {
        Map<String, AdvancementHolder> saved = new HashMap<>();
        for (Step step : steps()) {
            boolean root = step.name().equals(ROOT);
            boolean important = step.type() != TASK;
            Advancement.Builder builder = Advancement.Builder.advancement()
                    .display(step.icon(), Component.translatable(step.titleKey()),
                            Component.translatable(step.descriptionKey()), root ? BACKGROUND : null, step.type(),
                            !root, important, false) // seuls les grands progrès sont annoncés à tous
                    .addCriterion("done", step.criterion());
            if (!root) {
                builder.parent(saved.get(step.parent()));
            }
            saved.put(step.name(), builder.save(saver,
                    ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, step.name()), files));
        }
    }
}
