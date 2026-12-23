package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.client.tutorial.element.MeterElement.Reading;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;

/** Tutoriel commun à toutes les machines : les entonnoirs et l'alimentation. */
final class MachineTutorials {

    private static final int X = 3;
    private static final int Z = 1;

    private MachineTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static Tutorial automation() {
        return new Tutorial("machine_automation", TutorialTopic.COMPONENTS,
                "Automating a machine", "Automatiser une machine",
                new Stage(5)
                        .put(X, 1, Z, Blocks.HOPPER.defaultBlockState()
                                .setValue(HopperBlock.FACING, Direction.WEST))
                        .put(X - 1, 1, Z, Blocks.CHEST, Direction.WEST)
                        .put(X, 2, Z, ModBlocks.WIRE_DRAWER.get(), Direction.NORTH)
                        .put(X, 3, Z, Blocks.HOPPER)
                        .fill(X, 1, Z + 1, X, 1, Z + 3, Blocks.SMOOTH_STONE)
                        .fill(X, 2, Z + 1, X, 2, Z + 2, ModBlocks.COPPER_CABLE.get())
                        .put(X, 2, Z + 3, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH),
                List.of(ModBlocks.fabricationMachines()), MachineTutorials::automation);
    }

    private static void automation(Director d) {
        BlockPos collector = d.at(X, 1, Z);
        BlockPos chest = d.at(X - 1, 1, Z);
        BlockPos machine = d.at(X, 2, Z);
        BlockPos feeder = d.at(X, 3, Z);
        BlockPos generator = d.at(X, 2, Z + 3);
        d.ponder().setSceneOffsetY(-1); // le décor a trois étages : on le descend sous le titre
        d.reveal(Direction.UP, collector, machine);
        d.click(d.top(machine), Pointing.DOWN, null);
        d.say(d.face(machine, Direction.WEST),
                "Click a machine to open it and fill it by hand.",
                "Cliquez sur une machine pour l'ouvrir et la remplir à la main.");
        d.reveal(Direction.UP, feeder);
        d.sayDuring(PonderPalette.WHITE, d.face(feeder, Direction.WEST),
                "Or let a hopper fill it, from the top or the sides.",
                "Ou laissez un entonnoir la remplir, par le dessus ou les côtés.",
                () -> {
                    for (int i = 0; i < 3; i++) {
                        d.insert(Items.COPPER_INGOT, feeder);
                    }
                });
        d.revealBox(Direction.UP, d.at(X, 1, Z + 1), d.at(X, 1, Z + 3));
        d.reveal(Direction.UP, generator);
        d.lay(d.at(X, 2, Z + 2), d.at(X, 2, Z + 1));
        d.light(generator, true);
        d.light(machine, true);
        Shown current = d.current(Wire.COPPER, 3, generator, machine);
        d.reveal(Direction.WEST, chest);
        d.sayDuring(PonderPalette.WHITE, d.face(chest, Direction.WEST),
                "Underneath, a hopper only takes the finished products, never the ingredients.",
                "Dessous, un entonnoir ne prend que les produits finis, jamais les ingrédients.",
                () -> {
                    for (int i = 0; i < 3; i++) {
                        d.item(new ItemStack(ModItems.COPPER_WIRE.get()), d.center(machine), d.center(collector), 15);
                        d.pause(15);
                        d.item(new ItemStack(ModItems.COPPER_WIRE.get()), d.center(collector), d.center(chest), 15);
                        d.pause(15);
                    }
                });
        d.tip(d.face(feeder, Direction.WEST),
                "One hopper can bring every material. Exception: the layers of the diffusion furnace, placed by hand.",
                "Un seul entonnoir peut tout apporter. Exception : les couches du four à diffusion, à poser à la main.");
        Shown meter = d.meter(d.top(d.at(X, 2, Z + 1)), Pointing.DOWN, Reading.volts(12), Reading.watts(36));
        d.pause(30);
        d.stop(current);
        d.current(Wire.COPPER, 1.5, generator, machine);
        d.update(meter, Reading.volts(8.49), Reading.watts(18));
        d.warn(d.face(machine, Direction.WEST),
                "The speed follows the power received: with half the watts, the work takes twice as long.",
                "La vitesse suit la puissance reçue : avec deux fois moins de watts, le travail dure deux fois plus.");
    }
}
