package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * L'atelier type d'un tutoriel de machine : la machine de face, son câble et son générateur derrière elle.
 *
 * <p>Toutes les machines s'expliquent dans le même ordre : ce qu'elle fait, son alimentation, ce qu'on y met, son
 * travail, ce qui en sort. Le joueur retrouve ses repères d'un tutoriel à l'autre.
 */
final class Workshop {

    private static final int SIZE = 5;
    private static final BlockPos MACHINE = new BlockPos(3, 1, 1);
    private static final BlockPos PLUG = new BlockPos(3, 1, 2);
    private static final BlockPos CABLE_END = new BlockPos(3, 1, 3);
    private static final BlockPos GENERATOR = new BlockPos(3, 1, 4);
    /** Vitesse des impulsions dans le câble : lente au repos, plus rapide quand la machine travaille. */
    private static final double BUSY_SPEED = 3;
    private static final int TICKS_PER_SECOND = 20;
    /** Durée d'un travail à l'écran, quelle que soit sa vraie durée (affichée au-dessus), en ticks. */
    private static final int WORK_TICKS = 60;
    /** Durée pendant laquelle un produit reste visible devant la machine, en ticks. */
    private static final int PRODUCT_TICKS = 140;

    private final Director d;
    private final MachineKind kind;

    private Workshop(Director d, MachineKind kind) {
        this.d = d;
        this.kind = kind;
    }

    static Stage stage(Block machine) {
        return new Stage(SIZE)
                .put(MACHINE.getX(), 1, MACHINE.getZ(), machine, Direction.NORTH)
                .fill(PLUG.getX(), 1, PLUG.getZ(), CABLE_END.getX(), 1, CABLE_END.getZ(), ModBlocks.COPPER_CABLE.get())
                .put(GENERATOR.getX(), 1, GENERATOR.getZ(), ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH);
    }

    /** La machine arrive, et dit à quoi elle sert. */
    static Workshop open(Director d, MachineKind kind, String english, String french) {
        Workshop workshop = new Workshop(d, kind);
        d.reveal(Direction.UP, MACHINE);
        d.say(workshop.top(), english, french);
        d.reveal(Direction.UP, GENERATOR);
        d.lay(CABLE_END, PLUG);
        d.light(GENERATOR, true);
        d.say(d.face(PLUG, Direction.WEST),
                "Power plug at the back: %s V, %s W.",
                "Prise à l'arrière : %s V, %s W.",
                (int) kind.nominalV(), (int) kind.nominalW());
        return workshop;
    }

    /** @return la durée normale d'une opération, en secondes */
    static int seconds(MachineKind kind) {
        return kind.durationTicks() / TICKS_PER_SECOND;
    }

    Vec3 top() {
        return d.top(MACHINE);
    }

    /** Point d'ancrage des textes qui parlent de ce qui sort de la machine. */
    Vec3 front() {
        return d.face(MACHINE, Direction.WEST);
    }

    /** Fait entrer des matières, l'une après l'autre, pendant qu'un texte les nomme. */
    void feed(String english, String french, ItemLike... items) {
        ItemStack[] stacks = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            stacks[i] = new ItemStack(items[i]);
        }
        feed(english, french, stacks);
    }

    void feed(String english, String french, ItemStack... stacks) {
        d.sayDuring(PonderPalette.WHITE, front(), english, french, () -> {
            for (ItemStack stack : stacks) {
                d.insert(stack, MACHINE);
            }
        });
    }

    /** La machine travaille pendant la durée normale de l'opération. */
    void run() {
        run(seconds(kind));
    }

    /** La machine travaille, et le courant passe. */
    void run(int seconds) {
        Shown current = d.current(Wire.COPPER, BUSY_SPEED, GENERATOR, MACHINE);
        d.work(MACHINE, kind, seconds, WORK_TICKS);
        d.stop(current);
    }

    /** Le produit sort par l'avant, et un texte dit ce que c'est. */
    void deliver(ItemLike product, String english, String french) {
        d.eject(new ItemStack(product), MACHINE, Direction.NORTH, PRODUCT_TICKS);
        d.say(front(), english, french);
    }

    void tip(String english, String french) {
        d.tip(top(), english, french);
    }

    void warn(String english, String french) {
        d.warn(top(), english, french);
    }
}
