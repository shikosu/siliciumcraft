package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.block.display.DisplayBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.sim.industry.HoistTrip;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.client.tutorial.element.BeltElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.CurrentElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.DrawingElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.DrawingElement.Drawing;
import eu.teovidal.siliciumcraft.client.tutorial.element.DrawingElement.Levels;
import eu.teovidal.siliciumcraft.client.tutorial.element.GlowElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.ItemElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.MeterElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.MeterElement.Frame;
import eu.teovidal.siliciumcraft.client.tutorial.element.MeterElement.Reading;
import eu.teovidal.siliciumcraft.client.tutorial.element.ScreenElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.TableElement;
import eu.teovidal.siliciumcraft.client.tutorial.element.WorkElement;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.InputElementBuilder;
import net.createmod.ponder.api.element.PonderElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Metteur en scène d'un tutoriel : le vocabulaire commun à tous nos scripts, par-dessus celui de Ponder.
 *
 * <p>Un script ne joue rien lui-même : il <b>programme</b> une suite d'instructions que Ponder rejoue ensuite,
 * autant de fois que le joueur le demande. {@link #clock} est donc l'heure <i>dans la scène</i> à laquelle
 * l'instruction suivante aura lieu ; seules les attentes la font avancer.
 *
 * <p>Chaque texte est écrit dans les deux langues au même endroit. En jeu, Ponder prend la traduction dans les
 * fichiers de langue ; la génération de données remplit ces fichiers en déroulant les scripts à vide.
 */
public final class Director {

    /** Reçoit les textes d'un tutoriel, dans l'ordre. La clé est celle que Ponder lui donnera. */
    @FunctionalInterface
    public interface TextSink {
        void accept(String key, String english, String french);
    }

    /** Câbles, vus par l'animation du courant. */
    public enum Wire {
        COPPER(3, CURRENT_COLOR), POWER(5, CURRENT_COLOR), SIGNAL(2, SIGNAL_COLOR), BUS(3, SIGNAL_COLOR);

        /** Marge entre un câble et l'impulsion qui l'entoure, en seizièmes de bloc. */
        private static final double CLEARANCE = 0.6;

        private final double halfWidth;
        private final int color;

        /** @param apothem demi-largeur du câble, en seizièmes de bloc */
        Wire(double apothem, int color) {
            this.halfWidth = (apothem + CLEARANCE) / 16;
            this.color = color;
        }
    }

    /** Élément à l'écran jusqu'à ce que le script l'arrête. */
    public static final class Shown {
        private final int start;
        private int end = -1;
        private final List<Frame> frames = new ArrayList<>();
        private final List<Levels> levels = new ArrayList<>();

        private Shown(int start) {
            this.start = start;
        }

        private int life() {
            return end - start;
        }
    }

    public static final int CURRENT_COLOR = 0xFFB428;
    public static final int SIGNAL_COLOR = 0x4CE07A;
    /** Lumière d'une lampe à incandescence. */
    private static final int LAMP_COLOR = 0xFFC45A;
    private static final float GLOW_RADIUS = 1.1F;
    /** Hauteur de l'ampoule au-dessus du centre du bloc, en blocs. */
    private static final double BULB_HEIGHT = 0.25;

    /** Temps de lecture : un délai pour porter les yeux sur la bulle, puis un tick par caractère (20 par s). */
    private static final int READING_START_TICKS = 25;
    /** Silence après chaque texte, en ticks. */
    private static final int PAUSE_TICKS = 8;
    /** Durée de l'arrivée d'une partie du décor, en ticks (fixée par Ponder à 15, on n'attend pas la fin). */
    private static final int REVEAL_TICKS = 10;
    private static final int TRAVEL_TICKS = 20;
    /** Vitesse d'une bande à pleine puissance, en blocs par tick. */
    private static final double BELT_SPEED = 1.0 / 20;
    /** Durée d'un demi-cycle de bras, en ticks. */
    private static final int SWING_TICKS = 24;
    /** Durée pendant laquelle une icône de clic reste affichée, en ticks. */
    private static final int CLICK_TICKS = 30;
    private static final int TICKS_PER_SECOND = 20;
    /** Un plateau plus grand que cela est réduit pour tenir à l'écran, en blocs. */
    private static final float FULL_SCALE_SIZE = 6F;

    private final Tutorial tutorial;
    private final SceneBuilder scene;
    private final SceneBuildingUtil util;
    private final TextSink sink;
    private final List<Shown> open = new ArrayList<>();
    private int clock;
    private int texts;

    public Director(Tutorial tutorial, SceneBuilder scene, SceneBuildingUtil util, TextSink sink) {
        this.tutorial = tutorial;
        this.scene = scene;
        this.util = util;
        this.sink = sink;
    }

    /** Programme le tutoriel entier. */
    public void play() {
        scene.title(tutorial.id(), tutorial.english());
        sink.accept("header", tutorial.english(), tutorial.french());
        scene.configureBasePlate(0, 0, tutorial.stage().size());
        scene.scaleSceneView(Math.min(1F, FULL_SCALE_SIZE / tutorial.stage().size()));
        scene.showBasePlate();
        pause(REVEAL_TICKS);
        tutorial.script().accept(this);
        pause(PAUSE_TICKS);
        List.copyOf(open).forEach(this::stop);
        scene.markAsFinished();
    }

    // ---- Lieux ----

    public BlockPos at(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }

    /** @return le milieu du dessus d'un bloc */
    public Vec3 top(BlockPos pos) {
        return util.vector().topOf(pos);
    }

    /** @return le milieu d'une face d'un bloc */
    public Vec3 face(BlockPos pos, Direction side) {
        return util.vector().blockSurface(pos, side);
    }

    public Vec3 center(BlockPos pos) {
        return util.vector().centerOf(pos);
    }

    // ---- Temps ----

    public void pause(int ticks) {
        scene.idle(ticks);
        clock += ticks;
    }

    // ---- Décor ----

    /** Fait arriver des blocs ensemble, depuis la direction donnée. */
    public void reveal(Direction from, BlockPos... blocks) {
        Selection selection = util.select().position(blocks[0]);
        for (BlockPos block : blocks) {
            selection = selection.copy().add(util.select().position(block));
        }
        scene.world().showSection(selection, from.getOpposite());
        pause(REVEAL_TICKS);
    }

    /** Fait arriver un pavé d'un coup, depuis la direction donnée. */
    public void revealBox(Direction from, BlockPos corner, BlockPos opposite) {
        scene.world().showSection(util.select().fromTo(corner, opposite), from.getOpposite());
        pause(REVEAL_TICKS);
    }

    /** Pose des blocs un par un, du premier au dernier : la façon dont on tire un câble. */
    public void lay(BlockPos from, BlockPos to) {
        for (BlockPos block : line(from, to)) {
            scene.world().showSection(util.select().position(block), Direction.DOWN);
            pause(3);
        }
        pause(REVEAL_TICKS / 2);
    }

    public void set(BlockPos pos, BlockState state, boolean particles) {
        scene.world().setBlock(pos, state, particles);
    }

    public void change(BlockPos pos, UnaryOperator<BlockState> change) {
        scene.world().modifyBlock(pos, change, false);
    }

    /** Allume ou éteint un bloc qui a un état « en marche ». */
    public void light(BlockPos pos, boolean lit) {
        change(pos, state -> state.setValue(BlockStateProperties.LIT, lit));
    }

    /** Montre ces LED sur un afficheur : un bit par segment ou par point. */
    public void display(BlockPos pos, long leds) {
        scene.world().modifyBlockEntityNBT(util.select().position(pos), DisplayBlockEntity.class,
                tag -> tag.putLong(DisplayBlockEntity.SHOWN_KEY, leds));
    }

    /** Accès direct à Ponder, pour ce que ce vocabulaire ne couvre pas. */
    public SceneBuilder ponder() {
        return scene;
    }

    // ---- Textes ----

    /** Texte ancré à un point du décor ; la scène attend qu'il soit lu. */
    public void say(Vec3 target, String english, String french, Object... values) {
        sayDuring(PonderPalette.WHITE, target, english, french, () -> { }, values);
    }

    /** Point à retenir, en vert. */
    public void tip(Vec3 target, String english, String french, Object... values) {
        sayDuring(PonderPalette.GREEN, target, english, french, () -> { }, values);
    }

    /** Danger ou erreur fréquente, en rouge. */
    public void warn(Vec3 target, String english, String french, Object... values) {
        sayDuring(PonderPalette.RED, target, english, french, () -> { }, values);
    }

    /** Texte affiché pendant que d'autres choses se passent ; la scène attend qu'il soit lu. */
    public void sayDuring(PonderPalette color, Vec3 target, String english, String french, Runnable actions,
                          Object... values) {
        int ticks = READING_START_TICKS + Math.max(english.length(), french.length());
        int end = clock + ticks;
        texts++;
        sink.accept("text_" + texts, english, french);
        scene.overlay().showText(ticks)
                .colored(color)
                .pointAt(target)
                .placeNearTarget()
                .attachKeyFrame()
                .text(english, values);
        actions.run();
        if (end > clock) {
            pause(end - clock);
        }
        pause(PAUSE_TICKS);
    }

    // ---- Gestes du joueur ----

    /** Clic droit sur un bloc, main vide ou avec un item. */
    public void click(Vec3 target, Pointing side, ItemLike item) {
        InputElementBuilder input = scene.overlay().showControls(target, side, CLICK_TICKS).rightClick();
        if (item != null) {
            input.withItem(new ItemStack(item));
        }
        pause(CLICK_TICKS / 3);
    }

    /** Clic droit en étant accroupi. */
    public void sneakClick(Vec3 target, Pointing side) {
        scene.overlay().showControls(target, side, CLICK_TICKS).rightClick().whileSneaking();
        pause(CLICK_TICKS / 3);
    }

    // ---- Électricité ----

    /**
     * Montre le courant dans un câble, jusqu'à {@link #stop}.
     *
     * @param blocksPerSecond vitesse des impulsions : elle doit croître avec l'intensité
     * @param path            blocs de passage, alignés deux à deux ; les bouts peuvent être dans une machine
     */
    public Shown current(Wire wire, double blocksPerSecond, BlockPos... path) {
        List<Vec3> points = Arrays.stream(path).map(this::center).toList();
        return show(life -> new CurrentElement(points, life, blocksPerSecond / TICKS_PER_SECOND, wire.halfWidth,
                wire.color));
    }

    /** Affiche des mesures près d'un point, jusqu'à {@link #stop}. */
    public Shown meter(Vec3 target, Pointing side, Reading... readings) {
        Shown shown = new Shown(clock);
        shown.frames.add(new Frame(0, List.of(readings)));
        return show(shown, life -> new MeterElement(target, side, shown.frames, life));
    }

    /** Fait glisser un afficheur vers de nouvelles valeurs (mêmes grandeurs, même ordre). */
    public void update(Shown meter, Reading... readings) {
        meter.frames.add(new Frame(clock - meter.start, List.of(readings)));
    }

    /** Allume une lampe : le bloc, et son halo jusqu'à {@link #dim}. */
    public Shown shine(BlockPos lamp, double brightness) {
        light(lamp, true);
        return show(life -> new GlowElement(center(lamp).add(0, BULB_HEIGHT, 0), GLOW_RADIUS, LAMP_COLOR,
                (float) brightness, life));
    }

    public void dim(BlockPos lamp, Shown glow) {
        light(lamp, false);
        stop(glow);
    }

    /** Retire ce que {@code current}, {@code meter}, {@code draw}… ont affiché. */
    public void stop(Shown shown) {
        if (open.remove(shown)) {
            shown.end = clock;
        }
    }

    // ---- Écrans ----

    /** Dessine un circuit symbole par symbole dans une bulle ; la scène attend la fin du dessin. */
    public Shown draw(Vec3 target, Pointing side, Drawing drawing) {
        Shown shown = new Shown(clock);
        show(shown, life -> new DrawingElement(target, side, drawing, shown.levels, life));
        pause(DrawingElement.drawingTicks(drawing));
        return shown;
    }

    /** Met des nœuds d'un circuit dessiné au niveau haut, et tous les autres au niveau bas. */
    public void drive(Shown drawing, String... high) {
        drawing.levels.add(new Levels(clock - drawing.start, Set.of(high)));
    }

    /** Remplit une table de vérité ligne après ligne, sans attendre. */
    public Shown table(Vec3 target, Pointing side, List<String> header, List<List<String>> rows, int ticksPerRow) {
        return show(life -> new TableElement(target, side, header, rows, ticksPerRow, life));
    }

    /** Écrit des lignes sur un écran de terminal, sans attendre. */
    public Shown screen(Vec3 target, Pointing side, String... lines) {
        return show(life -> new ScreenElement(target, side, List.of(lines), life));
    }

    // ---- Industrie ----

    /** Met une bande en marche ou l'arrête. */
    public void run(boolean running, BlockPos... segments) {
        for (BlockPos segment : segments) {
            change(segment, state -> state.setValue(ConveyorBlock.RUNNING, running));
        }
    }

    /**
     * Fait avancer une pièce sur une bande, du centre du premier bloc à celui du dernier, où elle reste jusqu'à
     * {@link #stop} ; la scène n'attend pas.
     *
     * @param path blocs de passage, alignés deux à deux
     */
    public Shown ride(ItemStack stack, BlockPos... path) {
        List<Vec3> points = Arrays.stream(path)
                .map(pos -> Vec3.atBottomCenterOf(pos).add(0, ConveyorBlock.SURFACE, 0)).toList();
        return show(life -> new BeltElement(stack, points, BELT_SPEED, life));
    }

    /** Amène la ventouse d'un bras sur un bloc ; la scène attend l'arrivée. */
    public void swing(BlockPos arm, BlockPos target, ItemStack held) {
        scene.world().modifyBlockEntity(arm, RoboticArmBlockEntity.class,
                robot -> robot.demonstrate(target, held, SWING_TICKS));
        pause(SWING_TICKS);
    }

    /** Fait travailler une machine de ligne sur un panneau ; la scène attend la fin. */
    public void process(ItemStack panel, int ticks, BlockPos... cells) {
        for (BlockPos cell : cells) {
            light(cell, true);
        }
        scene.world().modifyBlockEntity(cells[0], AssemblyMachineBlockEntity.class,
                machine -> machine.demonstrate(panel, ticks));
        pause(ticks);
        scene.world().modifyBlockEntity(cells[0], AssemblyMachineBlockEntity.class,
                machine -> machine.demonstrate(ItemStack.EMPTY, ticks));
        for (BlockPos cell : cells) {
            light(cell, false);
        }
    }

    /** Pose une boîte sur le port d'une machine à lots, ou l'en retire, sans attendre. */
    public void port(BlockPos machine, int slot, ItemStack pod) {
        scene.world().modifyBlockEntity(machine, AssemblyMachineBlockEntity.class,
                lots -> lots.items().setStackInSlot(slot, pod.copy()));
    }

    /**
     * Fait faire un trajet au chariot d'une station ; la scène n'attend pas.
     *
     * @param rails cases du rail, du départ à l'arrivée
     * @param dropM descente de la pince au bout, en mètres
     * @param after ce qu'il tient après avoir ouvert ou fermé sa pince
     */
    public HoistTrip hoist(BlockPos dock, List<BlockPos> rails, double dropM, ItemStack after) {
        List<BlockPos> path = rails.stream().map(rail -> rail.subtract(dock)).toList();
        scene.world().modifyBlockEntity(dock, HoistDockBlockEntity.class,
                hoist -> hoist.demonstrate(path, dropM, after));
        return new HoistTrip(path.size() - 1, dropM);
    }

    // ---- Machines ----

    /** Un item entre dans une machine par le dessus. */
    public void insert(ItemStack stack, BlockPos machine) {
        Vec3 slot = top(machine);
        item(stack, slot.add(0, 1.4, 0), slot.add(0, -0.3, 0), TRAVEL_TICKS);
        pause(TRAVEL_TICKS);
    }

    public void insert(ItemLike item, BlockPos machine) {
        insert(new ItemStack(item), machine);
    }

    /** Un produit passe d'une machine à la suivante. */
    public void carry(ItemLike product, BlockPos from, BlockPos to) {
        item(new ItemStack(product), top(from), top(to).add(0, 0.3, 0), TRAVEL_TICKS);
        pause(TRAVEL_TICKS);
        insert(product, to);
    }

    /** Un item sort par une face, se pose devant et y reste {@code ticks} ticks ; la scène n'attend que la sortie. */
    public void eject(ItemStack stack, BlockPos machine, Direction side, int ticks) {
        Vec3 landing = center(machine).add(Vec3.atLowerCornerOf(side.getNormal()).scale(1.1));
        scene.addInstruction(ponder -> {
            ItemElement element = new ItemElement(stack, center(machine), landing, TRAVEL_TICKS, ticks);
            ponder.addElement(element);
        });
        pause(TRAVEL_TICKS);
    }

    /** Déplace un item d'un point à un autre ; la scène n'attend pas. */
    public void item(ItemStack stack, Vec3 from, Vec3 to, int ticks) {
        scene.addInstruction(ponder -> ponder.addElement(new ItemElement(stack, from, to, ticks, ticks)));
    }

    /**
     * Fait travailler une machine : elle s'allume, sa barre se remplit, puis elle s'éteint.
     *
     * @param seconds durée réelle, affichée ; l'animation, elle, dure {@code ticks}
     */
    public void work(BlockPos pos, MachineKind kind, int seconds, int ticks) {
        String label = "%.0f V · %.0f W · %d s".formatted(kind.nominalV(), kind.nominalW(), seconds);
        light(pos, true);
        smoke(pos, ParticleTypes.SMOKE, ticks);
        scene.addInstruction(ponder ->
                ponder.addElement(new WorkElement(top(pos), Pointing.DOWN, label, ticks)));
        pause(ticks);
        light(pos, false);
    }

    /** Fumée ou étincelles au-dessus d'un bloc, sans attendre. */
    public void smoke(BlockPos pos, ParticleOptions particle, int ticks) {
        scene.effects().emitParticles(top(pos),
                scene.effects().simpleParticleEmitter(particle, new Vec3(0, 0.02, 0)), 0.3F, ticks);
    }

    // ---- Interne ----

    private Shown show(IntFunction<PonderElement> factory) {
        return show(new Shown(clock), factory);
    }

    /** L'élément est créé au moment de la lecture : sa fin, donnée plus loin dans le script, est alors connue. */
    private Shown show(Shown shown, IntFunction<PonderElement> factory) {
        open.add(shown);
        scene.addInstruction(ponder -> ponder.addElement(factory.apply(shown.life())));
        return shown;
    }

    static List<BlockPos> line(BlockPos from, BlockPos to) {
        List<BlockPos> blocks = new ArrayList<>();
        int steps = from.distManhattan(to);
        for (int i = 0; i <= steps; i++) {
            BlockPos delta = to.subtract(from);
            blocks.add(steps == 0 ? from : from.offset(delta.getX() * i / steps, delta.getY() * i / steps,
                    delta.getZ() * i / steps));
        }
        return blocks;
    }
}
