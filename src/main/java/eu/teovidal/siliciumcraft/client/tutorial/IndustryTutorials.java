package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.block.industry.ConveyorMotorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorSorterBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import java.util.List;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Tutoriels de la chaîne automatique ({@code docs/14-INDUSTRIE.md}) : bandes, tri, capteur et bras robotisé. */
final class IndustryTutorials {

    private static final int SIZE = 7;
    /** Les lignes vont du nord (devant) au sud, sur cette colonne. */
    private static final int LINE_X = 3;
    /** Temps entre deux pièces sur une bande, en ticks. */
    private static final int PIECE_INTERVAL = 25;

    private IndustryTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("conveyor", TutorialTopic.INDUSTRY,
                        "Moving items on a belt", "Faire voyager des objets",
                        line(5).put(LINE_X, 1, 0, Blocks.CHEST, Direction.WEST)
                                .put(LINE_X, 1, 6, Blocks.CHEST, Direction.WEST),
                        List.of(ModBlocks.CONVEYOR, ModBlocks.CONVEYOR_MOTOR), IndustryTutorials::conveyor),
                new Tutorial("conveyor_bends", TutorialTopic.INDUSTRY,
                        "Bends and junctions", "Virages et jonctions",
                        line(3).put(LINE_X, 1, 4, ModBlocks.CONVEYOR.get(), Direction.EAST)
                                .put(LINE_X + 1, 1, 4, ModBlocks.CONVEYOR.get(), Direction.EAST)
                                .put(LINE_X + 2, 1, 4, ModBlocks.CONVEYOR.get(), Direction.EAST)
                                .put(LINE_X + 1, 1, 2, ModBlocks.CONVEYOR.get(), Direction.WEST)
                                .put(LINE_X + 2, 1, 2, ModBlocks.CONVEYOR.get(), Direction.WEST),
                        List.of(ModBlocks.CONVEYOR), IndustryTutorials::bends),
                new Tutorial("conveyor_motor_signal", TutorialTopic.INDUSTRY,
                        "Stopping a line with a circuit", "Arrêter une ligne avec un circuit",
                        line(5).put(LINE_X - 1, 2, 3, ModBlocks.SIGNAL_CABLE.get())
                                .put(LINE_X - 1, 1, 2, Blocks.SMOOTH_STONE)
                                // Tournée vers l'ouest, sa droite (une sortie) est au sud, contre le câble.
                                .put(LINE_X - 1, 2, 2, ModBlocks.PCB.get(), Direction.WEST),
                        List.of(ModBlocks.CONVEYOR_MOTOR), IndustryTutorials::motorSignal),
                new Tutorial("conveyor_sorter", TutorialTopic.INDUSTRY,
                        "Sorting items", "Trier les objets",
                        new Stage(SIZE)
                                .put(LINE_X, 1, 1, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 2, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 3, ModBlocks.CONVEYOR_SORTER.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 4, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 5, Blocks.CHEST, Direction.WEST)
                                .put(LINE_X - 1, 1, 3, ModBlocks.CONVEYOR.get(), Direction.WEST)
                                .put(LINE_X - 2, 1, 3, Blocks.CHEST, Direction.WEST)
                                .put(LINE_X + 1, 1, 3, ModBlocks.CONVEYOR.get(), Direction.EAST)
                                .put(LINE_X + 2, 1, 3, Blocks.CHEST, Direction.WEST),
                        List.of(ModBlocks.CONVEYOR_SORTER), IndustryTutorials::sorter),
                new Tutorial("optical_sensor", TutorialTopic.INDUSTRY,
                        "Detecting a passing item", "Détecter un objet qui passe",
                        new Stage(SIZE)
                                .put(LINE_X, 1, 1, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 2, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 3, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 4, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X, 1, 5, ModBlocks.CONVEYOR.get(), Direction.SOUTH)
                                .put(LINE_X - 1, 1, 3, ModBlocks.OPTICAL_SENSOR.get(), Direction.EAST)
                                .put(LINE_X - 1, 1, 2, ModBlocks.SIGNAL_CABLE.get())
                                // Tournée vers l'est, sa gauche (une entrée) est au sud, contre le câble.
                                .put(LINE_X - 1, 1, 1, ModBlocks.PCB.get(), Direction.EAST),
                        List.of(ModBlocks.OPTICAL_SENSOR), IndustryTutorials::sensor),
                new Tutorial("robotic_arm", TutorialTopic.INDUSTRY,
                        "Teaching a robotic arm", "Apprendre un geste à un bras robotisé",
                        arm(Blocks.CHEST),
                        List.of(ModBlocks.ROBOTIC_ARM, ModItems.TEACH_PENDANT), IndustryTutorials::teachArm),
                new Tutorial("robotic_arm_remote", TutorialTopic.INDUSTRY,
                        "Driving an arm with a circuit", "Piloter un bras avec un circuit",
                        arm(ModBlocks.LAMINATING_PRESS.get())
                                .put(LINE_X - 1, 1, 3, ModBlocks.SIGNAL_CABLE.get())
                                // Tournée vers le sud, sa droite (une sortie) est à l'est.
                                .put(LINE_X - 2, 1, 3, ModBlocks.PCB.get(), Direction.SOUTH),
                        List.of(ModBlocks.ROBOTIC_ARM), IndustryTutorials::remoteArm));
    }

    /** Bande de {@code length} segments à partir de z = 1, avec son moteur à l'ouest et le générateur. */
    private static Stage line(int length) {
        Stage stage = new Stage(SIZE);
        for (int z = 1; z <= length; z++) {
            stage.put(LINE_X, 1, z, ModBlocks.CONVEYOR.get(), Direction.SOUTH);
        }
        return stage.put(LINE_X - 1, 1, 3, ModBlocks.CONVEYOR_MOTOR.get(), Direction.EAST)
                .put(LINE_X - 2, 1, 3, ModBlocks.COPPER_CABLE.get())
                .put(LINE_X - 3, 1, 3, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.WEST);
    }

    /** Bras au centre, coffre à gauche, dépose à droite, énergie derrière. */
    private static Stage arm(Block target) {
        return new Stage(SIZE)
                .put(LINE_X, 1, 3, ModBlocks.ROBOTIC_ARM.get(), Direction.NORTH)
                .fill(LINE_X, 1, 4, LINE_X, 1, 5, ModBlocks.COPPER_CABLE.get())
                .put(LINE_X, 1, 6, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH)
                .put(LINE_X - 2, 1, 1, Blocks.CHEST, Direction.NORTH)
                .put(LINE_X + 2, 1, 1, target, Direction.NORTH);
    }

    private static BlockPos[] segments(Director d, int fromZ, int toZ) {
        return Director.line(d.at(LINE_X, 1, fromZ), d.at(LINE_X, 1, toZ)).toArray(BlockPos[]::new);
    }

    private static void conveyor(Director d) {
        BlockPos from = d.at(LINE_X, 1, 0);
        BlockPos to = d.at(LINE_X, 1, 6);
        BlockPos middle = d.at(LINE_X, 1, 3);
        BlockPos motor = d.at(LINE_X - 1, 1, 3);
        BlockPos cable = d.at(LINE_X - 2, 1, 3);
        BlockPos generator = d.at(LINE_X - 3, 1, 3);
        BlockPos[] belt = segments(d, 1, 5);
        d.lay(belt[0], belt[4]);
        d.say(d.top(middle),
                "A conveyor carries items in the direction you were facing when you placed it.",
                "Un convoyeur emporte les objets dans le sens où vous regardiez en le posant.");
        d.reveal(Direction.UP, from, to);
        d.say(d.top(to),
                "The line empties the chest or machine behind it, and fills the one in front of it.",
                "La ligne vide le coffre ou la machine placé derrière elle, et remplit celui qui est devant.");
        d.reveal(Direction.WEST, motor);
        d.say(d.top(motor),
                "It does not move by itself. One motor against the belt drives the whole line, up to %s segments.",
                "Elle n'avance pas seule. Un moteur contre la bande entraîne toute la ligne, jusqu'à %s segments.",
                ConveyorMotorBlockEntity.MAX_SEGMENTS);
        d.reveal(Direction.UP, generator, cable);
        d.light(generator, true);
        d.light(motor, true);
        d.run(true, belt);
        Shown current = d.current(Wire.COPPER, 2, generator, motor);
        ItemStack piece = ModItems.RESISTOR.toStack(16);
        d.sayDuring(PonderPalette.WHITE, d.top(cable),
                "Motor: %s V, %s W, plus %s W per segment. The plug is at its back.",
                "Moteur : %s V, %s W, plus %s W par segment. Sa prise est à l'arrière.",
                () -> {
                    for (int i = 0; i < 3; i++) {
                        d.stop(ride(d, piece, 130, from, to));
                    }
                },
                (int) ConveyorMotorBlockEntity.NOMINAL_V, (int) ConveyorMotorBlockEntity.IDLE_W,
                (int) ConveyorMotorBlockEntity.SEGMENT_W);
        // La pièce de tête attend au bout du dernier segment, les autres se rangent derrière.
        Shown first = d.ride(piece, from, belt[4]);
        d.pause(PIECE_INTERVAL);
        Shown second = d.ride(piece, from, belt[3]);
        d.pause(PIECE_INTERVAL);
        Shown third = d.ride(piece, from, belt[2]);
        d.say(d.top(to),
                "If the chest is full, the items queue on the belt. Nothing falls, nothing is lost.",
                "Si le coffre est plein, les objets font la queue sur la bande. Rien ne tombe, rien ne se perd.");
        d.tip(d.top(middle),
                "Click the belt with an item to put it down, and with an empty hand to take it back.",
                "Cliquez sur la bande avec un objet pour le poser, à main vide pour le reprendre.");
        d.stop(first);
        d.stop(second);
        d.stop(third);
        d.stop(current);
    }

    /** Une pièce qui parcourt toute la ligne ; la scène avance de l'intervalle entre deux pièces. */
    private static Shown ride(Director d, ItemStack piece, int ticks, BlockPos... path) {
        Shown shown = d.ride(piece, path);
        d.pause(ticks);
        return shown;
    }

    private static void bends(Director d) {
        BlockPos corner = d.at(LINE_X, 1, 4);
        BlockPos end = d.at(LINE_X + 2, 1, 4);
        BlockPos junction = d.at(LINE_X, 1, 2);
        BlockPos side = d.at(LINE_X + 2, 1, 2);
        BlockPos[] belt = segments(d, 1, 3);
        d.lay(belt[0], belt[2]);
        d.lay(corner, end);
        d.say(d.top(corner),
                "To make a bend, place the next conveyor facing the new direction.",
                "Pour tourner, posez le convoyeur suivant en regardant dans la nouvelle direction.");
        d.lay(side, d.at(LINE_X + 1, 1, 2));
        d.say(d.top(junction),
                "A line can also join another one from the side. Items slip in when there is room.",
                "Une ligne peut aussi en rejoindre une autre par le côté. Les objets s'insèrent quand il y a la place.");
        d.reveal(Direction.WEST, d.at(LINE_X - 1, 1, 3), d.at(LINE_X - 2, 1, 3), d.at(LINE_X - 3, 1, 3));
        d.light(d.at(LINE_X - 1, 1, 3), true);
        d.light(d.at(LINE_X - 3, 1, 3), true);
        d.run(true, belt);
        d.run(true, corner, d.at(LINE_X + 1, 1, 4), end, side, d.at(LINE_X + 1, 1, 2));
        d.sayDuring(PonderPalette.GREEN, d.top(d.at(LINE_X - 1, 1, 3)),
                "One motor drives everything that is joined: bends, junctions and side lines.",
                "Un seul moteur entraîne tout ce qui se touche : virages, jonctions et lignes de côté.",
                () -> {
                    Shown straight = d.ride(ModItems.RESISTOR.toStack(4), belt[0], corner, end);
                    d.pause(PIECE_INTERVAL);
                    Shown merging = d.ride(ModItems.CAPACITOR.toStack(4), side, junction, corner, end);
                    d.pause(95);
                    d.stop(straight);
                    d.pause(PIECE_INTERVAL);
                    d.stop(merging);
                });
    }

    private static void motorSignal(Director d) {
        BlockPos motor = d.at(LINE_X - 1, 1, 3);
        BlockPos cable = motor.above();
        BlockPos board = cable.north();
        BlockPos[] belt = segments(d, 1, 5);
        d.reveal(Direction.UP, belt);
        d.reveal(Direction.WEST, motor, d.at(LINE_X - 2, 1, 3), d.at(LINE_X - 3, 1, 3));
        d.light(motor, true);
        d.light(d.at(LINE_X - 3, 1, 3), true);
        d.run(true, belt);
        d.say(d.top(motor),
                "With nothing on its connector, a powered motor runs all the time.",
                "Sans rien sur son connecteur, un moteur alimenté tourne tout le temps.");
        d.reveal(Direction.UP, cable, board, d.at(LINE_X - 1, 1, 2));
        d.light(motor, false);
        d.run(false, belt);
        d.say(d.top(cable),
                "Put a signal cable on top, and the motor obeys it: it now waits for an order.",
                "Posez un câble de signal dessus, et le moteur lui obéit : il attend maintenant un ordre.");
        Shown signal = d.current(Wire.SIGNAL, 4, board, cable);
        d.light(motor, true);
        d.run(true, belt);
        d.say(d.top(board),
                "A 1 on conductor 0 (RUN) starts the belt. A 0, or no signal at all, stops it.",
                "Un 1 sur le conducteur 0 (RUN) lance la bande. Un 0, ou pas de signal du tout, l'arrête.");
        d.stop(signal);
        d.light(motor, false);
        d.run(false, belt);
        d.tip(d.top(motor),
                "With an 8-bit bus, conductors 4 to 7 also tell your circuit if the motor is ready, running or faulty.",
                "Avec un bus de 8, les conducteurs 4 à 7 disent aussi à votre circuit s'il est prêt, en marche ou en défaut.");
    }

    private static void sorter(Director d) {
        BlockPos start = d.at(LINE_X, 1, 1);
        BlockPos sorter = d.at(LINE_X, 1, 3);
        BlockPos straight = d.at(LINE_X, 1, 5);
        BlockPos west = d.at(LINE_X - 2, 1, 3);
        BlockPos east = d.at(LINE_X + 2, 1, 3);
        d.lay(start, d.at(LINE_X, 1, 2));
        d.reveal(Direction.UP, sorter);
        d.say(d.top(sorter),
                "A sorter is a belt with three exits: straight on, left and right.",
                "L'aiguillage est une bande à trois sorties : tout droit, à gauche et à droite.");
        d.reveal(Direction.UP, d.at(LINE_X, 1, 4), straight, d.at(LINE_X - 1, 1, 3), west,
                d.at(LINE_X + 1, 1, 3), east);
        d.click(d.face(sorter, Direction.WEST), Pointing.DOWN, ModItems.RESISTOR);
        d.ponder().world().modifyBlockEntity(sorter, ConveyorSorterBlockEntity.class,
                be -> be.setFilter(Direction.WEST, ModItems.RESISTOR.toStack()));
        d.say(d.face(sorter, Direction.WEST),
                "Click the edge of an exit with an item: that exit now takes only this item.",
                "Cliquez sur le bord d'une sortie avec un objet : elle ne prend plus que celui-là.");
        d.ponder().world().modifyBlockEntity(sorter, ConveyorSorterBlockEntity.class,
                be -> be.setFilter(Direction.EAST, ModItems.CAPACITOR.toStack()));
        d.run(true, start, d.at(LINE_X, 1, 2), d.at(LINE_X, 1, 4), d.at(LINE_X - 1, 1, 3), d.at(LINE_X + 1, 1, 3));
        d.sayDuring(PonderPalette.WHITE, d.top(straight),
                "What no filter wants goes to an exit without a filter. If there is none, it waits.",
                "Ce qu'aucun filtre ne veut part vers une sortie sans filtre. S'il n'y en a pas, il attend.",
                () -> {
                    Shown resistor = d.ride(ModItems.RESISTOR.toStack(), start, sorter, west);
                    d.pause(PIECE_INTERVAL);
                    Shown capacitor = d.ride(ModItems.CAPACITOR.toStack(), start, sorter, east);
                    d.pause(PIECE_INTERVAL);
                    Shown wire = d.ride(ModItems.COPPER_WIRE.toStack(), start, sorter, straight);
                    d.pause(85);
                    d.stop(resistor);
                    d.stop(capacitor);
                    d.stop(wire);
                });
        d.tip(d.top(sorter),
                "Bus cable underneath: your circuit chooses instead. RUN lets an item go; SEL is 0 ahead, 1 left, 2 right.",
                "Bus par-dessous : votre circuit choisit. RUN laisse partir, SEL vaut 0 tout droit, 1 à gauche, 2 à droite.");
    }

    private static void sensor(Director d) {
        BlockPos sensor = d.at(LINE_X - 1, 1, 3);
        BlockPos cable = sensor.north();
        BlockPos board = cable.north();
        BlockPos[] belt = segments(d, 1, 5);
        d.reveal(Direction.UP, belt);
        d.run(true, belt);
        d.reveal(Direction.WEST, sensor);
        d.say(d.top(sensor),
                "An optical sensor watches the piece of belt in front of its lens. It needs no power.",
                "Un capteur optique surveille le morceau de bande devant son objectif. Il se passe de courant.");
        d.reveal(Direction.WEST, cable, board);
        Shown piece = d.ride(ModItems.RESISTOR.toStack(4), belt[0], belt[4]);
        d.pause(30); // la pièce entre dans le segment surveillé
        d.light(sensor, true);
        Shown signal = d.current(Wire.SIGNAL, 4, sensor, board);
        d.pause(20);
        d.light(sensor, false);
        d.stop(signal);
        d.pause(20);
        d.stop(piece);
        d.say(d.top(cable),
                "Its signal is 1 while an item is there, 0 otherwise.",
                "Son signal vaut 1 tant qu'un objet est là, et 0 sinon.");
        d.click(d.top(sensor), Pointing.DOWN, ModItems.CAPACITOR);
        d.say(d.top(sensor),
                "Click it with an item to make it watch for that item only. An empty hand removes the filter.",
                "Cliquez dessus avec un objet pour qu'il ne guette que celui-là. À main vide, le filtre s'en va.");
        d.tip(d.top(board),
                "A board can then count the items, stop the belt or start a machine at the right moment.",
                "Une carte peut alors compter les objets, arrêter la bande ou lancer une machine au bon moment.");
    }

    private static void teachArm(Director d) {
        BlockPos arm = d.at(LINE_X, 1, 3);
        BlockPos pick = d.at(LINE_X - 2, 1, 1);
        BlockPos place = d.at(LINE_X + 2, 1, 1);
        d.reveal(Direction.UP, arm);
        d.say(d.face(arm, Direction.NORTH),
                "A robotic arm moves items between chests, conveyors and machines, up to 3 blocks away.",
                "Un bras robotisé déplace des objets entre coffres, convoyeurs et machines, à 3 blocs au plus.");
        d.reveal(Direction.UP, d.at(LINE_X, 1, 4), d.at(LINE_X, 1, 5), d.at(LINE_X, 1, 6));
        d.light(d.at(LINE_X, 1, 6), true);
        d.reveal(Direction.UP, pick, place);
        d.click(d.top(arm), Pointing.DOWN, ModItems.TEACH_PENDANT);
        d.pause(20);
        d.click(d.top(pick), Pointing.DOWN, ModItems.TEACH_PENDANT);
        d.pause(20);
        d.click(d.top(place), Pointing.DOWN, ModItems.TEACH_PENDANT);
        d.say(d.face(pick, Direction.WEST),
                "With a teach pendant, click the arm, then where to pick, then where to place. It knows up to %s moves.",
                "Avec un boîtier d'apprentissage, cliquez sur le bras, la prise, puis la dépose. Il retient %s mouvements.",
                RoboticArmBlockEntity.MAX_MOVES);
        d.sayDuring(PonderPalette.WHITE, d.face(arm, Direction.NORTH),
                "In Manual mode, the Cycle button on its screen makes one move, with up to 16 items.",
                "En mode Manuel, le bouton Cycle de son écran fait un mouvement, avec 16 objets au plus.",
                () -> cycle(d, arm, pick, place, ModItems.RESISTOR.toStack(16)));
        d.say(d.at(LINE_X, 1, 4).getCenter(),
                "Its plug is at the back: %s V, %s W while it moves.",
                "Sa prise est à l'arrière : %s V, %s W pendant qu'il bouge.",
                (int) RoboticArmBlockEntity.NOMINAL_V, (int) RoboticArmBlockEntity.NOMINAL_W);
        d.tip(d.top(pick),
                "On the screen, click a move with an item to filter it, or on its cross to forget it.",
                "Dans l'écran, cliquez sur un mouvement avec un objet pour le filtrer, ou sur sa croix pour l'oublier.");
    }

    /** Un cycle complet : aller à la prise à vide, puis porter à la dépose. */
    private static void cycle(Director d, BlockPos arm, BlockPos pick, BlockPos place, ItemStack piece) {
        d.light(arm, true);
        d.swing(arm, pick, ItemStack.EMPTY);
        d.swing(arm, place, piece);
        d.ponder().world().modifyBlockEntity(arm, RoboticArmBlockEntity.class,
                robot -> robot.demonstrate(place, ItemStack.EMPTY, 1));
        d.light(arm, false);
    }

    private static void remoteArm(Director d) {
        BlockPos arm = d.at(LINE_X, 1, 3);
        BlockPos cable = d.at(LINE_X - 1, 1, 3);
        BlockPos board = d.at(LINE_X - 2, 1, 3);
        BlockPos pick = d.at(LINE_X - 2, 1, 1);
        BlockPos press = d.at(LINE_X + 2, 1, 1);
        d.reveal(Direction.UP, arm, d.at(LINE_X, 1, 4), d.at(LINE_X, 1, 5), d.at(LINE_X, 1, 6), pick, press);
        d.light(d.at(LINE_X, 1, 6), true);
        d.say(d.face(arm, Direction.NORTH),
                "To make an arm work on its own, switch its screen to Remote.",
                "Pour qu'un bras travaille seul, passez son écran sur Distance.");
        d.reveal(Direction.WEST, cable, board);
        d.say(d.top(cable),
                "Its signal connectors are on the left and right of its base. Conductor 0 is RUN.",
                "Ses connecteurs de signal sont à gauche et à droite du socle. Le conducteur 0 est RUN.");
        Shown signal = d.current(Wire.SIGNAL, 4, board, arm);
        d.sayDuring(PonderPalette.WHITE, d.top(press),
                "While RUN is 1, it chains the moves it can make: there is an item to pick, and room to place it.",
                "Tant que RUN vaut 1, il enchaîne les mouvements possibles : un objet à prendre, et la place de le poser.",
                () -> {
                    cycle(d, arm, pick, press, ModItems.LAMINATE.toStack(4));
                    cycle(d, arm, pick, press, new ItemStack(Items.COPPER_INGOT, 4));
                });
        d.stop(signal);
        d.tip(d.top(arm),
                "8-bit bus: conductors 1 to 3 choose the move, from 1 to 6. 0 lets the arm choose.",
                "Avec un bus de 8, les conducteurs 1 à 3 choisissent le mouvement, de 1 à 6. 0 laisse le bras choisir.");
    }
}
