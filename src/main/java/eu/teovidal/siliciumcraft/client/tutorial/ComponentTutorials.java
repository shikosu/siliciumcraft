package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Tutoriels des machines qui font les composants des ères 0 à 3 ({@code docs/07-FABRICATION.md}). */
final class ComponentTutorials {

    private ComponentTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("wire_drawer", TutorialTopic.COMPONENTS,
                        "Drawing copper wire", "Tirer du fil de cuivre",
                        Workshop.stage(ModBlocks.WIRE_DRAWER.get()),
                        List.of(ModBlocks.WIRE_DRAWER), ComponentTutorials::wireDrawer),
                new Tutorial("coil_winder", TutorialTopic.COMPONENTS,
                        "Winding coils and relays", "Bobiner inductances et relais",
                        Workshop.stage(ModBlocks.COIL_WINDER.get()),
                        List.of(ModBlocks.COIL_WINDER), ComponentTutorials::coilWinder),
                new Tutorial("vacuum_pump", TutorialTopic.COMPONENTS,
                        "Making vacuum tubes", "Fabriquer des tubes à vide",
                        Workshop.stage(ModBlocks.VACUUM_PUMP.get()),
                        List.of(ModBlocks.VACUUM_PUMP), ComponentTutorials::vacuumPump),
                new Tutorial("diffusion_furnace", TutorialTopic.COMPONENTS,
                        "Making diodes and transistors", "Fabriquer diodes et transistors",
                        Workshop.stage(ModBlocks.DIFFUSION_FURNACE.get()),
                        List.of(ModBlocks.DIFFUSION_FURNACE), ComponentTutorials::diffusionFurnace));
    }

    private static void wireDrawer(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.WIRE_DRAWER,
                "The wire drawer pulls copper through ever smaller holes, until it is a wire.",
                "La tréfileuse tire le cuivre à travers des trous de plus en plus fins, jusqu'au fil.");
        shop.feed("One copper ingot gives 8 wires.", "Un lingot de cuivre donne 8 fils.", Items.COPPER_INGOT);
        shop.run();
        shop.deliver(ModItems.COPPER_WIRE,
                "Copper wire goes into almost every component of the mod.",
                "Le fil de cuivre entre dans presque tous les composants du mod.");
        shop.feed("Two ingots and paper, as insulation, give a power cable instead.",
                "Deux lingots et du papier, pour l'isolant, donnent plutôt un câble de puissance.",
                new ItemStack(Items.PAPER), new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.COPPER_INGOT));
        shop.run();
        shop.deliver(ModItems.POWER_CABLE,
                "It carries 40 A, against 16 A for copper cable.",
                "Il transporte 40 A, contre 16 A pour le câble de cuivre.");
    }

    private static void coilWinder(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.COIL_WINDER,
                "The coil winder turns copper wire around an iron core: this makes an electromagnet.",
                "La bobineuse enroule du fil de cuivre sur un noyau de fer : on obtient un électroaimant.");
        shop.feed("An iron nugget and 2 wires give 2 inductors.",
                "Une pépite de fer et 2 fils donnent 2 bobines.",
                new ItemStack(Items.IRON_NUGGET), ModItems.COPPER_WIRE.toStack(2));
        shop.run();
        shop.deliver(ModItems.INDUCTOR,
                "An inductor resists changes in current: filters, oscillators, power supplies.",
                "Une bobine s'oppose aux variations du courant : filtres, oscillateurs, alimentations.");
        shop.feed("A gold nugget for the contacts, an iron ingot and 4 wires give 2 relays.",
                "Une pépite d'or pour les contacts, un lingot de fer et 4 fils donnent 2 relais.",
                new ItemStack(Items.GOLD_NUGGET), new ItemStack(Items.IRON_INGOT), ModItems.COPPER_WIRE.toStack(4));
        shop.run();
        shop.deliver(ModItems.RELAY,
                "A relay is a switch moved by a coil: the first step towards logic.",
                "Un relais est un interrupteur actionné par une bobine : le premier pas vers la logique.");
        shop.tip("Without gold, an iron ingot and 8 wires make a transformer. So put the gold in first.",
                "Sans or, un lingot de fer et 8 fils font un transformateur. Mettez donc l'or en premier.");
    }

    private static void vacuumPump(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.VACUUM_PUMP,
                "The vacuum pump empties a glass bulb and seals it. In a vacuum, electrons fly freely.",
                "La pompe à vide vide une ampoule de verre et la scelle. Dans le vide, les électrons volent.");
        shop.feed("Glass bottle, iron nugget for the anode, coal for the filament, and a copper wire.",
                "Fiole, pépite de fer pour l'anode, charbon pour le filament, et un fil de cuivre.",
                Items.GLASS_BOTTLE, Items.IRON_NUGGET, Items.COAL, ModItems.COPPER_WIRE);
        shop.run();
        shop.deliver(ModItems.VACUUM_DIODE,
                "This is a vacuum diode: the current only flows one way.",
                "C'est une diode à vide : le courant n'y passe que dans un sens.");
        shop.feed("Add a grid between the two, and you control the current.",
                "Ajoutez une grille entre les deux, et vous commandez le courant.",
                ModItems.TUBE_GRID, Items.GLASS_BOTTLE, Items.IRON_NUGGET, Items.COAL, ModItems.COPPER_WIRE);
        shop.run();
        shop.deliver(ModItems.TRIODE,
                "The triode amplifies: a small voltage on the grid steers a large current.",
                "La triode amplifie : une petite tension sur la grille commande un gros courant.");
        shop.warn("Put the grid in first. Otherwise the pump starts at once, and makes a diode.",
                "Mettez la grille en premier. Sinon, la pompe démarre aussitôt et fait une diode.");
    }

    private static void diffusionFurnace(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.DIFFUSION_FURNACE,
                "The diffusion furnace sends impurities into silicon, layer by layer.",
                "Le four à diffusion fait entrer des impuretés dans le silicium, couche par couche.");
        shop.feed("Bone meal makes an N layer, rich in electrons. Clay makes a P layer, short of them.",
                "La poudre d'os fait une couche N, riche en électrons. L'argile, une couche P, qui en manque.",
                Items.BONE_MEAL, Items.CLAY_BALL, Items.BONE_MEAL);
        shop.feed("Then one silicon, and 3 copper wires for the legs.",
                "Puis un silicium, et 3 fils de cuivre pour les pattes.",
                ModItems.RAW_SILICON.toStack(), ModItems.COPPER_WIRE.toStack(3));
        shop.run();
        shop.deliver(ModItems.NPN,
                "N, P, N: here are 4 NPN transistors. With P, N, P you get PNP ones.",
                "N, P, N : voici 4 transistors NPN. Avec P, N, P, vous obtenez des PNP.");
        shop.feed("Replace the middle layer with a glass pane, an insulator: N, glass, N.",
                "Remplacez la couche du milieu par une vitre, un isolant : N, vitre, N.",
                Items.BONE_MEAL, Items.GLASS_PANE, Items.BONE_MEAL);
        shop.run();
        shop.deliver(ModItems.NMOS,
                "This is an NMOS transistor. With P on both sides, it is a PMOS. The two together make CMOS gates.",
                "C'est un transistor NMOS. Avec P des deux côtés, un PMOS. Les deux ensemble font les portes CMOS.");
        shop.tip("Two layers are enough for a diode: P then N, with 2 wires. Add glowstone dust for an LED.",
                "Deux couches suffisent pour une diode : P puis N, avec 2 fils. Ajoutez de la glowstone pour une LED.");
    }
}
