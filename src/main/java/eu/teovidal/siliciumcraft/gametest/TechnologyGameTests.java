package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.PcbBlock;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.progression.BenchService;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardSound;
import eu.teovidal.siliciumcraft.sim.board.BoardSupply;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.Pin;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Cartes à relais, à tubes et audio posées dans le monde. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class TechnologyGameTests {

    private static final BlockPos BOARD = new BlockPos(5, 1, 3);
    private static final BlockPos LEFT = BOARD.south();

    private TechnologyGameTests() {
    }

    /** A charge 1 mF à travers 220 Ω ; la bobine, en parallèle, colle après un tiers de seconde. */
    private static SchematicDesign timer() {
        List<Part> sheet = new ArrayList<>();
        BoardTestKit.wired(sheet, "resistor", "R1", Map.of("ohms", 220.0), ">A", "C");
        BoardTestKit.wired(sheet, "capacitor", "C1", Map.of("farads", 1.0e-3), "C", "0");
        BoardTestKit.wired(sheet, "relay", "K1", Map.of(), "C", "0", "VCC", "-", "Y");
        return BoardTestKit.schematic("TEMPO", "RELAY", sheet);
    }

    /** Relais alimenté par son propre contact NC, buzzer en parallèle sur la bobine. */
    static SchematicDesign vibrator() {
        List<Part> sheet = new ArrayList<>();
        BoardTestKit.wired(sheet, "relay", "K1", Map.of(), "B", "0", "VCC", "B", "-");
        BoardTestKit.wired(sheet, "buzzer", "BZ1", Map.of(), "B", "0");
        return BoardTestKit.schematic("SONNERIE", "RELAY", sheet);
    }

    /** Cathode suiveuse : Y suit A une fois le filament chaud. */
    private static SchematicDesign follower() {
        List<Part> sheet = new ArrayList<>();
        BoardTestKit.wired(sheet, "triode", "V1", Map.of(), "VCC", ">A", "Y");
        BoardTestKit.wired(sheet, "resistor", "R1", Map.of("ohms", 2.2e3), "Y", "0");
        return BoardTestKit.schematic("SUIVEUR", "TUBE", sheet);
    }

    /**
     * Amplificateur inverseur à AOP audio, attaqué par VEE : Y = −10 kΩ / 30 kΩ × (−12 V) = 4 V, soit 12 sur 15.
     * La sortie n'a cette valeur que si les deux rails sont là.
     */
    private static SchematicDesign amplifier() {
        List<Part> sheet = new ArrayList<>();
        BoardTestKit.wired(sheet, "op_amp_audio", "U1", Map.of(), "0", "N", "Y", "VCC", "-");
        negativeRail(sheet, "op_amp_audio", "V-");
        BoardTestKit.wired(sheet, "resistor", "R1", Map.of("ohms", 3.0e4), "-", "N");
        negativeRail(sheet, "resistor", "1");
        BoardTestKit.wired(sheet, "resistor", "R2", Map.of("ohms", 1.0e4), "N", "Y");
        return BoardTestKit.schematic("AMPLI", "AUDIO", sheet);
    }

    /** Pose VEE sur une broche, laissée libre, du dernier composant de ce type. */
    private static void negativeRail(List<Part> sheet, String kind, String pinName) {
        Part part = sheet.stream().filter(p -> p.kind().equals(kind)).reduce((first, last) -> last).orElseThrow();
        Pin pin = ComponentCatalog.find(kind).orElseThrow().pins().stream()
                .filter(p -> p.name().equals(pinName)).findFirst().orElseThrow();
        GridPoint at = part.positionOf(pin);
        sheet.add(new Part("supply_negative", at.x(), at.y(), Orientation.R0, "VEE", Map.of()));
    }

    /** Niveau de la redstone à partir duquel une sortie est un « 1 » : 3,5 V sur 5 V. */
    private static final int HIGH_LEVEL = 11;

    /** @return le signal de la sortie Y */
    private static int signal(PcbBlockEntity pcb) {
        return pcb.redstoneOut(pcb.design().orElseThrow().pinout().slots().get("Y").face());
    }

    /** @return vrai si Y de la carte posée en {@link #BOARD} est à 1 */
    private static boolean high(GameTestHelper helper) {
        return signal(helper.getBlockEntity(BOARD)) >= HIGH_LEVEL;
    }

    /** Casse le bloc, le repose et lui rend sa sauvegarde, comme un chunk rechargé. */
    private static PcbBlockEntity reload(GameTestHelper helper, BlockPos pos) {
        PcbBlockEntity pcb = helper.getBlockEntity(pos);
        CompoundTag saved = pcb.saveWithoutMetadata(helper.getLevel().registryAccess());
        var state = pcb.getBlockState();
        helper.setBlock(pos, Blocks.AIR);
        helper.setBlock(pos, state);
        GridTestKit.load(helper, helper.getBlockEntity(pos), saved);
        return helper.getBlockEntity(pos);
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void relayTimerAndReload(GameTestHelper helper) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST, BoardTestKit.analog(timer()));
        BoardTestKit.power(helper, BOARD);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pcb.board().isPresent(), "pas encore compilée"))
                .thenExecute(() -> {
                    helper.assertTrue(pcb.supply() == BoardSupply.RELAY_12V, "alimentation " + pcb.supply());
                    helper.setBlock(LEFT, Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(3)
                .thenExecute(() -> helper.assertTrue(signal(pcb) == 0, "collé trop tôt"))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(signal(pcb) == 15, "relais jamais collé : " + signal(pcb));
                    helper.assertTrue(pcb.soundCount() > 0
                            && pcb.lastSound().orElseThrow().kind() == BoardSound.Kind.CLICK, "pas de clic");
                    PcbBlockEntity reloaded = reload(helper, BOARD);
                    helper.onEachTick(() -> helper.assertTrue(signal(reloaded) == 15, "la sortie a clignoté"));
                    helper.assertTrue(reloaded.defect().isEmpty(), "refusée au rechargement");
                })
                .thenIdle(30)
                .thenSucceed();
    }

    /** Un vibreur sonne, et une coupure le tait ; il repart au retour du courant. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void vibratorRingsAndSurvivesACut(GameTestHelper helper) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST,
                BoardTestKit.analog(vibrator()));
        BoardTestKit.power(helper, BOARD);
        int[] heard = {0};
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pcb.soundCount() > 8, "pas de son"))
                .thenExecute(() -> helper.setBlock(BOARD.west(), Blocks.AIR))
                .thenIdle(20)
                .thenExecute(() -> heard[0] = pcb.soundCount())
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(pcb.soundCount() == heard[0], "sonne sans courant");
                    helper.setBlock(BOARD.west(), ModBlocks.COPPER_CABLE.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(pcb.soundCount() > heard[0] + 8, "ne repart pas"))
                .thenExecute(() -> reload(helper, BOARD)) // en plein battement
                .thenIdle(20)
                .thenExecute(() -> {
                    PcbBlockEntity reloaded = helper.getBlockEntity(BOARD);
                    helper.assertTrue(reloaded.defect().isEmpty() && reloaded.soundCount() > 0, "muet");
                })
                .thenSucceed();
    }

    /** Muette à 1 s, active à 10 s ; la chauffe survit au rechargement, une coupure refroidit. */
    // Seule dans son lot : les cartes se partagent un temps de calcul réel, et d'autres la ralentiraient.
    @GameTest(template = GridTestKit.EMPTY, batch = "tubes", timeoutTicks = 1500)
    public static void tubeBoardWarmsUp(GameTestHelper helper) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST,
                BoardTestKit.analog(follower()));
        helper.setBlock(LEFT, Blocks.REDSTONE_BLOCK);
        BoardTestKit.power(helper, BOARD);
        double[] warmth = {0};
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pcb.board().isPresent(), "pas encore compilée"))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(signal(pcb) == 0, "conduit à froid");
                    helper.assertTrue(pcb.warmth() >= 0 && pcb.warmth() < 0.2, "chauffe " + pcb.warmth());
                    helper.assertTrue(helper.getBlockState(BOARD).getValue(PcbBlock.LIT), "voyant éteint");
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    warmth[0] = pcb.warmth();
                    reload(helper, BOARD);
                })
                // La carte rechargée est recompilée hors du tick, et sa chauffe n'est lue qu'au tick suivant.
                .thenWaitUntil(() -> helper.assertTrue(helper.<PcbBlockEntity>getBlockEntity(BOARD).warmth() >= 0,
                        "pas encore recompilée"))
                .thenExecute(() -> {
                    PcbBlockEntity reloaded = helper.getBlockEntity(BOARD);
                    helper.assertTrue(reloaded.warmth() >= warmth[0] - 0.02,
                            "refroidie au rechargement : " + reloaded.warmth() + " < " + warmth[0]);
                })
                // Le serveur de test ne tient pas le rythme de 20 ticks par seconde : on attend le résultat.
                .thenWaitUntil(() -> helper.assertTrue(high(helper), "muette, chauffe "
                        + helper.<PcbBlockEntity>getBlockEntity(BOARD).warmth()))
                .thenIdle(40)
                .thenExecute(() -> {
                    PcbBlockEntity hot = helper.getBlockEntity(BOARD);
                    helper.assertTrue(hot.powerW() > 2.0 && hot.powerW() < 3.5, "P = " + hot.powerW());
                    helper.assertTrue(hot.currentA() > 0.2 && hot.currentA() < 0.45, "I = " + hot.currentA());
                    helper.setBlock(BOARD.west(), Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        helper.<PcbBlockEntity>getBlockEntity(BOARD).warmth() < 0.05, "encore chaude"))
                .thenExecute(() -> helper.setBlock(BOARD.west(), ModBlocks.COPPER_CABLE.get()))
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(!high(helper), "restée chaude"))
                .thenWaitUntil(() -> helper.assertTrue(high(helper), "ne rechauffe pas"))
                .thenSucceed();
    }

    /** Une carte audio alimentée par le réseau amplifie ; sans courant, elle s'éteint, puis repart. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void audioBoardFollowsTheGrid(GameTestHelper helper) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST,
                BoardTestKit.analog(amplifier()));
        BoardTestKit.power(helper, BOARD);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(signal(pcb) == 12, "Y = " + signal(pcb)))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(pcb.defect().isEmpty(), "refusée");
                    helper.assertTrue(pcb.supply() == BoardSupply.AUDIO_12V, "alimentation " + pcb.supply());
                    helper.assertTrue(signal(pcb) == 12, "Y = " + signal(pcb));
                    helper.assertTrue(pcb.powerW() > 0.02 && pcb.powerW() < 0.1, "P = " + pcb.powerW());
                    // Le convertisseur consomme près de 1 W à vide.
                    helper.assertTrue(pcb.currentA() > 0.02 && pcb.currentA() < 0.3, "I = " + pcb.currentA());
                    helper.setBlock(BOARD.west(), Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(signal(pcb) == 0, "encore active : " + signal(pcb)))
                .thenExecute(() -> helper.setBlock(BOARD.west(), ModBlocks.COPPER_CABLE.get()))
                .thenWaitUntil(() -> helper.assertTrue(signal(pcb) == 12, "ne repart pas : " + signal(pcb)))
                .thenSucceed();
    }

    /** La charge d'une carte à tubes reste stable au bout d'un long câble en lacets. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void tubeBoardAtTheEndOfALongLine(GameTestHelper helper) {
        BlockPos board = new BlockPos(14, 1, 7);
        BlockPos source = new BlockPos(1, 1, 1);
        helper.setBlock(source, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.EAST));
        GridTestKit.cableLine(helper, 2, 14, 1, 1);
        helper.setBlock(new BlockPos(14, 1, 2), ModBlocks.COPPER_CABLE.get());
        GridTestKit.cableLine(helper, 1, 14, 1, 3);
        helper.setBlock(new BlockPos(1, 1, 4), ModBlocks.COPPER_CABLE.get());
        GridTestKit.cableLine(helper, 1, 14, 1, 5);
        helper.setBlock(new BlockPos(14, 1, 6), ModBlocks.COPPER_CABLE.get());
        GridTestKit.cableLine(helper, 12, 13, 1, 7);
        helper.setBlock(new BlockPos(14, 1, 6), ModBlocks.COPPER_CABLE.get());
        GridTestKit.cableLine(helper, 13, 14, 1, 6);
        GridTestKit.fill(GridTestKit.energy(helper, source));
        // Tournée vers l'est : la prise est à l'ouest, au bout du câble.
        PcbBlockEntity pcb = BoardTestKit.place(helper, board, Direction.EAST, BoardTestKit.analog(follower()));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(pcb.warmth() > 0.9,
                        "chauffe " + pcb.warmth() + " sous " + pcb.voltageV() + " V"))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(pcb.supply().outputV(pcb.voltageV()) >= pcb.supply().minVccV(),
                            "VCC trop basse sous " + pcb.voltageV() + " V");
                })
                .thenSucceed();
    }

    /**
     * Deux cartes qui battent à côté d'une carte calme : toutes fonctionnent. Le partage du budget est
     * mesuré en JUnit, le serveur de test ne tenant pas le rythme.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void vibratorsLeaveACalmBoardAlone(GameTestHelper helper) {
        BlockPos first = new BlockPos(3, 1, 3);
        BlockPos second = new BlockPos(3, 1, 6);
        BlockPos calm = new BlockPos(9, 1, 3);
        List<PcbBlockEntity> boards = new ArrayList<>();
        for (BlockPos pos : List.of(first, second)) {
            boards.add(BoardTestKit.place(helper, pos, Direction.EAST, BoardTestKit.analog(vibrator())));
            BoardTestKit.power(helper, pos);
        }
        BoardDesign divider = BoardTestKit.divider();
        PcbBlockEntity quiet = BoardTestKit.place(helper, calm, Direction.WEST, divider);
        BoardTestKit.powerFromEast(helper, calm);
        helper.setBlock(calm.north(), Blocks.REDSTONE_BLOCK); // à gauche d'une carte tournée vers l'ouest
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertTrue(quiet.redstoneOut(eu.teovidal.siliciumcraft.sim.board.BoardFace.RIGHT) == 10,
                            "diviseur : " + quiet.redstoneOut(eu.teovidal.siliciumcraft.sim.board.BoardFace.RIGHT));
                    boards.forEach(board -> helper.assertTrue(board.soundCount() > 0, "vibreur muet"));
                })
                .thenSucceed();
    }

    /** Une carte à tubes se soude comme les autres, avec ses composants. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 800)
    public static void tubeBoardIsSoldered(GameTestHelper helper) {
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        plan.set(ModDataComponents.SCHEMATIC, follower());
        BoardDesign design = BoardStacks.read(plan).orElseThrow();
        ItemStack drilled = ModItems.DRILLED_BOARD.toStack();
        drilled.set(ModDataComponents.DESIGN_REF, new DesignRef(design.name(), design.fingerprint()));
        MachineBlockEntity machine = MachineGameTests.place(helper, ModBlocks.SOLDERING_STATION.get(), 24);
        MachineGameTests.put(machine, 0, drilled);
        MachineGameTests.put(machine, 1, plan);
        MachineGameTests.put(machine, 2, ModItems.TRIODE.toStack());
        MachineGameTests.put(machine, 3, ModItems.RESISTOR.toStack());
        helper.startSequence()
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, machine, ModItems.PCB.get()))
                .thenExecute(() -> helper.assertTrue(BoardStacks.read(MachineGameTests.output(machine))
                        .orElseThrow().supply() == BoardSupply.TUBE_250V, "carte sans ses tubes"))
                .thenSucceed();
    }

    /** Le banc refuse un schéma à relais sans lancer d'essai. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void benchRefusesRelays(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.join(helper);
        player.setGameMode(GameType.CREATIVE);
        ItemStack plan = ModItems.SCHEMATIC_PLAN.toStack();
        plan.set(ModDataComponents.SCHEMATIC, timer());
        player.setItemInHand(InteractionHand.MAIN_HAND, plan);
        BenchService.start(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!BenchService.QUEUE.isBusy(player), "essai lancé sur des relais");
        helper.assertTrue(player.getData(ModAttachments.INVENTIONS).list().isEmpty(), "invention");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
