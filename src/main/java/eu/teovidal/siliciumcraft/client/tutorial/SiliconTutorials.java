package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** Tutoriels de la chaîne du silicium ({@code docs/07-FABRICATION.md}). */
final class SiliconTutorials {

    private static final int ROW_X = 3;
    private static final int SHORT_WORK_TICKS = 35;

    private SiliconTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("silicon_chain", TutorialTopic.SILICON,
                        "From quartz to the chip", "Du quartz à la puce",
                        new Stage(7)
                                .put(ROW_X, 1, 0, ModBlocks.ARC_FURNACE.get(), Direction.WEST)
                                .put(ROW_X, 1, 1, ModBlocks.CRYSTAL_PULLER.get(), Direction.WEST)
                                .put(ROW_X, 1, 2, ModBlocks.WAFER_SAW.get(), Direction.WEST)
                                .put(ROW_X, 1, 3, ModBlocks.CONTACT_ALIGNER.get(), Direction.WEST)
                                .put(ROW_X, 1, 4, ModBlocks.PROCESS_STATION.get(), Direction.WEST)
                                .put(ROW_X, 1, 5, ModBlocks.CHIP_TESTER.get(), Direction.WEST),
                        List.of(ModItems.CHIP, ModItems.WAFER, ModItems.RAW_SILICON), SiliconTutorials::chain),
                new Tutorial("arc_furnace", TutorialTopic.SILICON,
                        "Making silicon", "Produire du silicium",
                        Workshop.stage(ModBlocks.ARC_FURNACE.get()),
                        List.of(ModBlocks.ARC_FURNACE, ModItems.RAW_SILICON, ModItems.ALUMINIUM_INGOT),
                        SiliconTutorials::arcFurnace),
                new Tutorial("crystal_puller", TutorialTopic.SILICON,
                        "Growing a single crystal", "Tirer un monocristal",
                        Workshop.stage(ModBlocks.CRYSTAL_PULLER.get()),
                        List.of(ModBlocks.CRYSTAL_PULLER, ModItems.SILICON_INGOT), SiliconTutorials::crystalPuller),
                new Tutorial("wafer_saw", TutorialTopic.SILICON,
                        "Slicing the ingot", "Trancher le lingot",
                        Workshop.stage(ModBlocks.WAFER_SAW.get()),
                        List.of(ModBlocks.WAFER_SAW), SiliconTutorials::waferSaw),
                new Tutorial("contact_aligner", TutorialTopic.SILICON,
                        "Printing the circuit", "Imprimer le circuit",
                        Workshop.stage(ModBlocks.CONTACT_ALIGNER.get()),
                        List.of(ModBlocks.CONTACT_ALIGNER, ModItems.MASK_SET), d -> {
                            Workshop shop = expose(d, MachineKind.CONTACT_ALIGNER, Lithography.T1,
                                    "The contact aligner prints your circuit on silicon, with light. This is tier 1.",
                                    "L'aligneur par contact imprime votre circuit sur le silicium, à la lumière. C'est le tier 1.");
                            shop.tip("Coarse, but the least sensitive to dust. Its gates are already twice as fast.",
                                    "Grossier, mais le moins sensible aux poussières. Ses portes vont déjà deux fois plus vite.");
                        }),
                new Tutorial("wafer_stepper", TutorialTopic.SILICON,
                        "Etching finer", "Graver plus fin",
                        Workshop.stage(ModBlocks.WAFER_STEPPER.get()),
                        List.of(ModBlocks.WAFER_STEPPER, ModItems.MASK_SET), d -> {
                            Workshop shop = expose(d, MachineKind.WAFER_STEPPER, Lithography.T2,
                                    "The wafer stepper prints a reduced image of the mask, chip after chip. This is tier 2.",
                                    "Le photorépéteur imprime une image réduite du masque, puce après puce. C'est le tier 2.");
                            shop.tip("Transistors 10 times smaller, gates 6 times faster than on a board.",
                                    "Des transistors 10 fois plus petits, des portes 6 fois plus rapides que sur une carte.");
                            shop.warn("Dust does 3 times more damage than at tier 1: work in a clean room.",
                                    "Les poussières font 3 fois plus de dégâts qu'au tier 1 : travaillez en salle blanche.");
                        }),
                new Tutorial("excimer_scanner", TutorialTopic.SILICON,
                        "The finest etching", "La gravure la plus fine",
                        Workshop.stage(ModBlocks.EXCIMER_SCANNER.get()),
                        List.of(ModBlocks.EXCIMER_SCANNER, ModItems.MASK_SET), d -> {
                            Workshop shop = expose(d, MachineKind.EXCIMER_SCANNER, Lithography.T3,
                                    "The excimer scanner prints with deep ultraviolet laser light. This is tier 3.",
                                    "Le scanner à excimère imprime avec un laser ultraviolet profond. C'est le tier 3.");
                            shop.tip("Transistors 100 times smaller than at tier 1, gates 20 times faster than on a board.",
                                    "Des transistors 100 fois plus petits qu'au tier 1, des portes 20 fois plus rapides que sur une carte.");
                            shop.warn("Dust does 10 times more damage than at tier 1: the clean room is a must.",
                                    "Les poussières font 10 fois plus de dégâts qu'au tier 1 : la salle blanche est indispensable.");
                        }),
                new Tutorial("process_station", TutorialTopic.SILICON,
                        "Building the chip layer by layer", "Bâtir la puce couche par couche",
                        Workshop.stage(ModBlocks.PROCESS_STATION.get()),
                        List.of(ModBlocks.PROCESS_STATION, ModItems.WAFER), SiliconTutorials::processStation),
                new Tutorial("chip_tester", TutorialTopic.SILICON,
                        "Testing and packaging the chips", "Tester et emballer les puces",
                        Workshop.stage(ModBlocks.CHIP_TESTER.get()),
                        List.of(ModBlocks.CHIP_TESTER, ModItems.CHIP), SiliconTutorials::chipTester),
                new Tutorial("clean_room_filter", TutorialTopic.SILICON,
                        "Building a clean room", "Construire une salle blanche",
                        cleanRoomStage(),
                        List.of(ModBlocks.CLEAN_ROOM_FILTER, ModBlocks.CONTACT_ALIGNER, ModBlocks.WAFER_STEPPER,
                                ModBlocks.EXCIMER_SCANNER, ModBlocks.PROCESS_STATION, ModItems.CLEAN_SUIT_HELMET,
                                ModItems.CLEAN_SUIT_CHESTPLATE, ModItems.CLEAN_SUIT_LEGGINGS,
                                ModItems.CLEAN_SUIT_BOOTS), SiliconTutorials::cleanRoom));
    }

    private static void chain(Director d) {
        BlockPos furnace = d.at(ROW_X, 1, 0);
        BlockPos puller = d.at(ROW_X, 1, 1);
        BlockPos saw = d.at(ROW_X, 1, 2);
        BlockPos aligner = d.at(ROW_X, 1, 3);
        BlockPos station = d.at(ROW_X, 1, 4);
        BlockPos tester = d.at(ROW_X, 1, 5);
        for (BlockPos machine : List.of(furnace, puller, saw, aligner, station, tester)) {
            d.reveal(Direction.UP, machine);
        }
        d.say(d.top(tester),
                "Six machines turn quartz into chips. The power cables are not shown here.",
                "Six machines font du quartz des puces. Les câbles d'énergie ne sont pas montrés ici.");
        d.insert(Items.QUARTZ, furnace);
        d.insert(Items.COAL, furnace);
        work(d, furnace, MachineKind.ARC_FURNACE);
        d.say(d.face(furnace, Direction.WEST),
                "1. The arc furnace takes the oxygen out of quartz: silicon is left.",
                "1. Le four à arc retire l'oxygène du quartz : il reste le silicium.");
        d.carry(ModItems.RAW_SILICON, furnace, puller);
        work(d, puller, MachineKind.CRYSTAL_PULLER);
        d.say(d.face(puller, Direction.WEST),
                "2. The puller melts it, and draws out one single crystal.",
                "2. La tireuse le fait fondre, et en tire un seul cristal.");
        d.carry(ModItems.SILICON_INGOT, puller, saw);
        work(d, saw, MachineKind.WAFER_SAW);
        d.say(d.face(saw, Direction.WEST),
                "3. The saw slices the ingot into 8 polished wafers.",
                "3. La scie tranche le lingot en 8 wafers polis.");
        d.carry(ModItems.WAFER, saw, aligner);
        d.sayDuring(PonderPalette.WHITE, d.face(aligner, Direction.WEST),
                "4. Lithography prints one layer, the process station builds it, and so on: 7 round trips at least.",
                "4. La lithographie imprime une couche, la station la réalise, et on recommence : 7 fois au moins.",
                () -> {
                    for (int layer = 0; layer < 2; layer++) {
                        work(d, aligner, MachineKind.CONTACT_ALIGNER);
                        d.carry(ModItems.WAFER, aligner, station);
                        work(d, station, MachineKind.PROCESS_STATION);
                        if (layer == 0) {
                            d.carry(ModItems.WAFER, station, aligner);
                        }
                    }
                });
        d.carry(ModItems.WAFER, station, tester);
        work(d, tester, MachineKind.CHIP_TESTER);
        d.eject(ModItems.CHIP.toStack(), tester, Direction.WEST, 130);
        d.tip(d.face(tester, Direction.WEST),
                "5. The tester cuts the wafer, sorts the chips and packages the good ones.",
                "5. Le testeur découpe le wafer, trie les puces et met les bonnes en boîtier.");
    }

    private static void work(Director d, BlockPos machine, MachineKind kind) {
        d.work(machine, kind, Workshop.seconds(kind), SHORT_WORK_TICKS);
    }

    private static void arcFurnace(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.ARC_FURNACE,
                "Quartz is silicon bound to oxygen. The arc furnace separates them.",
                "Le quartz est du silicium lié à de l'oxygène. Le four à arc les sépare.");
        shop.feed("One quartz and 2 coal: at 1900 °C, the carbon carries the oxygen away.",
                "Un quartz et 2 charbons : vers 1900 °C, le carbone emporte l'oxygène.",
                new ItemStack(Items.QUARTZ), new ItemStack(Items.COAL, 2));
        shop.run();
        shop.deliver(ModItems.RAW_SILICON,
                "This silicon is enough for transistors, but its crystals are still jumbled.",
                "Ce silicium suffit pour des transistors, mais ses cristaux sont encore en désordre.");
        shop.tip("For chips, it takes a single crystal: see the crystal puller.",
                "Pour des puces, il faut un seul cristal : c'est le travail de la tireuse.");
        shop.tip("Clay works too: 2 balls and 3 coal give aluminium, for polarized capacitors.",
                "L'argile passe aussi : 2 mottes et 3 charbons donnent l'aluminium des condensateurs polarisés.");
    }

    private static void crystalPuller(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.CRYSTAL_PULLER,
                "The puller dips a seed in molten silicon and lifts it slowly: the crystal grows in order.",
                "La tireuse trempe un germe dans le silicium fondu et le remonte : le cristal grandit en ordre.");
        shop.warn("It needs 48 V, where most machines of the chain need 24 V. Set your generator.",
                "Il lui faut 48 V, alors que la plupart des machines de la chaîne sont en 24 V. Réglez votre générateur.");
        shop.feed("8 silicon and a clay ball, which makes the crystal P type.",
                "8 siliciums et une motte d'argile, qui rend le cristal de type P.",
                ModItems.RAW_SILICON.toStack(8), new ItemStack(Items.CLAY_BALL));
        shop.run();
        shop.deliver(ModItems.SILICON_INGOT,
                "Here is a single-crystal ingot, enough for 8 wafers.",
                "Voici un lingot monocristallin, de quoi faire 8 wafers.");
        shop.feed("Melt an ingot again to purify it.", "Refondez un lingot pour le purifier.",
                ModItems.SILICON_INGOT);
        shop.run();
        shop.deliver(ModItems.REFINED_SILICON_INGOT,
                "A refined ingot has 5 times fewer defects: far more good chips.",
                "Un lingot purifié a 5 fois moins de défauts : bien plus de puces bonnes.");
    }

    private static void waferSaw(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.WAFER_SAW,
                "The saw slices the ingot into thin discs, and polishes them like mirrors.",
                "La scie tranche le lingot en disques minces, et les polit comme des miroirs.");
        shop.feed("Put in an ingot, plain or refined.", "Mettez-y un lingot, ordinaire ou purifié.",
                ModItems.SILICON_INGOT);
        shop.run();
        shop.deliver(ModItems.WAFER,
                "You get 8 wafers. Each one will carry many identical chips.",
                "Vous obtenez 8 wafers. Chacun portera de nombreuses puces identiques.");
        shop.tip("Next step: lithography, starting with the contact aligner.",
                "Étape suivante : la lithographie, en commençant par l'aligneur par contact.");
    }

    /** Les trois machines de lithographie servent de la même façon : les masques, puis chaque couche. */
    private static Workshop expose(Director d, MachineKind kind, Lithography tier, String english, String french) {
        int layers = tier.steps().size();
        Workshop shop = Workshop.open(d, kind, english, french);
        shop.feed("First, the masks: %s blanks, and your logic plan, which is not consumed."
                        .replace("%s", Integer.toString(layers)),
                "D'abord les masques : %s masques vierges, et votre plan logique, qui n'est pas consommé."
                        .replace("%s", Integer.toString(layers)),
                ModItems.LOGIC_PLAN.toStack(), ModItems.MASK_BLANK.toStack(layers));
        shop.run(layers * Workshop.seconds(kind)); // un masque dure autant qu'une insolation
        shop.deliver(ModItems.MASK_SET,
                "The mask set holds the drawing of every layer. It serves again and again.",
                "Le jeu de masques porte le tracé de chaque couche. Il resservira autant que vous voudrez.");
        shop.feed("Then a wafer, the mask set, and one photoresist: the light hardens the pattern.",
                "Puis un wafer, le jeu de masques et une résine photosensible : la lumière y grave le motif.",
                ModItems.WAFER, ModItems.MASK_SET, ModItems.PHOTORESIST);
        shop.run();
        shop.deliver(ModItems.WAFER,
                "The wafer goes to the process station, then comes back for the next layer: " + layers + " in all.",
                "Le wafer passe à la station de procédé, puis revient pour la couche suivante : " + layers
                        + " en tout.");
        return shop;
    }

    private static void processStation(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.PROCESS_STATION,
                "Lithography only draws. The process station really builds each layer in the silicon.",
                "La lithographie ne fait que dessiner. La station de procédé réalise chaque couche.");
        shop.feed("It takes an exposed wafer, and the material of the layer. Here, gas grows an oxide.",
                "Il lui faut un wafer insolé et la matière de la couche. Ici, un gaz fait pousser un oxyde.",
                ModItems.WAFER, ModItems.PROCESS_GAS);
        shop.run();
        shop.deliver(ModItems.WAFER,
                "One layer done. Point at the wafer: its tooltip names the next one.",
                "Une couche de faite. Pointez le wafer : son infobulle annonce la suivante.");
        shop.feed("Bone meal dopes the N zones, clay the P zones, and copper wire makes the tracks.",
                "La poudre d'os dope les zones N, l'argile les zones P, et le fil de cuivre fait les pistes.",
                Items.BONE_MEAL, Items.CLAY_BALL, ModItems.COPPER_WIRE);
        shop.tip("7 layers at tier 1, 9 at tier 2, 11 at tier 3: each one adds a level of wiring.",
                "7 couches au tier 1, 9 au tier 2, 11 au tier 3 : chaque tier ajoute un niveau de pistes.");
        shop.warn("Every pass collects dust. In the open air, a large chip hardly ever survives.",
                "Chaque passage ramasse des poussières. À l'air libre, une grande puce n'y survit presque jamais.");
    }

    private static void chipTester(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.CHIP_TESTER,
                "The tester checks each chip of the wafer, cuts it out and puts it in a package.",
                "Le testeur vérifie chaque puce du wafer, la découpe et la met en boîtier.");
        shop.feed("A finished wafer, its plan, which is not consumed, and packages: DIP up to 40 pins, then QFP.",
                "Un wafer fini, son plan, non consommé, et des boîtiers : DIP jusqu'à 40 broches, QFP au-delà.",
                ModItems.WAFER, ModItems.LOGIC_PLAN, ModItems.DIP_PACKAGE);
        shop.run();
        shop.deliver(ModItems.CHIP,
                "The good chips come out packaged. The others become scrap, which can be melted again.",
                "Les bonnes puces sortent en boîtier. Les autres deviennent des rebuts, à refondre.");
        shop.tip("A small chip often escapes the defects, a large one rarely does.",
                "Une petite puce échappe souvent aux défauts, une grande rarement.");
        shop.tip("Three ways to get more good chips: a clean room, a refined ingot, a finer etching.",
                "Trois moyens d'avoir plus de puces bonnes : salle blanche, lingot purifié, gravure plus fine.");
    }

    // ---- Salle blanche ----

    private static final int ROOF_Y = 3;

    /** Une cloche de verre de 3 × 3 × 2 blocs, son filtre au plafond et son alimentation sur le toit. */
    private static Stage cleanRoomStage() {
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        return new Stage(5)
                .fill(0, 1, 0, 4, ROOF_Y, 4, Blocks.GLASS)
                .fill(1, 1, 1, 3, ROOF_Y - 1, 3, Blocks.AIR)
                .put(0, 1, 2, door)
                .put(0, 2, 2, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER))
                .put(2, 1, 3, ModBlocks.CONTACT_ALIGNER.get(), Direction.NORTH)
                .put(2, ROOF_Y, 2, ModBlocks.CLEAN_ROOM_FILTER.get(), Direction.DOWN)
                .fill(2, ROOF_Y + 1, 2, 2, ROOF_Y + 1, 3, ModBlocks.COPPER_CABLE.get())
                .put(2, ROOF_Y + 1, 4, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH);
    }

    private static void cleanRoom(Director d) {
        BlockPos machine = d.at(2, 1, 3);
        BlockPos filter = d.at(2, ROOF_Y, 2);
        BlockPos generator = d.at(2, ROOF_Y + 1, 4);
        Vec3 air = new Vec3(2.5, 2.2, 2.5);
        Vec3 door = d.face(d.at(0, 2, 2), Direction.WEST);
        d.ponder().scaleSceneView(0.72F); // la pièce et son toit sont hauts : tout doit tenir sous le titre
        d.ponder().setSceneOffsetY(-1);
        d.reveal(Direction.UP, machine);
        dust(d, air, 120);
        d.warn(d.face(machine, Direction.WEST),
                "A speck of dust is larger than a transistor: wherever it lands, the chip is dead.",
                "Une poussière est plus grosse qu'un transistor : là où elle tombe, la puce est morte.");
        d.revealBox(Direction.UP, d.at(0, 1, 0), d.at(4, ROOF_Y - 1, 0));
        d.revealBox(Direction.UP, d.at(4, 1, 1), d.at(4, ROOF_Y - 1, 4));
        d.revealBox(Direction.UP, d.at(0, 1, 4), d.at(3, ROOF_Y - 1, 4));
        d.revealBox(Direction.UP, d.at(0, 1, 1), d.at(0, ROOF_Y - 1, 3));
        d.revealBox(Direction.UP, d.at(0, ROOF_Y, 0), d.at(4, ROOF_Y, 4));
        d.say(door,
                "Enclose your machines in an airtight room, 4096 m³ at most, and close the door.",
                "Enfermez vos machines dans une pièce étanche, de 4096 m³ au plus, et fermez la porte.");
        d.reveal(Direction.UP, generator);
        d.lay(d.at(2, ROOF_Y + 1, 3), d.at(2, ROOF_Y + 1, 2));
        d.light(generator, true);
        d.light(filter, true);
        d.current(Wire.COPPER, 1.5, generator, d.at(2, ROOF_Y + 1, 2), filter);
        d.say(d.face(d.at(2, ROOF_Y + 1, 2), Direction.WEST),
                "The filter takes a block of the ceiling or a wall: it blows inside, and plugs in outside, on 24 V.",
                "Le filtre remplace un bloc du plafond ou d'un mur : il souffle dedans et se branche dehors, en 24 V.");
        d.click(d.top(filter), Pointing.DOWN, null);
        Shown iso = d.screen(d.top(d.at(0, ROOF_Y, 4)), Pointing.DOWN, "ISO 9");
        d.pause(25);
        d.stop(iso);
        iso = d.screen(d.top(d.at(0, ROOF_Y, 4)), Pointing.DOWN, "ISO 8");
        d.pause(25);
        d.stop(iso);
        iso = d.screen(d.top(d.at(0, ROOF_Y, 4)), Pointing.DOWN, "ISO 7");
        d.say(door,
                "Click the filter to read the class of the air. One class less is 10 times fewer particles.",
                "Cliquez sur le filtre pour lire la classe de l'air. Une classe de moins, 10 fois moins de particules.");
        d.stop(iso);
        d.warn(door,
                "You are the main source of dust. The full suit cuts it to 11 %%.",
                "La première source de poussières, c'est vous. La combinaison complète en laisse 11 %%.");
        d.tip(door,
                "An airlock is a small filtered room between two doors: never open both at once.",
                "Un sas est une petite pièce filtrée entre deux portes : n'ouvrez jamais les deux à la fois.");
    }

    /** Poussières en suspension autour d'un point. */
    private static void dust(Director d, Vec3 around, int ticks) {
        var effects = d.ponder().effects();
        for (Vec3 offset : List.of(new Vec3(-0.8, 0, -0.6), new Vec3(0.7, 0.4, 0.5), new Vec3(0, 0.7, -0.2))) {
            effects.emitParticles(around.add(offset),
                    effects.simpleParticleEmitter(ParticleTypes.WHITE_ASH, Vec3.ZERO), 1.5F, ticks);
        }
    }
}
