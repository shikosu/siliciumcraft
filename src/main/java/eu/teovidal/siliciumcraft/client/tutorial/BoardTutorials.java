package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RedstoneSide;

/** Tutoriels des cartes électroniques : leur fabrication ({@code docs/07}) et leur usage ({@code docs/08}). */
final class BoardTutorials {

    private static final int ROW_X = 3;
    private static final int BOARD_X = 2;

    private BoardTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("pcb", TutorialTopic.BOARDS,
                        "Using a circuit board", "Utiliser une carte électronique",
                        new Stage(5)
                                // Carte tournée vers l'ouest : entrée à gauche (nord), sortie à droite (sud).
                                .put(BOARD_X, 1, 0, Blocks.LEVER.defaultBlockState()
                                        .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                                        .setValue(LeverBlock.POWERED, false))
                                .put(BOARD_X, 1, 1, ModBlocks.PCB.get(), Direction.WEST)
                                .put(BOARD_X, 1, 2, Blocks.REDSTONE_WIRE.defaultBlockState()
                                        .setValue(RedStoneWireBlock.NORTH, RedstoneSide.SIDE)
                                        .setValue(RedStoneWireBlock.SOUTH, RedstoneSide.SIDE))
                                .put(BOARD_X, 1, 3, Blocks.REDSTONE_LAMP)
                                .put(BOARD_X + 1, 1, 1, ModBlocks.COPPER_CABLE.get())
                                .put(BOARD_X + 2, 1, 1, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.EAST),
                        List.of(ModBlocks.PCB), BoardTutorials::board),
                new Tutorial("board_chain", TutorialTopic.BOARDS,
                        "From the plan to the board", "Du plan à la carte",
                        chainStage(), List.of(ModBlocks.PCB, ModItems.SCHEMATIC_PLAN, ModItems.LOGIC_PLAN),
                        BoardTutorials::chain),
                new Tutorial("laminating_press", TutorialTopic.BOARDS,
                        "Pressing a copper-clad board", "Presser une plaque cuivrée",
                        Workshop.stage(ModBlocks.LAMINATING_PRESS.get()),
                        List.of(ModBlocks.LAMINATING_PRESS), BoardTutorials::press),
                new Tutorial("etching_station", TutorialTopic.BOARDS,
                        "Etching the tracks", "Graver les pistes",
                        Workshop.stage(ModBlocks.ETCHING_STATION.get()),
                        List.of(ModBlocks.ETCHING_STATION), BoardTutorials::etch),
                new Tutorial("cnc_drill", TutorialTopic.BOARDS,
                        "Drilling the holes", "Percer les trous",
                        Workshop.stage(ModBlocks.CNC_DRILL.get()),
                        List.of(ModBlocks.CNC_DRILL), BoardTutorials::drill),
                new Tutorial("soldering_station", TutorialTopic.BOARDS,
                        "Soldering the parts", "Souder les composants",
                        Workshop.stage(ModBlocks.SOLDERING_STATION.get()),
                        List.of(ModBlocks.SOLDERING_STATION), BoardTutorials::solder),
                new Tutorial("signal_cable", TutorialTopic.BOARDS,
                        "Linking two boards", "Relier deux cartes",
                        linkStage(ModBlocks.SIGNAL_CABLE.get()),
                        List.of(ModBlocks.SIGNAL_CABLE), BoardTutorials::signalCable),
                new Tutorial("bus_cable", TutorialTopic.BOARDS,
                        "Carrying whole numbers", "Transporter des nombres entiers",
                        linkStage(ModBlocks.BUS_CABLE_8.get()),
                        List.of(ModBlocks.BUS_CABLE_8, ModBlocks.BUS_CABLE_16, ModBlocks.BUS_CABLE_32),
                        BoardTutorials::busCable));
    }

    private static void board(Director d) {
        BlockPos lever = d.at(BOARD_X, 1, 0);
        BlockPos board = d.at(BOARD_X, 1, 1);
        BlockPos wire = d.at(BOARD_X, 1, 2);
        BlockPos lamp = d.at(BOARD_X, 1, 3);
        BlockPos plug = d.at(BOARD_X + 1, 1, 1);
        BlockPos generator = d.at(BOARD_X + 2, 1, 1);
        d.reveal(Direction.UP, board);
        d.say(d.center(board),
                "A circuit board really runs the circuit of its plan. This one is an inverter.",
                "Une carte fait vraiment tourner le circuit de son plan. Celle-ci est un inverseur.");
        d.reveal(Direction.UP, generator);
        d.lay(plug, plug);
        d.light(generator, true);
        d.light(board, true);
        d.current(Wire.COPPER, 1.5, generator, plug);
        d.say(d.top(plug),
                "Power comes in at the back, from 5 to 24 V. The board makes its own 5 V supply.",
                "L'alimentation entre par l'arrière, de 5 à 24 V. La carte en tire elle-même ses 5 V.");
        d.reveal(Direction.UP, lever);
        d.reveal(Direction.UP, wire, lamp);
        d.change(wire, state -> state.setValue(BlockStateProperties.POWER, 15));
        d.light(lamp, true);
        d.say(d.face(board, Direction.WEST),
                "Its other faces carry the pins. In the editor, the Pins button gives each one its face.",
                "Les autres faces portent les broches. Dans l'éditeur, le bouton Broches donne à chacune sa face.");
        d.click(d.top(lever), Pointing.DOWN, null);
        d.change(lever, state -> state.setValue(LeverBlock.POWERED, true));
        d.ponder().effects().indicateRedstone(lever);
        d.pause(3);
        d.change(wire, state -> state.setValue(BlockStateProperties.POWER, 0));
        d.light(lamp, false);
        d.say(d.center(board),
                "Redstone drives an input, and an output drives redstone: signal on, lamp off.",
                "La redstone commande une entrée, et une sortie commande la redstone : signal mis, lampe éteinte.");
        d.tip(d.face(board, Direction.WEST),
                "In an analog circuit, the strength counts: a signal of 15 is worth 5 V, a signal of 3 is worth 1 V.",
                "Dans un circuit analogique, la force compte : un signal de 15 vaut 5 V, un signal de 3 vaut 1 V.");
        d.click(d.top(board), Pointing.DOWN, null);
        d.say(d.center(board),
                "Click the board to see its state, its power draw and its speed.",
                "Cliquez sur la carte pour voir son état, sa consommation et sa vitesse.");
    }

    /** Quatre machines en file, câble commun derrière elles. */
    private static Stage chainStage() {
        return new Stage(7)
                .put(ROW_X, 1, 0, ModBlocks.LAMINATING_PRESS.get(), Direction.WEST)
                .put(ROW_X, 1, 2, ModBlocks.ETCHING_STATION.get(), Direction.WEST)
                .put(ROW_X, 1, 4, ModBlocks.CNC_DRILL.get(), Direction.WEST)
                .put(ROW_X, 1, 6, ModBlocks.SOLDERING_STATION.get(), Direction.WEST)
                .fill(ROW_X + 1, 1, 0, ROW_X + 1, 1, 6, ModBlocks.COPPER_CABLE.get())
                .put(ROW_X + 2, 1, 3, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.EAST);
    }

    private static void chain(Director d) {
        BlockPos press = d.at(ROW_X, 1, 0);
        BlockPos etching = d.at(ROW_X, 1, 2);
        BlockPos drill = d.at(ROW_X, 1, 4);
        BlockPos soldering = d.at(ROW_X, 1, 6);
        BlockPos generator = d.at(ROW_X + 2, 1, 3);
        d.reveal(Direction.UP, generator);
        d.revealBox(Direction.UP, d.at(ROW_X + 1, 1, 0), d.at(ROW_X + 1, 1, 6));
        d.light(generator, true);
        d.reveal(Direction.UP, press);
        d.reveal(Direction.UP, etching);
        d.reveal(Direction.UP, drill);
        d.reveal(Direction.UP, soldering);
        d.say(d.top(soldering),
                "Four machines turn a plan into a board. All of them run on 24 V.",
                "Quatre machines font d'un plan une carte. Toutes fonctionnent sous 24 V.");
        d.insert(ModItems.LAMINATE, press);
        d.insert(Items.COPPER_INGOT, press);
        d.work(press, MachineKind.LAMINATING_PRESS, Workshop.seconds(MachineKind.LAMINATING_PRESS), 40);
        d.say(d.face(press, Direction.WEST),
                "1. The press glues copper onto an insulating sheet.",
                "1. La presse colle du cuivre sur une plaque isolante.");
        d.carry(ModItems.COPPER_CLAD, press, etching);
        d.insert(ModItems.SCHEMATIC_PLAN, etching);
        d.work(etching, MachineKind.ETCHING_STATION, Workshop.seconds(MachineKind.ETCHING_STATION), 40);
        d.say(d.face(etching, Direction.WEST),
                "2. The etching bath removes the copper, except the tracks of your plan.",
                "2. Le bain de gravure enlève le cuivre, sauf les pistes de votre plan.");
        d.carry(ModItems.ETCHED_BOARD, etching, drill);
        d.work(drill, MachineKind.CNC_DRILL, Workshop.seconds(MachineKind.CNC_DRILL), 40);
        d.say(d.face(drill, Direction.WEST),
                "3. The drill makes the holes for the legs of the parts.",
                "3. La perceuse fait les trous pour les pattes des composants.");
        d.carry(ModItems.DRILLED_BOARD, drill, soldering);
        d.insert(ModItems.SCHEMATIC_PLAN, soldering);
        d.insert(ModItems.NMOS, soldering);
        d.insert(ModItems.PMOS, soldering);
        d.work(soldering, MachineKind.SOLDERING_STATION, Workshop.seconds(MachineKind.SOLDERING_STATION), 40);
        d.eject(new ItemStack(ModItems.PCB.get()), soldering, Direction.WEST, 120);
        d.tip(d.face(soldering, Direction.WEST),
                "4. The parts are soldered: the board is ready to be placed in the world.",
                "4. Les composants sont soudés : la carte est prête à être posée dans le monde.");
    }

    private static void press(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.LAMINATING_PRESS,
                "The laminating press bonds a sheet of copper onto an insulating board.",
                "La presse à stratifier colle une feuille de cuivre sur une plaque isolante.");
        shop.feed("Put in a laminate and a copper ingot.", "Mettez-y un stratifié et un lingot de cuivre.",
                ModItems.LAMINATE, Items.COPPER_INGOT);
        shop.run();
        shop.deliver(ModItems.COPPER_CLAD,
                "Here is a copper-clad board: the starting point of every circuit board.",
                "Voici une plaque cuivrée : le point de départ de toutes les cartes.");
        shop.tip("Next step: the etching station.", "Étape suivante : la station de gravure.");
    }

    private static void etch(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.ETCHING_STATION,
                "The etching station dissolves the copper, except where your plan has a track.",
                "La station de gravure dissout le cuivre, sauf là où votre plan a une piste.");
        shop.feed("It needs a copper-clad board, and your plan, which is not consumed.",
                "Il lui faut une plaque cuivrée, et votre plan, qui n'est pas consommé.",
                ModItems.COPPER_CLAD, ModItems.SCHEMATIC_PLAN);
        shop.run();
        shop.deliver(ModItems.ETCHED_BOARD,
                "The etched board remembers the plan it was made for.",
                "La plaque gravée retient le plan pour lequel elle est faite.");
        shop.warn("If you change the circuit afterwards, this board no longer matches: etch a new one.",
                "Si vous modifiez ensuite le circuit, la plaque ne lui correspond plus : gravez-en une autre.");
    }

    private static void drill(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.CNC_DRILL,
                "The CNC drill makes the holes where the legs of the parts will go.",
                "La perceuse à commande numérique fait les trous où iront les pattes des composants.");
        shop.feed("It only needs the etched board: the holes are part of the drawing.",
                "Il ne lui faut que la plaque gravée : les trous font partie du tracé.",
                ModItems.ETCHED_BOARD);
        shop.run();
        shop.deliver(ModItems.DRILLED_BOARD,
                "The drilled board is ready for the soldering station.",
                "La plaque percée est prête pour la station de soudure.");
    }

    private static void solder(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.SOLDERING_STATION,
                "The soldering station puts the parts on the board. This is the last step.",
                "La station de soudure monte les composants sur la carte. C'est la dernière étape.");
        shop.feed("Start with the drilled board and its plan, which is not consumed.",
                "Commencez par la plaque percée et son plan, qui n'est pas consommé.",
                ModItems.DRILLED_BOARD, ModItems.SCHEMATIC_PLAN);
        shop.feed("Then add the parts of the circuit, all of them. The screen lists those still missing.",
                "Ajoutez ensuite tous les composants du circuit. L'écran indique ceux qui manquent.",
                ModItems.PMOS, ModItems.NMOS, ModItems.RESISTOR);
        shop.run();
        shop.deliver(ModItems.PCB,
                "Your board is ready. Place it, power it from the back, and it starts.",
                "Votre carte est prête. Posez-la, alimentez-la par l'arrière, et elle démarre.");
        shop.tip("The more parts, the longer it takes: 0.1 s each, and 2 s at least.",
                "Plus il y a de composants, plus c'est long : 0,1 s chacun, et 2 s au moins.");
    }

    /** Deux cartes alimentées par l'arrière, et un câble entre leurs faces latérales. */
    private static Stage linkStage(Block cable) {
        return new Stage(5)
                .put(4, 1, 1, ModBlocks.PCB.get(), Direction.NORTH)
                .fill(1, 1, 1, 3, 1, 1, cable)
                .put(0, 1, 1, ModBlocks.PCB.get(), Direction.NORTH)
                .fill(0, 1, 2, 4, 1, 2, ModBlocks.COPPER_CABLE.get())
                .put(2, 1, 3, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH);
    }

    /** Les deux cartes arrivent, et tournent. */
    private static void powerBoards(Director d) {
        BlockPos generator = d.at(2, 1, 3);
        d.reveal(Direction.UP, d.at(4, 1, 1), d.at(0, 1, 1));
        d.reveal(Direction.UP, generator);
        d.revealBox(Direction.UP, d.at(0, 1, 2), d.at(4, 1, 2));
        d.light(generator, true);
        d.light(d.at(4, 1, 1), true);
        d.light(d.at(0, 1, 1), true);
    }

    private static void signalCable(Director d) {
        BlockPos sender = d.at(4, 1, 1);
        BlockPos middle = d.at(2, 1, 1);
        BlockPos receiver = d.at(0, 1, 1);
        powerBoards(d);
        d.lay(d.at(3, 1, 1), d.at(1, 1, 1));
        Shown signal = d.current(Wire.SIGNAL, 4, sender, receiver);
        d.say(d.face(middle, Direction.NORTH),
                "A signal cable joins an output of one board to an input of another. It carries one bit.",
                "Un câble de signal relie la sortie d'une carte à l'entrée d'une autre. Il transporte un bit.");
        d.tip(d.face(sender, Direction.NORTH),
                "Two boards placed side by side need no cable: their facing pins touch.",
                "Deux cartes côte à côte se passent de câble : leurs broches en vis-à-vis se touchent.");
        d.click(d.top(middle), Pointing.DOWN, ModItems.MULTIMETER);
        d.say(d.face(middle, Direction.NORTH),
                "Click it with the multimeter to read it: 0, 1, X if undefined, Z if nothing drives it.",
                "Cliquez dessus avec le multimètre pour le lire : 0, 1, X si c'est indéterminé, Z si rien ne le pilote.");
        d.stop(signal);
        d.sayDuring(PonderPalette.RED, d.top(receiver),
                "Two outputs disagree on the same wire: the value becomes X, and the boards smoke.",
                "Deux sorties en désaccord sur un même fil : la valeur devient X, et les cartes fument.",
                () -> {
                    d.smoke(sender, ParticleTypes.SMOKE, 100);
                    d.smoke(receiver, ParticleTypes.SMOKE, 100);
                });
    }

    private static void busCable(Director d) {
        BlockPos sender = d.at(4, 1, 1);
        BlockPos middle = d.at(2, 1, 1);
        BlockPos receiver = d.at(0, 1, 1);
        powerBoards(d);
        d.lay(d.at(3, 1, 1), d.at(1, 1, 1));
        d.current(Wire.BUS, 4, sender, receiver);
        d.say(d.face(middle, Direction.NORTH),
                "A bus cable carries 8, 16 or 32 bits at once: a whole number in a single block.",
                "Un câble de bus transporte 8, 16 ou 32 bits à la fois : un nombre entier dans un seul bloc.");
        d.click(d.top(middle), Pointing.DOWN, ModItems.MULTIMETER);
        Shown value = d.screen(d.top(middle), Pointing.DOWN, "Bus = 0x2A", "0010 1010 = 42");
        d.say(d.face(middle, Direction.NORTH),
                "In the editor, give a port 8 bits, then assign it to a face: it takes ranks 0 to 7.",
                "Dans l'éditeur, donnez 8 bits à un port, puis une face : il y occupe les rangs 0 à 7.");
        d.stop(value);
        d.warn(d.face(middle, Direction.NORTH),
                "Cables of different widths do not join: an 8-bit bus ignores a 16-bit one.",
                "Des câbles de largeurs différentes ne se raccordent pas : un bus de 8 bits ignore un bus de 16.");
    }
}
