package eu.teovidal.siliciumcraft.client.tutorial;

import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.HoistTrip;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import java.util.List;
import java.util.function.Consumer;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Tutoriels des machines à lots de wafers et du rail de plafond. Comme les lignes, elles vont de l'est à l'ouest. */
final class LotTutorials {

    private static final int SIZE = 7;
    private static final int ENTRY_X = 4;
    private static final int ROW_Z = 2;

    // Usine : trois machines côte à côte, sous un rail droit qui part de la station, à l'ouest.
    private static final int FAB_SIZE = 9;
    private static final int FAB_Z = 2;
    private static final int PHOTO_X = 8;
    private static final int PROCESS_X = 5;
    private static final int PROBER_X = 2;
    private static final int RAIL_Y = 4;
    private static final int RAIL_END_X = 7;

    private static final int WORK_TICKS = 80;
    private static final double TICKS_PER_SECOND = 20;

    private LotTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("wafer_fab", TutorialTopic.SILICON,
                        "Making chips by the lot", "Fabriquer des puces par lots", fab(),
                        List.of(ModBlocks.CEILING_RAIL, ModBlocks.HOIST_DOCK), LotTutorials::waferFab),
                machine(AssemblyKind.POD_LOADER, "Filling a wafer pod", "Remplir une boîte de wafers",
                        LotTutorials::loader),
                machine(AssemblyKind.PHOTO_CELL, "Exposing a whole lot", "Insoler un lot entier",
                        LotTutorials::photoCell),
                machine(AssemblyKind.PROCESS_CELL, "Etching and doping a whole lot", "Graver et doper un lot entier",
                        LotTutorials::processCell),
                machine(AssemblyKind.WAFER_PROBER, "Testing and packaging a lot", "Tester un lot et mettre en boîtier",
                        LotTutorials::prober));
    }

    // ---- Décors ----------------------------------------------------------------------------------

    private static Tutorial machine(AssemblyKind kind, String english, String french, Consumer<Director> script) {
        Stage stage = new Stage(SIZE)
                .fill(ENTRY_X, 1, ROW_Z + 1, ENTRY_X, 1, ROW_Z + 2, ModBlocks.COPPER_CABLE.get())
                .put(ENTRY_X, 1, ROW_Z + 3, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH);
        return new Tutorial(kind.getSerializedName(), TutorialTopic.SILICON, english, french,
                AssemblyTutorials.put(stage, kind, ENTRY_X, 1, ROW_Z), List.of(ModBlocks.assemblyOf(kind)), script);
    }

    private static Stage fab() {
        Stage stage = new Stage(FAB_SIZE);
        AssemblyTutorials.put(stage, AssemblyKind.PHOTO_CELL, PHOTO_X, 1, FAB_Z);
        AssemblyTutorials.put(stage, AssemblyKind.PROCESS_CELL, PROCESS_X, 1, FAB_Z);
        AssemblyTutorials.put(stage, AssemblyKind.WAFER_PROBER, PROBER_X, 1, FAB_Z);
        return stage.fill(1, RAIL_Y, FAB_Z, RAIL_END_X, RAIL_Y, FAB_Z, ModBlocks.CEILING_RAIL.get())
                .put(0, RAIL_Y, FAB_Z, ModBlocks.HOIST_DOCK.get(), Direction.EAST);
    }

    /** @return une boîte pleine ; à l'écran, toutes se ressemblent */
    private static ItemStack lot() {
        ItemStack pod = WaferPodItem.empty();
        WaferPodItem.fill(pod, new PodContent(WaferState.blank(ChipYield.NEW_WAFER_DEFECTS), PodContent.CAPACITY));
        return pod;
    }

    // ---- Gestes ----------------------------------------------------------------------------------

    /** La machine arrive, dit à quoi elle sert, puis se branche. @return sa première case */
    private static BlockPos open(Director d, AssemblyKind kind, String english, String french) {
        BlockPos entry = d.at(ENTRY_X, 1, ROW_Z);
        BlockPos generator = d.at(ENTRY_X, 1, ROW_Z + 3);
        d.reveal(Direction.UP, AssemblyTutorials.cells(d, kind, ENTRY_X, 1, ROW_Z));
        d.say(d.top(entry), english, french);
        d.reveal(Direction.UP, generator);
        d.lay(d.at(ENTRY_X, 1, ROW_Z + 2), d.at(ENTRY_X, 1, ROW_Z + 1));
        d.light(generator, true);
        d.say(d.face(d.at(ENTRY_X, 1, ROW_Z + 1), Direction.EAST),
                "Power plug behind the first cell: %s\u00a0V, %s\u00a0W.",
                "Prise derrière la première case : %s\u00a0V, %s\u00a0W.",
                (int) kind.nominalV(), (int) kind.nominalW());
        return entry;
    }

    /** Un lot est posé sur un port, travaillé, puis attend sur l'autre. */
    private static void work(Director d, AssemblyKind kind, BlockPos entry, ItemStack before, ItemStack after) {
        d.port(entry, AssemblyKind.PANEL_SLOT, ItemStack.EMPTY);
        d.process(before, WORK_TICKS, AssemblyTutorials.cells(d, kind, entry));
        d.port(entry, kind.outputSlot(), after);
    }

    private static void powered(Director d, AssemblyKind kind, BlockPos entry, ItemStack before, ItemStack after) {
        Shown current = d.current(Wire.COPPER, 3, d.at(ENTRY_X, 1, ROW_Z + 3), entry);
        work(d, kind, entry, before, after);
        d.stop(current);
    }

    /** Le chariot prend ou pose une boîte sur le port d'une machine ; la scène attend la fin du trajet. */
    private static void hoist(Director d, int fromX, int toX, BlockPos machine, int slot, boolean taking) {
        BlockPos dock = d.at(0, RAIL_Y, FAB_Z);
        double dropM = RAIL_Y - 2 - HoistDockBlockEntity.HANGING_DEPTH; // les ports sont à y = 2
        HoistTrip trip = d.hoist(dock, Director.line(d.at(fromX, RAIL_Y, FAB_Z), d.at(toX, RAIL_Y, FAB_Z)), dropM,
                taking ? lot() : ItemStack.EMPTY);
        int gripTicks = (int) Math.ceil(trip.gripS() * TICKS_PER_SECOND);
        d.pause(gripTicks);
        d.port(machine, slot, taking ? ItemStack.EMPTY : lot());
        d.pause((int) Math.ceil(trip.durationS() * TICKS_PER_SECOND) - gripTicks);
    }

    // ---- Scénarios -------------------------------------------------------------------------------

    private static void waferFab(Director d) {
        BlockPos photo = d.at(PHOTO_X, 1, FAB_Z);
        BlockPos process = d.at(PROCESS_X, 1, FAB_Z);
        BlockPos prober = d.at(PROBER_X, 1, FAB_Z);
        BlockPos dock = d.at(0, RAIL_Y, FAB_Z);
        d.reveal(Direction.UP, AssemblyTutorials.cells(d, AssemblyKind.PHOTO_CELL, photo));
        d.reveal(Direction.UP, AssemblyTutorials.cells(d, AssemblyKind.PROCESS_CELL, process));
        d.reveal(Direction.UP, AssemblyTutorials.cells(d, AssemblyKind.WAFER_PROBER, prober));
        d.say(d.top(photo.west()),
                "A chip is made layer by layer. Each one goes through the lithography cell, then the process cell.",
                "Une puce se fait couche par couche. Chacune passe par la lithographie, puis par l'îlot de procédés.");
        d.lay(d.at(1, RAIL_Y, FAB_Z), d.at(RAIL_END_X, RAIL_Y, FAB_Z));
        d.say(d.top(d.at(4, RAIL_Y, FAB_Z)),
                "Hang a rail 2 to 6 blocks above the machines, over their ports. It bends and branches by itself.",
                "Suspendez un rail 2 à 6 blocs au-dessus des machines, sur leurs ports. Il tourne et bifurque seul.");
        d.reveal(Direction.DOWN, dock);
        d.say(d.top(dock),
                "The dock goes at one end, its front to the rail. Power plug behind: %s\u00a0V, %s\u00a0W.",
                "La station se pose au bout, l'avant contre le rail. Prise derrière : %s\u00a0V, %s\u00a0W.",
                (int) HoistDockBlockEntity.NOMINAL_V, (int) HoistDockBlockEntity.NOMINAL_W);
        d.light(dock, true);
        work(d, AssemblyKind.PHOTO_CELL, photo, lot(), lot());
        d.sayDuring(PonderPalette.WHITE, d.top(d.at(6, RAIL_Y, FAB_Z)),
                "The hoist finds its way alone: it takes the most urgent pod to the machine that needs it.",
                "Le chariot trouve seul son chemin : il porte la boîte la plus urgente à la machine qui l'attend.",
                () -> hoist(d, 0, 6, photo, AssemblyKind.PHOTO_CELL.outputSlot(), true));
        hoist(d, 6, 4, process, AssemblyKind.PANEL_SLOT, false);
        work(d, AssemblyKind.PROCESS_CELL, process, lot(), lot());
        d.sayDuring(PonderPalette.WHITE, d.top(process.west(2)),
                "One layer done. The lot goes back to the lithography cell: %s to %s times, by the finesse.",
                "Une couche de faite. Le lot retourne à la lithographie : %s à %s fois, selon la finesse.",
                () -> hoist(d, 4, 3, process, AssemblyKind.PROCESS_CELL.outputSlot(), true),
                Lithography.T1.steps().size(), Lithography.T3.steps().size());
        d.sayDuring(PonderPalette.WHITE, d.top(prober.west()),
                "After the last layer, it goes to the lot tester, which sorts and packages the chips.",
                "Après la dernière couche, il va au testeur de lots, qui trie les puces et les met en boîtier.",
                () -> hoist(d, 3, 1, prober, AssemblyKind.PANEL_SLOT, false));
        work(d, AssemblyKind.WAFER_PROBER, prober, lot(), WaferPodItem.empty());
        d.say(d.top(dock),
                "One hoist per rail. In Remote, a supervision station runs it: order wafers by giving it masks.",
                "Un seul chariot par rail. En Distance, un poste de supervision le conduit : donnez-lui des masques.");
        d.tip(d.top(d.at(4, RAIL_Y, FAB_Z)),
                "A chest under the rail is a stock: the hoist takes lots from it, and stores empty pods in it.",
                "Un coffre sous le rail sert de réserve : le chariot y prend des lots et y range les boîtes vides.");
    }

    private static void loader(Director d) {
        BlockPos entry = open(d, AssemblyKind.POD_LOADER,
                "The lot loader packs up to %s identical wafers into a closed pod.".formatted(PodContent.CAPACITY),
                "Le chargeur range jusqu'à %s wafers identiques dans une boîte fermée.".formatted(PodContent.CAPACITY));
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "Give it wafers and empty pods, by hand, with a hopper or an arm.",
                "Donnez-lui des wafers et des boîtes vides, à la main, par un entonnoir ou un bras.",
                () -> d.insert(ModItems.WAFER, entry));
        powered(d, AssemblyKind.POD_LOADER, entry, WaferPodItem.empty(), lot());
        d.say(d.top(entry.west()),
                "The full pod waits on the port. Right-click with a pod in hand to empty it.",
                "La boîte pleine attend sur le port. Un clic droit, boîte en main, la vide.");
        d.say(d.top(entry),
                "Cycle packs what is there. In Remote, it waits for a full lot: a layer takes as long for one wafer.",
                "Cycle range ce qu'il y a. En Distance, il attend un lot complet : une couche dure autant pour un "
                        + "wafer.");
        d.tip(d.top(entry),
                "Closed pods protect wafers from dust: every lot machine works one ISO class better than its room.",
                "La boîte protège de la poussière : une machine à lots gagne une classe ISO sur celle de la pièce.");
    }

    private static void photoCell(Director d) {
        BlockPos entry = open(d, AssemblyKind.PHOTO_CELL,
                "The lithography cell spreads the resist and exposes a whole lot through your masks.",
                "La cellule de lithographie étale la résine et insole un lot entier à travers vos masques.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "Put a lithography machine inside: aligner, stepper or scanner. It sets the finesse.",
                "Mettez-y une machine de lithographie : aligneur, photorépéteur ou scanner. Elle donne la finesse.",
                () -> d.insert(ModItems.CONTACT_ALIGNER, entry));
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "Then up to four sets of masks, which are kept, and photoresist: one for four wafers.",
                "Puis jusqu'à quatre jeux de masques, qui sont gardés, et de la résine : une pour quatre wafers.",
                () -> d.insert(ModItems.PHOTORESIST, entry));
        d.port(entry, AssemblyKind.PANEL_SLOT, lot());
        d.say(d.top(entry.west()),
                "Lots come in on the middle port and leave from the last one.",
                "Les lots arrivent sur le port du milieu et repartent du dernier.");
        powered(d, AssemblyKind.PHOTO_CELL, entry, lot(), lot());
        d.tip(d.top(entry.west(2)),
                "A started lot keeps its masks. The next stop is the process cell, by hand, arm or hoist.",
                "Un lot entamé garde ses masques. La suite est l'îlot de procédés : à la main, par bras ou chariot.");
    }

    private static void processCell(Director d) {
        BlockPos entry = open(d, AssemblyKind.PROCESS_CELL,
                "The process cell etches, dopes or metallizes an exposed lot: it finishes one layer.",
                "L'îlot de procédés grave, dope ou métallise un lot insolé : il finit une couche.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "Keep all four materials inside: process gas, N dopant, P dopant and copper wire.",
                "Gardez-y les quatre matières : gaz, dopant N, dopant P et fil de cuivre.",
                () -> d.insert(ModItems.PROCESS_GAS, entry));
        d.port(entry, AssemblyKind.PANEL_SLOT, lot());
        powered(d, AssemblyKind.PROCESS_CELL, entry, lot(), lot());
        d.say(d.top(entry.west()),
                "A layer takes 25 s for one wafer or for 25, and uses one material for four wafers.",
                "Une couche dure 25 s pour un wafer comme pour 25, et use une matière pour quatre wafers.");
        d.tip(d.top(entry.west(2)),
                "The lot then goes back to the lithography cell for its next layer, until the last one.",
                "Le lot retourne ensuite à la lithographie pour sa prochaine couche, jusqu'à la dernière.");
    }

    private static void prober(Director d) {
        BlockPos entry = open(d, AssemblyKind.WAFER_PROBER,
                "The lot tester tries every chip of a finished lot, cuts the wafers and packages the good ones.",
                "Le testeur essaie chaque puce d'un lot fini, découpe les wafers et met les bonnes en boîtier.");
        d.sayDuring(PonderPalette.WHITE, d.top(entry),
                "Put in the plans of your chips, which are kept, and DIP or QFP packages.",
                "Mettez-y les plans de vos puces, qui sont gardés, et des boîtiers DIP ou QFP.",
                () -> d.insert(ModItems.LOGIC_PLAN, entry));
        d.port(entry, AssemblyKind.PANEL_SLOT, lot());
        powered(d, AssemblyKind.WAFER_PROBER, entry, lot(), WaferPodItem.empty());
        d.say(d.top(entry.west()),
                "The empty pod stays on the port: take it back to the lot loader.",
                "La boîte vide reste sur le port : rapportez-la au chargeur de lots.");
        d.tip(d.top(entry),
                "The chips leave from the end of the machine, into a chest or onto a conveyor.",
                "Les puces sortent au bout de la machine, dans un coffre ou sur un convoyeur.");
    }
}
