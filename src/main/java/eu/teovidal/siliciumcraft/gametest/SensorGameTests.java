package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.board.AmbientReader;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.network.BoardPayloadHandlers;
import eu.teovidal.siliciumcraft.network.BoardStatusPayload;
import eu.teovidal.siliciumcraft.network.WatchBoardPayload;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SensorParts;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Capteurs et convertisseur 8 bits d'une carte posée. La carte regarde vers l'est : sa sortie est au nord. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class SensorGameTests {

    private static final BlockPos BOARD = new BlockPos(4, 1, 3);
    private static final BlockPos CABLE = BOARD.north();
    private static final double LOAD_OHM = 1.0e4;
    /** Midi, en ticks de la journée. */
    private static final int NOON = 6_000;

    /** VCC ──[ capteur ]──●── Y (8 bits), avec 10 kΩ de ● à la masse. */
    private static BoardDesign sensor(String kind) {
        List<Part> parts = new ArrayList<>();
        BoardTestKit.wired(parts, kind, "S1", Map.of(), "VCC", "N");
        BoardTestKit.wired(parts, "resistor", "R1", Map.of("ohms", LOAD_OHM), "N", "0");
        // La sortie posée par wired est un simple fil : on la numérise.
        parts.replaceAll(part -> part.kind().equals("output")
                ? new Part(part.kind(), part.x(), part.y(), part.orientation(), part.ref(), Map.of("adc8", 1.0))
                : part);
        return BoardTestKit.analog(BoardTestKit.schematic("CAPTEUR", "CMOS", parts));
    }

    private static PcbBlockEntity build(GameTestHelper helper, BoardDesign design) {
        PcbBlockEntity pcb = BoardTestKit.place(helper, BOARD, Direction.EAST, design);
        helper.setBlock(CABLE, ModBlocks.BUS_CABLE_8.get());
        BoardTestKit.power(helper, BOARD);
        return pcb;
    }

    /** @return le nombre porté par le bus ; -1 tant que ses 8 conducteurs ne sont pas tous pilotés */
    private static int code(GameTestHelper helper) {
        return BoardManager.get(helper.getLevel()).signals().readingAt(helper.absolutePos(CABLE))
                .map(reading -> (reading.word().low() | reading.word().high()) == 0xFF ? reading.word().high() : -1)
                .orElse(-1);
    }

    private static int expected(double sensorOhm) {
        return (int) Math.min(255, Math.floor(256.0 * LOAD_OHM / (LOAD_OHM + sensorOhm)));
    }

    private static void assertCode(GameTestHelper helper, int wanted, String when) {
        helper.assertTrue(code(helper) == wanted, when + " : code " + code(helper) + " au lieu de " + wanted);
    }

    /** L'état envoyé à l'écran, après un aller-retour dans son codec. */
    private static BoardStatusPayload status(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.join(helper);
        player.moveTo(helper.absolutePos(BOARD).above().getCenter());
        BoardStatusPayload sent = BoardPayloadHandlers
                .watch(player, new WatchBoardPayload(helper.absolutePos(BOARD))).orElseThrow();
        helper.getLevel().getServer().getPlayerList().remove(player);
        ByteBuf buffer = Unpooled.buffer();
        BoardStatusPayload.STREAM_CODEC.encode(buffer, sent);
        return BoardStatusPayload.STREAM_CODEC.decode(buffer);
    }

    /** Remplit de pierre tout l'air autour de la carte : plus aucune lumière ne l'atteint. */
    private static void bury(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 6, 3, 5)) {
            if (helper.getBlockState(pos).isAir()) {
                helper.setBlock(pos.immutable(), Blocks.STONE);
            }
        }
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300, skyAccess = true)
    public static void lightSensorFollowsDayAndNight(GameTestHelper helper) {
        helper.setDayTime(NOON);
        build(helper, sensor(SensorParts.LDR));
        int[] byDay = {0};
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    int light = helper.getLevel().getMaxLocalRawBrightness(helper.absolutePos(BOARD));
                    helper.assertTrue(light >= 12, "il fait trop sombre pour l'essai : " + light);
                    byDay[0] = expected(SensorParts.ldrOhm(1.0e4, AmbientReader.luxOfLight(light)));
                    assertCode(helper, byDay[0], "en plein jour");
                    BoardStatusPayload status = status(helper);
                    helper.assertTrue(status.lux().equals(Optional.of(AmbientReader.luxOfLight(light)))
                            && status.celsius().isEmpty(), "mesures envoyées à l'écran : " + status);
                    bury(helper);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    int dark = expected(SensorParts.ldrOhm(1.0e4, 0.0));
                    helper.assertTrue(dark < byDay[0], "le noir doit donner un code plus bas");
                    assertCode(helper, dark, "dans le noir");
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void thermistorFeelsAHotBlock(GameTestHelper helper) {
        build(helper, sensor(SensorParts.THERMISTOR));
        int[] before = {0};
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    before[0] = code(helper);
                    assertCode(helper, expected(SensorParts.thermistorOhm(1.0e4,
                            AmbientReader.celsius(helper.getLevel(), helper.absolutePos(BOARD)))), "au repos");
                    helper.setBlock(BOARD.south(), Blocks.MAGMA_BLOCK);
                })
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(code(helper) > before[0] + 20,
                        "le magma ne chauffe pas : " + before[0] + " puis " + code(helper)))
                .thenSucceed();
    }

    /** Un plan sans réglage « 8 bits » garde sa broche d'un conducteur après rechargement. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void plainAnalogBoardIsUnchangedAfterReload(GameTestHelper helper) {
        BoardDesign design = BoardTestKit.divider();
        PcbBlockEntity pcb = build(helper, design);
        helper.setBlock(CABLE, ModBlocks.SIGNAL_CABLE.get());
        helper.setBlock(BOARD.south(), Blocks.REDSTONE_BLOCK); // A = 5 V, Y = 3,33 V : niveau indéterminé
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(design.ports().stream().allMatch(port -> port.width() == 1), "largeur");
                    CompoundTag saved = pcb.saveWithoutMetadata(helper.getLevel().registryAccess());
                    helper.setBlock(BOARD, Blocks.AIR);
                    helper.setBlock(BOARD, pcb.getBlockState());
                    GridTestKit.load(helper, helper.getBlockEntity(BOARD), saved);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    PcbBlockEntity reloaded = helper.getBlockEntity(BOARD);
                    helper.assertTrue(reloaded.defect().isEmpty() && reloaded.board().isPresent(), "arrêtée");
                    helper.assertTrue(reloaded.design().equals(Optional.of(design)), "plan changé");
                    String word = BoardManager.get(helper.getLevel()).signals()
                            .readingAt(helper.absolutePos(CABLE))
                            .map(reading -> reading.word().text(0, reading.width())).orElse("aucun réseau");
                    helper.assertValueEqual(word, "X", "conducteur de Y");
                })
                .thenSucceed();
    }
}
