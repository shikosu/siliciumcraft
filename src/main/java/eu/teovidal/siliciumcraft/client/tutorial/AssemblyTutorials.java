package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.SolderHeater;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Tutoriels de la ligne de montage. Les machines montrent leur façade au nord, vers le spectateur : les
 * panneaux vont donc de l'est à l'ouest, de gauche à droite sur l'écran.
 */
final class AssemblyTutorials {

    private static final int SIZE = 7;
    /** Rangée de la machine, et colonne de son entrée. */
    private static final int ROW_Z = 2;
    private static final int ENTRY_X = 4;
    /** Ligne complète : sept cases de machines, et un convoyeur à chaque bout. */
    private static final int LINE_SIZE = 9;
    private static final int LINE_Z = 4;
    /** Première case de chaque machine de la ligne complète. */
    private static final int PRINTER_X = 7;
    private static final int PLACER_X = 6;
    private static final int OVEN_X = 4;
    private static final int DEPANELER_X = 1;
    private static final int WORK_TICKS = 70;
    /** Traversée du four à l'écran, en ticks : la vraie dure 240. */
    private static final int OVEN_TICKS = 120;
    private static final int TICKS_PER_SECOND = 20;

    private AssemblyTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("assembly_line", TutorialTopic.INDUSTRY,
                        "An assembly line for boards", "Une ligne de montage de cartes", fullLine(),
                        List.of(ModBlocks.SCREEN_PRINTER, ModBlocks.PICK_AND_PLACE, ModBlocks.REFLOW_OVEN,
                                ModBlocks.DEPANELER), AssemblyTutorials::assemblyLine),
                new Tutorial("reel_winder", TutorialTopic.INDUSTRY,
                        "Putting parts on reels", "Mettre des composants en bobine",
                        Workshop.stage(ModBlocks.REEL_WINDER.get()),
                        List.of(ModBlocks.REEL_WINDER), AssemblyTutorials::reelWinder),
                machine(AssemblyKind.PASSIVES_LINE, "Making resistors by the reel", "Des résistances à la bobine",
                        AssemblyTutorials::passivesLine),
                machine(AssemblyKind.DISCRETES_LINE, "Making transistors by the reel", "Des transistors à la bobine",
                        AssemblyTutorials::discretesLine),
                machine(AssemblyKind.ETCHING_LINE, "Etching without stopping", "Graver sans s'arrêter",
                        AssemblyTutorials::etchingLine),
                machine(AssemblyKind.SPINDLE_DRILL, "Drilling four panels at once", "Percer quatre panneaux d'un coup",
                        AssemblyTutorials::spindleDrill),
                machine(AssemblyKind.SCREEN_PRINTER, "Printing solder paste", "Déposer la pâte à braser",
                        AssemblyTutorials::screenPrinter),
                machine(AssemblyKind.PICK_AND_PLACE, "Placing the parts", "Poser les composants",
                        AssemblyTutorials::pickAndPlace),
                machine(AssemblyKind.REFLOW_OVEN, "Melting the solder", "Fondre la soudure",
                        AssemblyTutorials::reflowOven),
                machine(AssemblyKind.INSERTER, "Inserting through-hole parts", "Insérer les composants traversants",
                        AssemblyTutorials::inserter),
                machine(AssemblyKind.WAVE_SOLDERER, "Soldering on a wave", "Souder à la vague",
                        AssemblyTutorials::waveSolderer),
                machine(AssemblyKind.DEPANELER, "Cutting the boards apart", "Séparer les cartes",
                        AssemblyTutorials::depaneler),
                new Tutorial("supervision_station", TutorialTopic.INDUSTRY,
                        "Ordering boards", "Commander des cartes", supervisedLine(),
                        List.of(ModBlocks.SUPERVISION_STATION, ModBlocks.NETWORK_CABLE),
                        AssemblyTutorials::supervision));
    }

    // ---- Décors ----------------------------------------------------------------------------------

    private static Tutorial machine(AssemblyKind kind, String english, String french,
                                    Consumer<Director> script) {
        return new Tutorial(kind.getSerializedName(), TutorialTopic.INDUSTRY, english, french, stage(kind),
                List.of(ModBlocks.assemblyOf(kind)), script);
    }

    /** Une machine entre deux convoyeurs, son générateur derrière elle. */
    private static Stage stage(AssemblyKind kind) {
        Stage stage = new Stage(SIZE)
                .put(ENTRY_X + 1, 1, ROW_Z, ModBlocks.CONVEYOR.get(), Direction.WEST)
                .put(ENTRY_X - kind.cells(), 1, ROW_Z, ModBlocks.CONVEYOR.get(), Direction.WEST)
                .fill(ENTRY_X, 1, ROW_Z + 1, ENTRY_X, 1, ROW_Z + 2, ModBlocks.COPPER_CABLE.get())
                .put(ENTRY_X, 1, ROW_Z + 3, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH);
        return put(stage, kind, ENTRY_X, 1, ROW_Z);
    }

    static Stage put(Stage stage, AssemblyKind kind, int x, int y, int z) {
        for (int part = 0; part < kind.cells(); part++) {
            stage.put(x - part, y, z, Stage.facing(ModBlocks.assemblyOf(kind), Direction.NORTH)
                    .setValue(AssemblyMachineBlock.PART, part));
        }
        return stage;
    }

    private static Stage fullLine() {
        Stage stage = new Stage(LINE_SIZE);
        stage.put(LINE_SIZE - 1, 1, LINE_Z, ModBlocks.CONVEYOR.get(), Direction.WEST)
                .put(0, 1, LINE_Z, ModBlocks.CONVEYOR.get(), Direction.WEST);
        put(stage, AssemblyKind.SCREEN_PRINTER, PRINTER_X, 1, LINE_Z);
        put(stage, AssemblyKind.PICK_AND_PLACE, PLACER_X, 1, LINE_Z);
        put(stage, AssemblyKind.REFLOW_OVEN, OVEN_X, 1, LINE_Z);
        return put(stage, AssemblyKind.DEPANELER, DEPANELER_X, 1, LINE_Z);
    }

    /** Le câble réseau passe sous le sérigraphe et le bras, posés sur des blocs surélevés. */
    private static Stage supervisedLine() {
        Stage stage = new Stage(SIZE)
                .put(5, 1, ROW_Z, ModBlocks.SUPERVISION_STATION.get(), Direction.NORTH)
                .fill(5, 1, ROW_Z + 1, 5, 1, ROW_Z + 2, ModBlocks.COPPER_CABLE.get())
                .put(5, 1, ROW_Z + 3, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH)
                .fill(1, 1, ROW_Z, 4, 1, ROW_Z, ModBlocks.NETWORK_CABLE.get());
        put(stage, AssemblyKind.SCREEN_PRINTER, 3, 2, ROW_Z);
        return stage.put(1, 2, ROW_Z, ModBlocks.ROBOTIC_ARM.get(), Direction.NORTH);
    }

    // ---- Gestes communs ----------------------------------------------------------------------------

    static BlockPos[] cells(Director d, AssemblyKind kind, int x, int y, int z) {
        return cells(d, kind, d.at(x, y, z));
    }

    /** @param entry première case de la machine */
    static BlockPos[] cells(Director d, AssemblyKind kind, BlockPos entry) {
        return IntStream.range(0, kind.cells()).mapToObj(entry::west).toArray(BlockPos[]::new);
    }

    /** La machine arrive avec ses convoyeurs, dit à quoi elle sert, puis se branche. */
    private static BlockPos open(Director d, AssemblyKind kind, String english, String french) {
        BlockPos entry = d.at(ENTRY_X, 1, ROW_Z);
        BlockPos generator = d.at(ENTRY_X, 1, ROW_Z + 3);
        d.reveal(Direction.UP, cells(d, kind, ENTRY_X, 1, ROW_Z));
        d.say(d.top(entry), english, french);
        d.reveal(Direction.UP, d.at(ENTRY_X + 1, 1, ROW_Z), d.at(ENTRY_X - kind.cells(), 1, ROW_Z));
        d.reveal(Direction.UP, generator);
        d.lay(d.at(ENTRY_X, 1, ROW_Z + 2), d.at(ENTRY_X, 1, ROW_Z + 1));
        d.light(generator, true);
        d.say(d.face(d.at(ENTRY_X, 1, ROW_Z + 1), Direction.EAST),
                "Power plug behind the entry: %s\u00a0V, %s\u00a0W.",
                "Prise derrière l'entrée : %s\u00a0V, %s\u00a0W.",
                (int) kind.nominalV(), (int) kind.nominalW());
        return entry;
    }

    /** Un panneau arrive par le convoyeur, est travaillé, et repart transformé. */
    private static void pass(Director d, AssemblyKind kind, ItemStack before, ItemStack after, int ticks) {
        BlockPos entry = d.at(ENTRY_X, 1, ROW_Z);
        BlockPos in = d.at(ENTRY_X + 1, 1, ROW_Z);
        BlockPos out = d.at(ENTRY_X - kind.cells(), 1, ROW_Z);
        d.run(true, in, out);
        Shown arriving = d.ride(before, in, entry);
        d.pause(TICKS_PER_SECOND / 2);
        d.stop(arriving);
        Shown current = d.current(Wire.COPPER, 3, d.at(ENTRY_X, 1, ROW_Z + 3), entry);
        d.process(before, ticks, cells(d, kind, ENTRY_X, 1, ROW_Z));
        d.stop(current);
        Shown leaving = d.ride(after, d.at(ENTRY_X - kind.cells() + 1, 1, ROW_Z), out);
        d.pause(TICKS_PER_SECOND);
        d.stop(leaving);
    }

    // ---- Scénarios -------------------------------------------------------------------------------

    private static void assemblyLine(Director d) {
        BlockPos printer = d.at(PRINTER_X, 1, LINE_Z);
        BlockPos placer = d.at(PLACER_X, 1, LINE_Z);
        BlockPos oven = d.at(OVEN_X, 1, LINE_Z);
        BlockPos depaneler = d.at(DEPANELER_X, 1, LINE_Z);
        BlockPos start = d.at(LINE_SIZE - 1, 1, LINE_Z);
        BlockPos end = d.at(0, 1, LINE_Z);
        d.reveal(Direction.EAST, start);
        d.say(d.top(start),
                "This line starts with drilled panels. A panel holds up to 8 identical boards.",
                "Cette ligne part de panneaux percés. Un panneau porte jusqu'à 8 cartes identiques.");
        d.reveal(Direction.EAST, printer);
        d.say(d.top(printer),
                "1. The printer spreads solder paste through a stencil.",
                "1. Le sérigraphe étale de la pâte à braser à travers un pochoir.");
        d.reveal(Direction.EAST, placer, placer.west());
        d.say(d.top(placer),
                "2. The pick-and-place machine puts the parts on the paste.",
                "2. La placeuse pose les composants sur la pâte.");
        d.reveal(Direction.EAST, oven, oven.west(), oven.west(2));
        d.say(d.top(oven.west()),
                "3. The oven melts the paste: every part is soldered at once.",
                "3. Le four fait fondre la pâte : tout est soudé d'un coup.");
        d.reveal(Direction.EAST, depaneler, end);
        d.say(d.top(depaneler),
                "4. The depaneler cuts the panel into finished boards.",
                "4. La dépaneleuse découpe le panneau en cartes finies.");
        d.run(true, start, end);
        // Texte accroché au bout de la ligne : ailleurs, il cacherait les panneaux.
        d.sayDuring(PonderPalette.WHITE, d.top(end),
                "Seen from the front, panels go left to right. Machines side by side hand them over.",
                "Vu de face, les panneaux vont de gauche à droite. Deux machines voisines se les passent.",
                () -> {
                    Shown riding = d.ride(ModItems.DRILLED_PANEL.toStack(), start, printer);
                    d.pause(TICKS_PER_SECOND / 2);
                    d.stop(riding);
                    d.process(ModItems.DRILLED_PANEL.toStack(), 40, printer);
                    d.process(ModItems.PASTED_PANEL.toStack(), 40, placer, placer.west());
                    d.process(ModItems.POPULATED_PANEL.toStack(), 60, oven, oven.west(), oven.west(2));
                    d.process(ModItems.ASSEMBLED_PANEL.toStack(), 40, depaneler);
                });
        Shown cards = d.ride(ModItems.PCB.toStack(8), depaneler, end);
        d.tip(d.top(end),
                "Relays, transformers, tubes or DIP chips? Add an inserter and a wave soldering machine before the "
                        + "depaneler.",
                "Des relais, transformateurs, tubes ou puces DIP ? Ajoutez une inséreuse et une machine à vague "
                        + "avant la dépaneleuse.");
        d.stop(cards);
    }

    private static void reelWinder(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.REEL_WINDER,
                "A pick-and-place machine takes its parts from reels. The reel winder fills them.",
                "Une placeuse prend ses composants sur des bobines. L'embobineuse les remplit.");
        shop.feed("An empty reel, and loose parts of one kind: resistors, diodes, transistors…",
                "Une bobine vide, et des composants en vrac d'une seule sorte : résistances, diodes, transistors…",
                ModItems.EMPTY_REEL, ModItems.RESISTOR);
        shop.run();
        d.eject(ComponentReelItem.of(new ReelContent(ModItems.RESISTOR.get(), ReelContent.CAPACITY)),
                d.at(3, 1, 1), Direction.NORTH, 100);
        d.say(shop.front(),
                "A full reel holds %s parts. It leaves on its own through a hopper or an arm.",
                "Une bobine pleine porte %s composants. Un entonnoir ou un bras peut la reprendre.",
                ReelContent.CAPACITY);
        shop.tip("You can take a half-filled reel out by hand, and put it back later to finish it.",
                "Une bobine entamée se retire à la main, et se remet plus tard pour la finir.");
    }

    private static void passivesLine(Director d) {
        BlockPos entry = open(d, AssemblyKind.PASSIVES_LINE,
                "This line turns raw materials into resistors, capacitors, inductors… straight onto reels.",
                "Cette ligne change des matières brutes en résistances, condensateurs, bobinages… déjà en bobine.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "Put in one part as a model: the line copies it, and never uses it up.",
                "Posez un composant comme modèle : la ligne le reproduit, sans jamais le consommer.",
                () -> d.insert(ModItems.RESISTOR, entry));
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "Then empty reels, clay for the ceramic, copper, coal… Hover over the model to see what it needs.",
                "Puis des bobines vides, de l'argile, du cuivre, du charbon… Survolez le modèle : il dit ce qu'il faut.",
                () -> d.insert(Items.CLAY_BALL, entry));
        series(d, AssemblyKind.PASSIVES_LINE, new ItemStack(Items.CLAY_BALL), ModItems.RESISTOR.toStack());
        d.say(d.top(entry.west(2)),
                "Cycle makes one reel. In Remote, it keeps one full reel per model: take it, and another one is made.",
                "Cycle fait une bobine. En Distance, elle en garde une pleine par modèle : prenez-la, elle en refait "
                        + "une.");
        d.tip(d.top(entry),
                "Under a supervision station, it only makes the parts of the current orders. An arm can feed the "
                        + "pick-and-place machine.",
                "Sous un poste de supervision, elle ne fait que les composants des commandes en cours. Un bras peut "
                        + "servir la placeuse.");
    }

    private static void discretesLine(Director d) {
        BlockPos entry = open(d, AssemblyKind.DISCRETES_LINE,
                "This line cuts silicon wafers into diodes, LEDs and transistors, straight onto reels.",
                "Cette ligne découpe des tranches de silicium en diodes, DEL et transistors, déjà en bobine.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "One blank wafer is enough for 256 transistors. Put one in as a model, and add empty reels.",
                "Une tranche vierge suffit pour 256 transistors. Posez-en un comme modèle, et des bobines vides.",
                () -> d.insert(ModItems.NMOS, entry));
        d.say(d.top(entry),
                "It also needs N and P dopants, copper for the pins, and dried kelp for the black package.",
                "Il lui faut aussi les dopants N et P, du cuivre pour les pattes et de l'algue séchée pour le boîtier.");
        series(d, AssemblyKind.DISCRETES_LINE, ModItems.WAFER.toStack(), ModItems.NMOS.toStack());
        d.tip(d.top(entry.west(2)),
                "Through a signal cable, RUN starts it, and SEL picks one of the first seven models. 0 takes them all "
                        + "in turn.",
                "Par un câble de signal, RUN la lance et SEL choisit un des sept premiers modèles. 0 les prend tous à "
                        + "tour de rôle.");
    }

    /** Une matière arrive, des pièces défilent, une bobine sort. */
    private static void series(Director d, AssemblyKind kind, ItemStack material, ItemStack part) {
        BlockPos entry = d.at(ENTRY_X, 1, ROW_Z);
        BlockPos in = d.at(ENTRY_X + 1, 1, ROW_Z);
        BlockPos out = d.at(ENTRY_X - kind.cells(), 1, ROW_Z);
        d.run(true, in, out);
        Shown arriving = d.ride(material, in, entry);
        d.pause(TICKS_PER_SECOND / 2);
        d.stop(arriving);
        Shown current = d.current(Wire.COPPER, 3, d.at(ENTRY_X, 1, ROW_Z + 3), entry);
        d.process(part, OVEN_TICKS, cells(d, kind, ENTRY_X, 1, ROW_Z));
        d.stop(current);
        Shown leaving = d.ride(ComponentReelItem.of(new ReelContent(part.getItem(), ReelContent.CAPACITY)),
                d.at(ENTRY_X - kind.cells() + 1, 1, ROW_Z), out);
        d.pause(TICKS_PER_SECOND);
        d.stop(leaving);
    }

    private static void etchingLine(Director d) {
        BlockPos entry = open(d, AssemblyKind.ETCHING_LINE,
                "The etching line turns copper-clad panels into etched ones, one after the other.",
                "La ligne de gravure transforme les panneaux cuivrés en panneaux gravés, à la suite.");
        BlockPos bath = entry.west();
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "A laser draws your plan straight on the copper. Put the plan in, or let a supervision station choose.",
                "Un laser dessine votre plan sur le cuivre. Posez le plan, ou laissez un poste de supervision choisir.",
                () -> d.insert(ModItems.SCHEMATIC_PLAN, entry));
        for (BlockPos cell : cells(d, AssemblyKind.ETCHING_LINE, ENTRY_X, 1, ROW_Z)) {
            d.light(cell, true);
        }
        d.say(d.top(bath),
                "Nozzles spray copper chloride: it dissolves the bare copper. Then the panel is rinsed and dried.",
                "Des buses arrosent de chlorure de cuivre : le cuivre à nu se dissout. Puis on rince et on sèche.");
        pass(d, AssemblyKind.ETCHING_LINE, ModItems.COPPER_CLAD_PANEL.toStack(), ModItems.ETCHED_PANEL.toStack(),
                OVEN_TICKS);
        d.say(d.top(bath),
                "Three panels fit inside: one comes out every 4 s, five times faster than the Etching Station.",
                "Trois panneaux y tiennent : il en sort un toutes les 4 s, cinq fois plus vite qu'à l'atelier.");
        d.tip(d.top(entry),
                "Two different plans can follow each other. Put a Multi-Spindle Drill right after it.",
                "Deux plans différents peuvent se suivre. Collez une perceuse multibroche juste après.");
    }

    private static void spindleDrill(Director d) {
        BlockPos entry = open(d, AssemblyKind.SPINDLE_DRILL,
                "Its four spindles drill a whole stack of panels at once.",
                "Ses quatre broches percent d'un coup toute une pile de panneaux.");
        pass(d, AssemblyKind.SPINDLE_DRILL, ModItems.ETCHED_PANEL.toStack(4), ModItems.DRILLED_PANEL.toStack(4),
                WORK_TICKS * 2);
        d.say(d.top(entry),
                "It takes up to four identical panels at once: 10 s for one panel, and 10 s for four.",
                "Elle prend jusqu'à quatre panneaux identiques : 10 s pour un seul, et 10 s pour quatre.");
        d.say(d.top(entry.west()),
                "The Solder Paste Printer can stand right after it: a whole line, from copper to finished boards.",
                "Le sérigraphe se colle juste après : une ligne entière, du cuivre à la carte finie.");
        control(d, entry);
    }

    private static void screenPrinter(Director d) {
        BlockPos entry = open(d, AssemblyKind.SCREEN_PRINTER,
                "The printer puts solder paste exactly where the parts will be soldered.",
                "Le sérigraphe dépose la pâte à braser exactement là où les composants seront soudés.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "It needs a stencil of the same design. Etch an iron ingot with your plan to make one.",
                "Il lui faut un pochoir du même plan. Gravez un lingot de fer avec votre plan pour l'obtenir.",
                () -> d.insert(ModItems.STENCIL, entry));
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "It uses one pot of paste per panel. The stencil never wears out; it keeps up to four.",
                "Il lui faut un pot de pâte par panneau. Le pochoir ne s'use pas ; il en garde quatre.",
                () -> d.insert(ModItems.SOLDER_PASTE, entry));
        pass(d, AssemblyKind.SCREEN_PRINTER, ModItems.DRILLED_PANEL.toStack(), ModItems.PASTED_PANEL.toStack(),
                WORK_TICKS);
        control(d, entry);
    }

    /** Le même rappel pour toutes : sans ordre, rien ne démarre. */
    private static void control(Director d, BlockPos entry) {
        d.tip(d.top(entry),
                "In Manual, the Cycle button treats one panel. In Remote, it obeys its signal cable "
                        + "or a supervision station.",
                "En Manuel, le bouton Cycle traite un panneau. À Distance, elle obéit à son câble de signal "
                        + "ou à un poste.");
    }

    private static void pickAndPlace(Director d) {
        BlockPos entry = open(d, AssemblyKind.PICK_AND_PLACE,
                "This machine picks the parts from its feeders and places them on the paste.",
                "Cette machine prend les composants dans ses chargeurs et les pose sur la pâte.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "It needs the plan of the board, and one reel for each kind of part.",
                "Il lui faut le plan de la carte, et une bobine par sorte de composant.",
                () -> {
                    d.insert(ModItems.SCHEMATIC_PLAN, entry);
                    d.insert(ComponentReelItem.of(new ReelContent(ModItems.RESISTOR.get(), ReelContent.CAPACITY)),
                            entry);
                    d.insert(ComponentReelItem.of(new ReelContent(ModItems.NMOS.get(), ReelContent.CAPACITY)), entry);
                });
        d.say(d.face(entry, Direction.NORTH),
                "QFP chips go in as they are, without a reel. With its button on DIP, it leaves small chips"
                        + " to the inserter.",
                "Les puces QFP se mettent sans bobine. Bouton sur DIP, elle laisse les petites puces à l'inséreuse.");
        pass(d, AssemblyKind.PICK_AND_PLACE, ModItems.PASTED_PANEL.toStack(), ModItems.POPULATED_PANEL.toStack(),
                WORK_TICKS);
        d.say(d.top(entry.west()),
                "It places 40 parts per second, four times faster than the Soldering Station.",
                "Elle pose 40 composants par seconde, quatre fois plus vite que la station de soudure.");
        d.tip(d.face(entry, Direction.NORTH),
                "Empty reels come out of the top or the sides, never on the line. An arm can take them back.",
                "Les bobines vides sortent par le dessus ou les côtés, jamais sur la ligne. "
                        + "Un bras peut les reprendre.");
    }

    private static void reflowOven(Director d) {
        BlockPos entry = open(d, AssemblyKind.REFLOW_OVEN,
                "The reflow oven melts the paste. All the parts of a panel are soldered together.",
                "Le four à refusion fait fondre la pâte. Tous les composants d'un panneau sont soudés ensemble.");
        BlockPos middle = entry.west();
        d.warn(d.top(middle),
                "Watch the voltage: it needs %s\u00a0V. Set the generator and use a separate network.",
                "Attention à la tension : il lui faut %s\u00a0V. Réglez le générateur, et faites un réseau à part.",
                (int) AssemblyKind.REFLOW_OVEN.nominalV());
        BlockPos[] cells = cells(d, AssemblyKind.REFLOW_OVEN, ENTRY_X, 1, ROW_Z);
        d.smoke(middle, ParticleTypes.SMOKE, WORK_TICKS);
        d.say(d.top(middle),
                "It heats up first, for about one minute. Solder melts at %s\u00a0°C.",
                "Il chauffe d'abord, environ une minute. La soudure fond à %s\u00a0°C.",
                (int) SolderHeater.MELTING_C);
        for (BlockPos cell : cells) {
            d.light(cell, true);
        }
        pass(d, AssemblyKind.REFLOW_OVEN, ModItems.POPULATED_PANEL.toStack(), ModItems.ASSEMBLED_PANEL.toStack(),
                OVEN_TICKS);
        d.say(d.top(middle),
                "A panel takes 12 s to cross it, but three fit inside: one comes out every 4 s.",
                "Un panneau met 12 s à le traverser, mais trois y tiennent : il en sort un toutes les 4 s.");
        d.tip(d.top(entry),
                "If it cools down, the belt inside stops and the panels wait. Nothing burns, nothing is lost.",
                "S'il refroidit, son tapis s'arrête et les panneaux attendent. Rien ne brûle, rien n'est perdu.");
    }

    private static void inserter(Director d) {
        BlockPos entry = open(d, AssemblyKind.INSERTER,
                "Relays, transformers, tubes and DIP chips have legs. This machine puts them through the holes.",
                "Relais, transformateurs, tubes et puces DIP ont des pattes. Cette machine les enfile dans les trous.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "They go in loose, without a reel. It reads the plan on the panel itself.",
                "Ils se mettent en vrac, sans bobine. Elle lit le plan sur le panneau lui-même.",
                () -> {
                    d.insert(ModItems.RELAY, entry);
                    d.insert(ModItems.TRANSFORMER, entry);
                    d.insert(ModItems.TRIODE, entry);
                });
        d.say(d.top(entry.west()),
                "It comes after the reflow oven: heavy parts would fall off in it.",
                "Elle vient après le four à refusion : les pièces lourdes y tomberaient.");
        pass(d, AssemblyKind.INSERTER, ModItems.ASSEMBLED_PANEL.toStack(), ModItems.INSERTED_PANEL.toStack(),
                WORK_TICKS);
        d.say(d.top(entry),
                "A board with relays or tubes only skips the paste and the oven: feed the drilled panel and its plan.",
                "Une carte de relais ou de tubes seuls se passe de pâte et de four : donnez le panneau percé"
                        + " et le plan.");
        d.tip(d.top(entry),
                "Panels without through-hole parts go through untouched: one line can make both kinds.",
                "Un panneau sans pièce traversante passe sans être touché : une seule ligne fait les deux sortes.");
    }

    private static void waveSolderer(Director d) {
        BlockPos entry = open(d, AssemblyKind.WAVE_SOLDERER,
                "A pump raises a wave of molten solder. It licks the panel from below and fills every hole.",
                "Une pompe soulève une vague de soudure fondue. Elle lèche le dessous du panneau et remplit"
                        + " les trous.");
        BlockPos middle = entry.west();
        d.warn(d.top(middle),
                "Like the oven, it needs %s\u00a0V, on a separate network.",
                "Comme le four, il lui faut %s\u00a0V, sur un réseau à part.",
                (int) AssemblyKind.WAVE_SOLDERER.nominalV());
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "It uses one solder bar per panel.",
                "Il lui faut une barre de soudure par panneau.",
                () -> d.insert(ModItems.SOLDER_BAR, entry));
        d.smoke(middle, ParticleTypes.SMOKE, WORK_TICKS);
        d.say(d.top(middle),
                "The bath heats up first, for a bit more than a minute. It stays near %s\u00a0°C.",
                "Le bain chauffe d'abord, un peu plus d'une minute. Il se tient vers %s\u00a0°C.",
                (int) SolderHeater.Profile.WAVE.targetC());
        for (BlockPos cell : cells(d, AssemblyKind.WAVE_SOLDERER, ENTRY_X, 1, ROW_Z)) {
            d.light(cell, true);
        }
        pass(d, AssemblyKind.WAVE_SOLDERER, ModItems.INSERTED_PANEL.toStack(),
                ModItems.WAVE_SOLDERED_PANEL.toStack(), OVEN_TICKS);
        d.tip(d.top(entry),
                "With no solder or no heat, the panels wait. The next stop is the depaneler.",
                "Sans soudure ou sans chaleur, les panneaux attendent. La suite est la dépaneleuse.");
    }

    private static void depaneler(Director d) {
        BlockPos entry = open(d, AssemblyKind.DEPANELER,
                "The depaneler saws the panel along its grooves.",
                "La dépaneleuse scie le panneau le long de ses rainures.");
        pass(d, AssemblyKind.DEPANELER, ModItems.ASSEMBLED_PANEL.toStack(), ModItems.PCB.toStack(8), WORK_TICKS);
        d.say(d.top(entry),
                "Small boards come out 8 at a time, larger ones 4, 2 or 1. They are ready to use.",
                "Les petites cartes sortent par 8, les plus grandes par 4, 2 ou 1. Elles sont prêtes à servir.");
        control(d, entry);
    }

    private static void supervision(Director d) {
        BlockPos station = d.at(5, 1, ROW_Z);
        BlockPos generator = d.at(5, 1, ROW_Z + 3);
        BlockPos printer = d.at(3, 2, ROW_Z);
        BlockPos arm = d.at(1, 2, ROW_Z);
        d.reveal(Direction.UP, station);
        d.say(d.top(station),
                "The supervision station runs a whole line: you order boards, it does the rest.",
                "Le poste de supervision conduit toute une ligne : vous commandez des cartes, il fait le reste.");
        d.reveal(Direction.UP, generator);
        d.lay(d.at(5, 1, ROW_Z + 2), d.at(5, 1, ROW_Z + 1));
        d.light(generator, true);
        d.light(station, true);
        d.lay(d.at(4, 1, ROW_Z), d.at(1, 1, ROW_Z));
        d.reveal(Direction.UP, printer, arm);
        d.say(d.top(d.at(4, 1, ROW_Z)),
                "The network cable joins its sides or its bottom to the bottom of the machines and arms.",
                "Le câble réseau relie ses côtés ou son dessous au dessous des machines et des bras.");
        d.say(d.top(printer),
                "Set each of them to Remote on its screen. Otherwise it waits for its button.",
                "Passez chacun sur Distance dans son écran. Sinon, il attend son bouton.");
        d.sayDuring(PonderPalette.WHITE, d.top(station),
                "Put in up to %s plans, choose how many boards you want, and start the order.",
                "Posez jusqu'à %s plans, choisissez le nombre de cartes, et lancez la commande.",
                () -> d.insert(ModItems.SCHEMATIC_PLAN, station), SupervisionStationBlockEntity.PLANS);
        Shown screen = d.screen(d.face(station, Direction.NORTH), Pointing.UP, "> INV   8/16", "  NMOS  0/8");
        Shown signal = d.current(Wire.SIGNAL, 4, station, d.at(1, 1, ROW_Z));
        d.process(ModItems.DRILLED_PANEL.toStack(), WORK_TICKS, printer);
        d.say(d.top(station),
                "Its screen shows the state of every machine, and what it is missing.",
                "Son écran montre l'état de chaque machine, et ce qui lui manque.");
        d.stop(screen);
        d.stop(signal);
        d.tip(d.top(station),
                "It lends its plans to the pick-and-place machine. When the order is done, the line stops.",
                "Il prête ses plans à la placeuse. Une fois la commande finie, la ligne s'arrête.");
    }
}
