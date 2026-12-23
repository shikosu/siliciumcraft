package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.block.CircuitBreakerBlock;
import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlockEntity;
import eu.teovidal.siliciumcraft.block.ContactorBlock;
import eu.teovidal.siliciumcraft.block.LeadAccumulatorBlock;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.client.tutorial.element.MeterElement.Reading;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * Tutoriels du réseau d'énergie ({@code docs/03-ENERGIE.md}).
 *
 * <p>Les mesures affichées sont celles que le vrai réseau donnerait : source {@code E} en série avec sa résistance
 * interne, câbles et charges résistives. Seule exception, annoncée par son texte : la ligne des pertes représente
 * 50 blocs, qui ne tiendraient pas à l'écran.
 */
final class EnergyTutorials {

    /**
     * La plupart des scènes sont une ligne, de la source (à gauche, devant) à la charge (à droite, au fond). Les
     * bulles s'ouvrent vers la droite : elles tombent ainsi sur le sol vide, sous la ligne.
     */
    private static final int LINE_SIZE = 7;
    private static final int LINE_X = 3;
    /** Décalage du décor vers le bas, pour qu'un afficheur au bout de la ligne passe sous le titre, en blocs. */
    private static final float METER_ROOM = -1F;

    /** Puissance maximale du générateur, en watts, et énergie d'un charbon, en kilojoules. */
    private static final int GENERATOR_MAX_W = (int) CombustionGeneratorBlockEntity.MAX_POWER_W;
    private static final int COAL_BURN_TICKS = 1600;
    private static final int COAL_KJ =
            (int) (COAL_BURN_TICKS * CombustionGeneratorBlockEntity.JOULES_PER_BURN_TICK / 1000);

    private EnergyTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("hand_crank_dynamo", TutorialTopic.ENERGY,
                        "Producing your first current", "Produire son premier courant",
                        new Stage(5)
                                .put(3, 1, 0, ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.NORTH)
                                .fill(3, 1, 1, 3, 1, 3, ModBlocks.COPPER_CABLE.get())
                                .put(3, 1, 4, ModBlocks.LAMP.get()),
                        List.of(ModBlocks.HAND_CRANK_DYNAMO, ModBlocks.LAMP), EnergyTutorials::dynamo),
                new Tutorial("voltage_drop", TutorialTopic.ENERGY,
                        "Why the voltage drops", "Pourquoi la tension baisse",
                        new Stage(5)
                                .put(3, 1, 0, ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.NORTH)
                                .fill(3, 1, 1, 3, 1, 3, ModBlocks.COPPER_CABLE.get())
                                .put(3, 1, 4, ModBlocks.LAMP.get())
                                .put(2, 1, 3, ModBlocks.LAMP.get())
                                .put(4, 1, 2, ModBlocks.LAMP.get()),
                        List.of(ModBlocks.LAMP, ModBlocks.HAND_CRANK_DYNAMO), EnergyTutorials::voltageDrop),
                new Tutorial("cable_losses", TutorialTopic.ENERGY,
                        "Carrying power without losing it", "Transporter sans gaspiller",
                        line(ModBlocks.COPPER_CABLE.get(), ModBlocks.COMBUSTION_GENERATOR.get())
                                .put(LINE_X - 1, 1, 6, ModBlocks.LAMINATING_PRESS.get(), Direction.WEST),
                        List.of(ModBlocks.COPPER_CABLE, ModBlocks.POWER_CABLE), EnergyTutorials::cableLosses),
                new Tutorial("cable_melting", TutorialTopic.ENERGY,
                        "When a cable overheats", "Quand un câble surchauffe",
                        line(ModBlocks.COPPER_CABLE.get(), ModBlocks.COMBUSTION_GENERATOR.get())
                                // 360 + 360 + 48 W sous 24 V : 32 A, et moins que les 800 W du générateur.
                                .put(LINE_X - 1, 1, 6, ModBlocks.ARC_FURNACE.get(), Direction.WEST)
                                .put(LINE_X - 1, 1, 5, ModBlocks.PROCESS_STATION.get(), Direction.WEST)
                                .put(LINE_X + 1, 1, 6, ModBlocks.ETCHING_STATION.get(), Direction.EAST),
                        List.of(ModBlocks.COPPER_CABLE, ModBlocks.POWER_CABLE, ModBlocks.CIRCUIT_BREAKER),
                        EnergyTutorials::cableMelting),
                new Tutorial("circuit_breaker", TutorialTopic.ENERGY,
                        "Protecting a line", "Protéger une ligne",
                        line(ModBlocks.COPPER_CABLE.get(), ModBlocks.COMBUSTION_GENERATOR.get())
                                .put(LINE_X, 1, 3, ModBlocks.CIRCUIT_BREAKER.get().defaultBlockState()
                                        .setValue(CircuitBreakerBlock.FACING, Direction.NORTH)
                                        .setValue(CircuitBreakerBlock.CLOSED, true))
                                .put(LINE_X - 1, 1, 6, ModBlocks.ARC_FURNACE.get(), Direction.WEST),
                        List.of(ModBlocks.CIRCUIT_BREAKER), EnergyTutorials::breaker),
                new Tutorial("lead_battery", TutorialTopic.ENERGY,
                        "Storing energy", "Mettre de l'énergie en réserve",
                        line(ModBlocks.COPPER_CABLE.get(), ModBlocks.COMBUSTION_GENERATOR.get())
                                .put(LINE_X - 1, 1, 3, ModBlocks.LEAD_BATTERY.get(), Direction.WEST)
                                .put(LINE_X, 1, 6, ModBlocks.LAMP.get()),
                        List.of(ModBlocks.LEAD_BATTERY), EnergyTutorials::battery),
                new Tutorial("combustion_generator", TutorialTopic.ENERGY,
                        "Burning fuel for power", "Du feu au courant",
                        new Stage(5)
                                .put(2, 1, 1, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.NORTH)
                                .put(2, 2, 1, Blocks.HOPPER)
                                .put(2, 1, 2, ModBlocks.COPPER_CABLE.get())
                                .put(2, 1, 3, ModBlocks.COPPER_CABLE.get())
                                .put(1, 1, 3, ModBlocks.COPPER_CABLE.get())
                                .put(0, 1, 3, ModBlocks.ARC_FURNACE.get(), Direction.WEST),
                        List.of(ModBlocks.COMBUSTION_GENERATOR), EnergyTutorials::generator),
                new Tutorial("contactor", TutorialTopic.ENERGY,
                        "Switching power", "Commander la puissance",
                        line(ModBlocks.COPPER_CABLE.get(), ModBlocks.COMBUSTION_GENERATOR.get())
                                .put(LINE_X, 1, 3, ModBlocks.CONTACTOR.get(), Direction.NORTH)
                                .put(LINE_X - 1, 1, 3, Blocks.REDSTONE_WIRE)
                                .put(LINE_X - 2, 1, 3, Blocks.LEVER.defaultBlockState()
                                        .setValue(LeverBlock.FACE, AttachFace.FLOOR))
                                .put(LINE_X, 1, 6, ModBlocks.LAMP.get()),
                        List.of(ModBlocks.CONTACTOR), EnergyTutorials::contactor),
                new Tutorial("fe_to_grid_converter", TutorialTopic.ENERGY,
                        "Using energy from other mods", "Utiliser l'énergie des autres mods",
                        new Stage(5)
                                .put(3, 1, 0, Blocks.REDSTONE_BLOCK)
                                .put(3, 1, 1, ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.SOUTH)
                                .fill(3, 1, 2, 3, 1, 3, ModBlocks.COPPER_CABLE.get())
                                .put(3, 1, 4, ModBlocks.LAMP.get()),
                        List.of(ModBlocks.FE_TO_GRID_CONVERTER), EnergyTutorials::fromOtherMods),
                new Tutorial("grid_to_fe_converter", TutorialTopic.ENERGY,
                        "Powering other mods", "Alimenter les autres mods",
                        new Stage(5)
                                .put(3, 1, 0, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.NORTH)
                                .fill(3, 1, 1, 3, 1, 2, ModBlocks.COPPER_CABLE.get())
                                .put(3, 1, 3, ModBlocks.GRID_TO_FE_CONVERTER.get(), Direction.SOUTH)
                                .put(3, 1, 4, Blocks.REDSTONE_BLOCK),
                        List.of(ModBlocks.GRID_TO_FE_CONVERTER), EnergyTutorials::toOtherMods));
    }

    /** Source en z = 0, câble jusqu'à z = 6 ; la charge remplace le dernier câble, ou se place à côté. */
    private static Stage line(Block cable, Block source) {
        return new Stage(LINE_SIZE)
                .put(LINE_X, 1, 0, source, Direction.NORTH)
                .fill(LINE_X, 1, 1, LINE_X, 1, 6, cable);
    }

    private static void dynamo(Director d) {
        BlockPos dynamo = d.at(3, 1, 0);
        BlockPos cable = d.at(3, 1, 3);
        BlockPos lamp = d.at(3, 1, 4);
        d.reveal(Direction.UP, dynamo);
        d.say(d.face(dynamo, Direction.WEST),
                "The dynamo's power outlet is at the back, opposite the crank.",
                "La prise de la dynamo est à l'arrière, à l'opposé de la manivelle.");
        d.lay(d.at(3, 1, 1), cable);
        d.reveal(Direction.UP, lamp);
        d.click(d.top(dynamo), Pointing.DOWN, null);
        Shown glow = d.shine(lamp, 0.8);
        Shown current = d.current(Wire.COPPER, 2, dynamo, lamp);
        d.say(d.top(dynamo),
                "Each click turns the crank for 10 s. While it turns, the dynamo gives 12 V.",
                "Chaque clic fait tourner la manivelle 10 s. Tant qu'elle tourne, la dynamo donne 12 V.");
        d.click(d.top(cable), Pointing.DOWN, ModItems.MULTIMETER);
        d.pause(20);
        Shown meter = d.meter(d.top(cable), Pointing.DOWN,
                Reading.volts(11.2), Reading.amps(0.777), Reading.watts(8.70));
        d.say(d.face(cable, Direction.WEST),
                "The multimeter reads the voltage, the current and the power on any cable or machine.",
                "Le multimètre lit la tension, le courant et la puissance sur un câble ou une machine.");
        d.stop(meter);
        d.dim(lamp, glow);
        d.stop(current);
        d.tip(d.top(dynamo),
                "The crank has stopped: click again, or build a combustion generator.",
                "La manivelle s'est arrêtée : cliquez à nouveau, ou fabriquez un générateur à combustion.");
    }

    /** E = 12 V, R_int = 1 Ω, lampes de 14,4 Ω : U = E·R/(R + R_int). */
    private static void voltageDrop(Director d) {
        BlockPos dynamo = d.at(3, 1, 0);
        BlockPos first = d.at(3, 1, 4);
        BlockPos second = d.at(2, 1, 3);
        BlockPos third = d.at(4, 1, 2);
        d.reveal(Direction.UP, dynamo);
        d.lay(d.at(3, 1, 1), d.at(3, 1, 3));
        d.reveal(Direction.UP, first);
        Shown current = d.current(Wire.COPPER, 1.5, dynamo, first);
        Shown glow = d.shine(first, 0.8);
        Shown meter = d.meter(d.top(d.at(3, 1, 1)), Pointing.DOWN, Reading.volts(11.2), Reading.amps(0.777));
        d.say(d.top(first),
                "One 12 V, 10 W lamp: the dynamo keeps 11.2 V.",
                "Une lampe de 12 V et 10 W : la dynamo garde 11,2 V.");
        d.reveal(Direction.UP, second);
        d.stop(current);
        d.stop(glow);
        current = d.current(Wire.COPPER, 2.4, dynamo, first);
        glow = d.shine(first, 0.65);
        Shown secondGlow = d.shine(second, 0.65);
        d.update(meter, Reading.volts(10.5), Reading.amps(1.46));
        d.pause(30);
        d.reveal(Direction.UP, third);
        d.stop(current);
        d.stop(glow);
        d.stop(secondGlow);
        d.current(Wire.COPPER, 3.4, dynamo, first);
        d.shine(first, 0.5);
        d.shine(second, 0.5);
        d.shine(third, 0.5);
        d.update(meter, Reading.volts(9.93), Reading.amps(2.07));
        d.say(d.top(d.at(3, 1, 1)),
                "With three lamps the current rises, and the voltage falls: 9.93 V.",
                "Avec trois lampes, le courant monte et la tension baisse : 9,93 V.");
        d.say(d.top(dynamo),
                "Every source has an internal resistance R. Its voltage is U = E − R × I, here 12 − 1 × 2.07.",
                "Toute source a une résistance interne R. Sa tension vaut U = E − R × I, ici 12 − 1 × 2,07.");
        d.warn(d.top(first),
                "Below half of its rated power, a lamp goes out: a sixth lamp would turn them all off.",
                "Sous la moitié de sa puissance nominale, une lampe s'éteint : une sixième les éteindrait toutes.");
    }

    /** Ligne de 50 blocs sous 24 V et 10 A : 50 × 11,2 mΩ × 10 A = 5,6 V ; en 6 mm², 1,4 V. */
    private static void cableLosses(Director d) {
        d.ponder().setSceneOffsetY(METER_ROOM);
        BlockPos source = d.at(LINE_X, 1, 0);
        BlockPos start = d.at(LINE_X, 1, 1);
        BlockPos end = d.at(LINE_X, 1, 5);
        BlockPos corner = d.at(LINE_X, 1, 6);
        BlockPos machine = d.at(LINE_X - 1, 1, 6);
        d.reveal(Direction.UP, source);
        d.lay(start, corner);
        d.reveal(Direction.UP, machine);
        d.light(source, true);
        d.light(machine, true);
        Shown current = d.current(Wire.COPPER, 3, source, corner, machine);
        d.meter(d.top(start), Pointing.DOWN, Reading.volts(24.0), Reading.amps(10));
        Shown meter = d.meter(d.top(end), Pointing.DOWN, Reading.volts(18.4), Reading.amps(10));
        d.say(d.face(d.at(LINE_X, 1, 3), Direction.WEST),
                "Each block of copper cable is a resistance of 11.2 mΩ. Picture 50 blocks at 10 A: 5.6 V are lost.",
                "Chaque bloc de câble de cuivre résiste : 11,2 mΩ. Imaginez 50 blocs sous 10 A : on perd 5,6 V.");
        d.say(d.face(d.at(LINE_X, 1, 3), Direction.WEST),
                "Those losses become heat: P = R × I², here 56 W wasted.",
                "Ces pertes deviennent de la chaleur : P = R × I², ici 56 W gaspillés.");
        d.stop(current);
        for (BlockPos block : Director.line(start, corner)) {
            // Dans une scène, un câble remplacé ne se raccorde pas seul : le dernier tourne vers la machine.
            d.set(block, ModBlocks.POWER_CABLE.get().defaultBlockState().setValue(PipeBlock.NORTH, true)
                    .setValue(block.equals(corner) ? PipeBlock.WEST : PipeBlock.SOUTH, true), true);
            d.pause(4);
        }
        d.current(Wire.POWER, 3, source, corner, machine);
        d.update(meter, Reading.volts(22.6), Reading.amps(10));
        d.tip(d.face(d.at(LINE_X, 1, 3), Direction.WEST),
                "Power cable is four times thicker, so it loses four times less: 1.4 V.",
                "Le câble de puissance est quatre fois plus gros : il perd quatre fois moins, 1,4 V.");
        d.tip(d.top(source),
                "Better still, double the voltage: half the current for the same power, a quarter of the losses.",
                "Mieux encore, doublez la tension : deux fois moins de courant, quatre fois moins de pertes.");
    }

    private static void cableMelting(Director d) {
        BlockPos source = d.at(LINE_X, 1, 0);
        BlockPos weak = d.at(LINE_X, 1, 3);
        BlockPos corner = d.at(LINE_X, 1, 6);
        BlockPos machine = d.at(LINE_X - 1, 1, 6);
        d.reveal(Direction.UP, source);
        d.lay(d.at(LINE_X, 1, 1), corner);
        List<BlockPos> machines = List.of(machine, d.at(LINE_X - 1, 1, 5), d.at(LINE_X + 1, 1, 6));
        for (BlockPos load : machines) {
            d.reveal(Direction.UP, load);
            d.light(load, true);
        }
        d.light(source, true);
        Shown current = d.current(Wire.COPPER, 6, source, corner, machine);
        Shown meter = d.meter(d.top(d.at(LINE_X, 1, 1)), Pointing.DOWN, Reading.amps(32));
        d.sayDuring(PonderPalette.WHITE, d.face(weak, Direction.WEST),
                "These machines draw 32 A through a cable made for 16 A. Beyond 27 A, it ends up melting.",
                "Ces machines tirent 32 A dans un câble prévu pour 16 A. Au-delà de 27 A, il finit par fondre.",
                () -> d.smoke(weak, ParticleTypes.SMOKE, 90));
        d.smoke(weak, ParticleTypes.LARGE_SMOKE, 20);
        d.pause(20);
        d.ponder().world().destroyBlock(weak);
        d.change(d.at(LINE_X, 1, 2), state -> state.setValue(PipeBlock.SOUTH, false));
        d.change(d.at(LINE_X, 1, 4), state -> state.setValue(PipeBlock.NORTH, false));
        d.stop(current);
        machines.forEach(load -> d.light(load, false));
        d.update(meter, Reading.amps(0));
        d.warn(d.center(weak),
                "At 32 A it melts after 83 s, and the line is cut.",
                "À 32 A, il fond au bout de 83 s, et la ligne est coupée.");
        d.tip(d.face(weak, Direction.WEST),
                "Use power cable (40 A), raise the voltage, or protect the line with a circuit breaker.",
                "Prenez du câble de puissance (40 A), montez en tension, ou protégez la ligne par un disjoncteur.");
    }

    private static void breaker(Director d) {
        BlockPos source = d.at(LINE_X, 1, 0);
        BlockPos breaker = d.at(LINE_X, 1, 3);
        BlockPos corner = d.at(LINE_X, 1, 6);
        BlockPos machine = d.at(LINE_X - 1, 1, 6);
        d.reveal(Direction.UP, source);
        d.lay(d.at(LINE_X, 1, 1), d.at(LINE_X, 1, 2));
        d.reveal(Direction.UP, breaker);
        d.lay(d.at(LINE_X, 1, 4), corner);
        d.reveal(Direction.UP, machine);
        d.light(source, true);
        d.light(machine, true);
        Shown current = d.current(Wire.COPPER, 3, source, corner, machine);
        d.say(d.top(breaker),
                "The breaker goes in series: the current enters at the front and leaves at the back, or the reverse.",
                "Le disjoncteur se met en série : le courant entre par l'avant et sort par l'arrière, ou l'inverse.");
        d.sneakClick(d.top(breaker), Pointing.DOWN);
        d.say(d.top(breaker),
                "Sneak and click with an empty hand to choose its rating: 6, 10, 16 or 32 A.",
                "Accroupi et main vide, cliquez pour choisir son calibre : 6, 10, 16 ou 32 A.");
        d.tip(d.face(d.at(LINE_X, 1, 2), Direction.WEST),
                "Choose 16 A at most on copper cable. Power cable takes 40 A: every rating suits it.",
                "Choisissez 16 A au plus sur du câble de cuivre. Le câble de puissance (40 A) accepte tous les calibres.");
        d.stop(current);
        current = d.current(Wire.COPPER, 8, source, corner, machine);
        d.pause(25);
        d.stop(current);
        d.change(breaker, state -> state.setValue(CircuitBreakerBlock.CLOSED, false));
        d.light(machine, false);
        d.warn(d.top(breaker),
                "Overload: it trips after a while. On a short circuit, it trips at once.",
                "Surcharge : il déclenche au bout d'un moment. Sur un court-circuit, il coupe tout de suite.");
        d.click(d.top(breaker), Pointing.DOWN, null);
        d.change(breaker, state -> state.setValue(CircuitBreakerBlock.CLOSED, true));
        d.light(machine, true);
        d.current(Wire.COPPER, 3, source, corner, machine);
        d.say(d.top(breaker),
                "Remove the fault, let it cool down, then click to switch it back on.",
                "Supprimez le défaut, laissez-le refroidir, puis cliquez pour le réarmer.");
    }

    private static void battery(Director d) {
        BlockPos source = d.at(LINE_X, 1, 0);
        BlockPos battery = d.at(LINE_X - 1, 1, 3);
        BlockPos tap = d.at(LINE_X, 1, 3);
        BlockPos lamp = d.at(LINE_X, 1, 6);
        d.reveal(Direction.UP, source);
        d.lay(d.at(LINE_X, 1, 1), d.at(LINE_X, 1, 5));
        d.reveal(Direction.UP, lamp);
        d.reveal(Direction.UP, battery);
        d.say(d.top(battery),
                "The accumulator's outlet is at the back. It connects anywhere on the line.",
                "La prise de l'accumulateur est à l'arrière. Il se branche n'importe où sur la ligne.");
        d.click(d.top(battery), Pointing.DOWN, null);
        d.say(d.top(battery),
                "Click to match the grid's voltage: 12, 24 or 48 V.",
                "Cliquez pour l'accorder à la tension du réseau : 12, 24 ou 48 V.");
        d.light(source, true);
        Shown glow = d.shine(lamp, 0.85);
        Shown toLamp = d.current(Wire.COPPER, 2, source, lamp);
        Shown toBattery = d.current(Wire.COPPER, 3, tap, battery);
        d.sayDuring(PonderPalette.WHITE, d.top(battery),
                "While the source holds its voltage, the accumulator charges. The gauge shows its level.",
                "Tant que la source tient sa tension, l'accumulateur se charge. La jauge montre son niveau.",
                () -> {
                    for (int level = 1; level <= 4; level++) {
                        d.pause(20);
                        int gauge = level;
                        d.change(battery, state -> state.setValue(LeadAccumulatorBlock.CHARGE, gauge));
                    }
                });
        d.light(source, false);
        d.stop(toLamp);
        d.stop(toBattery);
        d.current(Wire.COPPER, 2, battery, tap, lamp);
        d.sayDuring(PonderPalette.GREEN, d.top(source),
                "The generator is out of fuel: the accumulator takes over by itself.",
                "Le générateur n'a plus de combustible : l'accumulateur prend le relais tout seul.",
                () -> {
                    d.pause(50);
                    d.change(battery, state -> state.setValue(LeadAccumulatorBlock.CHARGE, 3));
                });
        d.tip(d.top(battery),
                "Full, it holds as much energy as 20 coal, and keeps it when you break it.",
                "Plein, il contient l'énergie de 20 charbons, et la garde quand on le casse.");
        d.dim(lamp, glow);
    }

    private static void generator(Director d) {
        BlockPos generator = d.at(2, 1, 1);
        BlockPos hopper = d.at(2, 2, 1);
        BlockPos corner = d.at(2, 1, 3);
        BlockPos machine = d.at(0, 1, 3);
        d.reveal(Direction.UP, generator);
        d.click(d.top(generator), Pointing.DOWN, null);
        d.insert(Items.COAL, generator);
        d.light(generator, true);
        d.say(d.face(generator, Direction.WEST),
                "Click to open the firebox. It burns anything a furnace burns.",
                "Cliquez pour ouvrir le foyer. Il brûle tout ce que brûle un four.");
        d.lay(d.at(2, 1, 2), corner);
        d.lay(d.at(1, 1, 3), d.at(1, 1, 3));
        d.reveal(Direction.UP, machine);
        d.light(machine, true);
        Shown current = d.current(Wire.COPPER, 3, generator, corner, machine);
        d.smoke(generator, ParticleTypes.SMOKE, 300);
        d.say(d.face(d.at(2, 1, 2), Direction.UP),
                "The outlet is at the back. One coal gives %s kJ: %s s at full power, %s W.",
                "La prise est à l'arrière. Un charbon donne %s kJ : %s s à pleine puissance, %s W.",
                COAL_KJ, COAL_KJ * 1000 / GENERATOR_MAX_W, GENERATOR_MAX_W);
        d.sneakClick(d.top(generator), Pointing.DOWN);
        d.say(d.top(generator),
                "Sneak and click with an empty hand to choose the voltage: 12, 24 or 48 V.",
                "Accroupi et main vide, cliquez pour choisir la tension : 12, 24 ou 48 V.");
        d.warn(d.top(machine),
                "Set the voltage your machines expect. Beyond 800 W in total, it collapses.",
                "Réglez la tension attendue par vos machines. Au-delà de 800 W au total, elle s'effondre.");
        d.reveal(Direction.UP, hopper);
        d.item(new ItemStack(Items.COAL),
                d.top(hopper).add(0, 1.2, 0), d.center(hopper), 20);
        d.tip(d.top(hopper),
                "A hopper on top keeps it fed.",
                "Un entonnoir posé dessus l'alimente en continu.");
        d.stop(current);
    }

    private static void contactor(Director d) {
        d.ponder().setSceneOffsetY(METER_ROOM);
        BlockPos source = d.at(LINE_X, 1, 0);
        BlockPos contactor = d.at(LINE_X, 1, 3);
        BlockPos wire = d.at(LINE_X - 1, 1, 3);
        BlockPos lever = d.at(LINE_X - 2, 1, 3);
        BlockPos lamp = d.at(LINE_X, 1, 6);
        d.reveal(Direction.UP, source);
        d.lay(d.at(LINE_X, 1, 1), d.at(LINE_X, 1, 2));
        d.reveal(Direction.UP, contactor);
        d.lay(d.at(LINE_X, 1, 4), d.at(LINE_X, 1, 5));
        d.reveal(Direction.UP, lamp);
        d.light(source, true);
        Shown waiting = d.meter(d.top(d.at(LINE_X, 1, 5)), Pointing.DOWN, Reading.volts(0));
        d.say(d.top(contactor),
                "The contactor is a switch for power cables. Without a signal, the line is cut.",
                "Le contacteur est un interrupteur pour les câbles. Sans signal, la ligne est coupée.");
        d.reveal(Direction.UP, wire, lever);
        d.click(d.top(lever), Pointing.DOWN, null);
        d.ponder().world().toggleRedstonePower(d.ponder().getScene().getSceneBuildingUtil().select()
                .fromTo(lever, wire));
        d.ponder().effects().indicateRedstone(lever);
        d.pause(3);
        d.change(contactor, state -> state.setValue(ContactorBlock.CLOSED, true));
        d.update(waiting, Reading.volts(12));
        Shown current = d.current(Wire.COPPER, 2, source, lamp);
        Shown glow = d.shine(lamp, 0.85);
        d.say(d.top(contactor),
                "A redstone signal closes it: the current flows from front to back, or the reverse.",
                "Un signal de redstone le ferme : le courant passe de l'avant à l'arrière, ou l'inverse.");
        d.tip(d.top(lever),
                "A button, a sensor or one of your circuit boards can drive it too.",
                "Un bouton, un capteur ou l'une de vos cartes électroniques peut aussi le commander.");
        d.stop(current);
        d.dim(lamp, glow);
    }

    private static void fromOtherMods(Director d) {
        BlockPos other = d.at(3, 1, 0);
        BlockPos converter = d.at(3, 1, 1);
        BlockPos lamp = d.at(3, 1, 4);
        d.reveal(Direction.UP, converter);
        d.reveal(Direction.UP, other);
        d.say(d.top(other),
                "This block stands for a generator from another mod. It feeds the back of the converter, in FE.",
                "Ce bloc représente le générateur d'un autre mod. Il alimente l'arrière du convertisseur, en FE.");
        d.lay(d.at(3, 1, 2), d.at(3, 1, 3));
        d.reveal(Direction.UP, lamp);
        d.current(Wire.COPPER, 2, converter, lamp);
        Shown glow = d.shine(lamp, 0.85);
        d.say(d.face(converter, Direction.WEST),
                "The voltage comes out at the front: 1 FE is 1 joule, so 1 FE per tick is 20 W.",
                "La tension sort par l'avant : 1 FE vaut 1 joule, donc 1 FE par tick donne 20 W.");
        d.click(d.top(converter), Pointing.DOWN, null);
        d.say(d.top(converter),
                "Click to choose the voltage: 6, 12, 24 or 48 V, up to 1000 W.",
                "Cliquez pour choisir la tension : 6, 12, 24 ou 48 V, et 1000 W au plus.");
        d.warn(d.top(converter),
                "Each conversion loses 5 %%: going back and forth never creates energy.",
                "Chaque conversion perd 5 %% : faire l'aller-retour ne crée jamais d'énergie.");
        d.dim(lamp, glow);
    }

    private static void toOtherMods(Director d) {
        BlockPos source = d.at(3, 1, 0);
        BlockPos converter = d.at(3, 1, 3);
        BlockPos other = d.at(3, 1, 4);
        d.reveal(Direction.UP, source);
        d.lay(d.at(3, 1, 1), d.at(3, 1, 2));
        d.reveal(Direction.UP, converter);
        d.light(source, true);
        d.current(Wire.COPPER, 3, source, converter);
        d.say(d.top(converter),
                "The grid feeds the back of the converter: 12 V, 120 W.",
                "Le réseau alimente l'arrière du convertisseur : 12 V, 120 W.");
        d.reveal(Direction.UP, other);
        d.ponder().effects().indicateSuccess(other);
        d.say(d.top(other),
                "In front, it gives FE to the other mod's block: 5.7 FE per tick.",
                "Devant, il donne des FE au bloc de l'autre mod : 5,7 FE par tick.");
        d.tip(d.top(converter),
                "It holds 10 000 FE. Once full, it disconnects and stops drawing power.",
                "Il garde 10 000 FE. Une fois plein, il se débranche et ne consomme plus rien.");
    }
}
