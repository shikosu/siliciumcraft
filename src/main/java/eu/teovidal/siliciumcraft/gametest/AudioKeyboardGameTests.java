package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.AudioKeyboardBlock;
import eu.teovidal.siliciumcraft.block.AudioKeyboardBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.item.AudioCableItem;
import eu.teovidal.siliciumcraft.network.KeyboardKeyPayload;
import eu.teovidal.siliciumcraft.network.KeyboardPayloadHandlers;
import eu.teovidal.siliciumcraft.network.LeaveKeyboardPayload;
import eu.teovidal.siliciumcraft.network.OpenKeyboardPayload;
import eu.teovidal.siliciumcraft.network.RackBusPayload;
import eu.teovidal.siliciumcraft.network.RackKeyPayload;
import eu.teovidal.siliciumcraft.network.RackPayloadHandlers;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSignals;
import eu.teovidal.siliciumcraft.sim.board.BusWord;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Bloc clavier, et le rack sur le bus. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class AudioKeyboardGameTests {

    private static final BlockPos RACK = new BlockPos(2, 1, 1);
    private static final BlockPos KEYBOARD = new BlockPos(3, 1, 1);
    /** Comme dans les essais de bus : la carte émet vers son nord. */
    private static final BlockPos SENDER = new BlockPos(5, 1, 3);
    private static final BlockPos CABLE = SENDER.north();
    private static final BlockPos BUS_RACK = CABLE.north();
    private static final BusWord WORD_A5 = new BusWord(0x5A, 0xA5, 0);
    /** Le temps que les tronçons arrivent chez un joueur sans client. */
    private static final int WATCH_TICKS = 60;
    private static final RackSignals.Key PRESSED = new RackSignals.Key(7, true);
    private static final RackSignals.Key RELEASED = new RackSignals.Key(7, false);
    private static final int DATE_MS = 1_000;

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void theBusReachesTheRackAndItsWatchers(GameTestHelper helper) {
        BoardTestKit.place(helper, SENDER, Direction.EAST, BoardTestKit.constant(0xA5));
        helper.setBlock(CABLE, ModBlocks.BUS_CABLE_8.get());
        AudioRackBlockEntity rack = rack(helper, BUS_RACK, Direction.EAST);
        ServerPlayer player = watcher(helper);
        BlockPos pos = helper.absolutePos(BUS_RACK);
        List<RackBusPayload> words = new ArrayList<>();
        helper.startSequence().thenIdle(WATCH_TICKS).thenExecute(() -> {
            sent(player);
            BoardTestKit.power(helper, SENDER);
        }).thenIdle(40).thenExecute(() -> {
            helper.assertTrue(rack.signals().bus().equals(WORD_A5), "mot : " + rack.signals().bus());
            payloads(player).forEach(payload -> {
                // Le joueur reçoit aussi les mots des racks des essais voisins.
                if (payload instanceof RackBusPayload bus && bus.pos().equals(pos)) {
                    words.add(bus);
                }
            });
            helper.assertTrue(!words.isEmpty() && words.getLast().word().equals(WORD_A5), "paquets : " + words);
        }).thenIdle(5).thenExecute(() -> {
            helper.assertTrue(payloads(player).stream().noneMatch(payload ->
                            payload instanceof RackBusPayload bus && bus.pos().equals(pos)),
                    "mot inchangé renvoyé");
            // Le tronçon porte le mot et la touche ; une mise à jour du bloc ne les porte pas.
            var registries = helper.getLevel().registryAccess();
            CompoundTag chunk = rack.getUpdateTag(registries);
            CompoundTag update = ((ClientboundBlockEntityDataPacket) rack.getUpdatePacket()).getTag();
            CompoundTag disk = rack.saveCustomOnly(registries);
            helper.assertTrue(chunk.getIntArray("bus")[1] == 0xA5 && chunk.contains("key_open"), "tronçon : " + chunk);
            helper.assertTrue(!update.contains("bus") && !update.contains("key_open"), "mise à jour : " + update);
            helper.assertTrue(!disk.contains("bus") && !disk.contains("key_open"), "disque : " + disk);
            helper.setBlock(CABLE, Blocks.AIR);
        }).thenIdle(3).thenExecute(() -> {
            helper.assertTrue(rack.signals().bus().equals(BusWord.NONE), "mot gardé sans câble");
            leave(helper, player);
        }).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void theFrontAndTheBackHaveNoPins(GameTestHelper helper) {
        BoardTestKit.place(helper, SENDER, Direction.EAST, BoardTestKit.constant(0xA5));
        BoardTestKit.power(helper, SENDER);
        helper.setBlock(CABLE, ModBlocks.BUS_CABLE_8.get());
        // La façade regarde le câble, puis c'est l'arrière.
        AudioRackBlockEntity rack = rack(helper, BUS_RACK, Direction.SOUTH);
        for (Direction side : Direction.values()) {
            helper.assertTrue(rack.hasPins(side) == (side.getAxis() != Direction.Axis.Z), "broches : " + side);
        }
        helper.startSequence().thenIdle(40).thenExecute(() -> {
            helper.assertTrue(rack.signals().bus().equals(BusWord.NONE), "lu par la façade");
            rack(helper, BUS_RACK, Direction.NORTH);
        }).thenIdle(10).thenExecute(() -> helper.assertTrue(
                ((AudioRackBlockEntity) helper.getBlockEntity(BUS_RACK)).signals().bus().equals(BusWord.NONE),
                "lu par l'arrière")).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void theCableLinksOneKeyboardToOneRack(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK, Direction.NORTH);
        AudioKeyboardBlockEntity keyboard = keyboard(helper, KEYBOARD);
        AudioKeyboardBlockEntity second = keyboard(helper, new BlockPos(4, 1, 1));
        BlockPos otherRack = new BlockPos(2, 1, 3);
        rack(helper, otherRack, Direction.NORTH);
        BlockPos speaker = new BlockPos(0, 1, 1);
        helper.setBlock(speaker, ModBlocks.AUDIO_SPEAKER.get());
        BlockPos far = RACK.above(AudioCableItem.MAX_LENGTH + 1);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.AUDIO_CABLE.toStack());

        assertJoin(helper, player, KEYBOARD, RACK, AudioCableItem.KEYBOARD_LINKED_KEY);
        helper.assertTrue(rack.keyboard().equals(Optional.of(helper.absolutePos(KEYBOARD)))
                && keyboard.linkedRack().equals(Optional.of(helper.absolutePos(RACK))), "pas relié");
        assertJoin(helper, player, RACK, new BlockPos(4, 1, 1), AudioCableItem.KEYBOARD_FULL_KEY);
        assertJoin(helper, player, otherRack, KEYBOARD, AudioCableItem.KEYBOARD_TAKEN_KEY);
        assertJoin(helper, player, KEYBOARD, speaker, AudioCableItem.NEEDS_RACK_KEY);

        var registries = helper.getLevel().registryAccess();
        CompoundTag savedRack = rack.saveCustomOnly(registries);
        CompoundTag savedKeyboard = keyboard.saveCustomOnly(registries);
        GridTestKit.load(helper, second, savedKeyboard);
        AudioRackBlockEntity copy = helper.getBlockEntity(otherRack);
        GridTestKit.load(helper, copy, savedRack);
        helper.assertTrue(second.rack().equals(helper.absolutePos(RACK)), "lien du clavier perdu");
        helper.assertTrue(copy.keyboard().equals(rack.keyboard()), "lien du rack perdu");
        second.setRack(null);

        assertJoin(helper, player, RACK, KEYBOARD, AudioCableItem.KEYBOARD_UNLINKED_KEY);
        helper.assertTrue(rack.keyboard().isEmpty() && keyboard.linkedRack().isEmpty(), "pas détaché");
        helper.setBlock(far, ModBlocks.AUDIO_KEYBOARD.get());
        player.setPos(Vec3.atCenterOf(helper.absolutePos(RACK)));
        assertJoin(helper, player, RACK, far, AudioCableItem.TOO_FAR_KEY);
        helper.setBlock(far, Blocks.AIR);

        assertJoin(helper, player, RACK, KEYBOARD, AudioCableItem.KEYBOARD_LINKED_KEY);
        // Disparu sans que le rack l'apprenne : le ménage s'en charge.
        keyboard.setRack(null);
        rack.prunePeripherals();
        helper.assertTrue(rack.keyboard().isEmpty(), "clavier disparu gardé");
        assertJoin(helper, player, RACK, KEYBOARD, AudioCableItem.KEYBOARD_LINKED_KEY);
        helper.setBlock(RACK, Blocks.AIR);
        helper.assertTrue(keyboard.linkedRack().isEmpty(), "toujours lié à un rack disparu");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void aPlayedKeyReachesTheRackAndTheOthers(GameTestHelper helper) {
        AudioRackBlockEntity rack = linked(helper);
        AudioKeyboardBlockEntity keyboard = helper.getBlockEntity(KEYBOARD);
        ServerPlayer author = watcher(helper);
        ServerPlayer other = watcher(helper);
        BlockPos at = helper.absolutePos(KEYBOARD);
        BlockPos pos = helper.absolutePos(RACK);
        helper.startSequence().thenIdle(WATCH_TICKS).thenExecute(() -> {
            sent(author);
            sent(other);
            click(helper, author, KEYBOARD);
            List<CustomPacketPayload> opened = payloads(author);
            helper.assertTrue(opened.equals(List.of(new OpenKeyboardPayload(at, Optional.of(pos)))),
                    "écran pas ouvert : " + opened);
            click(helper, other, KEYBOARD);
            helper.assertTrue(messages(sent(other)).equals(List.of(AudioKeyboardBlock.BUSY_KEY)),
                    "second joueur accepté");
            helper.assertTrue(keyboard.isSeated(author), "place prise");
            helper.assertTrue(!press(other, at, PRESSED), "touche d'un joueur non assis");
            KeyboardPayloadHandlers.leave(other, new LeaveKeyboardPayload(at));
            helper.assertTrue(keyboard.isSeated(author), "levé par un autre");
            helper.assertTrue(rack.signals().key().equals(RackSignals.Key.INITIAL), "touche arrivée");

            helper.assertTrue(press(author, at, PRESSED), "touche refusée");
            helper.assertTrue(rack.signals().key().equals(PRESSED), "touche : " + rack.signals().key());
        }).thenIdle(2).thenExecute(() -> {
            helper.assertTrue(keys(author).isEmpty(), "renvoyée à son auteur");
            helper.assertTrue(keys(other).equals(List.of(new RackKeyPayload(pos, DATE_MS, PRESSED))),
                    "pas reçue par l'autre");
            // Au-delà du quota : une touche enfoncée est refusée, lâcher ne l'est pas.
            int accepted = 0;
            while (accepted <= RackPayloadHandlers.EDITS_IN_RESERVE
                    && press(author, at, new RackSignals.Key(accepted % 2, true))) {
                accepted++;
            }
            helper.assertTrue(accepted <= RackPayloadHandlers.EDITS_IN_RESERVE, "pas de quota");
            helper.assertTrue(press(author, at, RELEASED), "relâchement refusé");
            helper.assertTrue(rack.signals().key().equals(RELEASED), "pas lâchée");
            leave(helper, author);
            leave(helper, other);
        }).thenSucceed();
    }

    /** Fermer l'écran, partir, mourir, s'éloigner, casser le clavier, détacher : la touche se lâche, pour tous. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void theKeyIsReleasedForEveryone(GameTestHelper helper) {
        AudioRackBlockEntity rack = linked(helper);
        BlockPos at = helper.absolutePos(KEYBOARD);
        BlockPos pos = helper.absolutePos(RACK);
        ServerPlayer other = watcher(helper);
        ServerPlayer walker = watcher(helper);
        ServerPlayer victim = watcher(helper);
        ServerPlayer quitter = watcher(helper);
        Vec3 near = walker.position();
        long[] pressedAt = new long[1];

        Runnable[] causes = {
            () -> KeyboardPayloadHandlers.leave(walker, new LeaveKeyboardPayload(at)),
            () -> walker.setPos(near.add(40, 0, 0)),
            () -> victim.setHealth(0.0F),
            () -> leave(helper, quitter),
            () -> {
                walker.setItemInHand(InteractionHand.MAIN_HAND, ModItems.AUDIO_CABLE.toStack());
                join(helper, walker, RACK, KEYBOARD);
                walker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            },
            () -> helper.setBlock(KEYBOARD, Blocks.AIR),
        };
        ServerPlayer[] players = {walker, walker, victim, quitter, walker, walker};
        String[] names = {"écran fermé", "éloignement", "mort", "départ", "câble détaché", "clavier cassé"};

        GameTestSequence sequence = helper.startSequence().thenIdle(WATCH_TICKS);
        for (int i = 0; i < causes.length; i++) {
            int step = i;
            sequence = sequence.thenExecute(() -> {
                ServerPlayer player = players[step];
                player.setPos(near);
                if (rack.keyboard().isEmpty()) {
                    link(helper, rack);
                }
                click(helper, player, KEYBOARD);
                helper.assertTrue(press(player, at, PRESSED), "touche refusée avant : " + names[step]);
                pressedAt[0] = helper.getTick();
                sent(other);
            }).thenIdle(3).thenExecute(() -> {
                helper.assertTrue(rack.signals().key().equals(PRESSED), "lâchée trop tôt : " + names[step]);
                sent(other);
                causes[step].run();
            }).thenIdle(2).thenExecute(() -> {
                helper.assertTrue(rack.signals().key().equals(RELEASED), "pas lâchée : " + names[step]);
                List<RackKeyPayload> found = keys(other);
                helper.assertTrue(found.size() == 1 && found.getFirst().pos().equals(pos)
                        && found.getFirst().key().equals(RELEASED), names[step] + " : " + found);
                // La date prolonge celle du client, de 50 ms par tick écoulé.
                int elapsedMs = found.getFirst().dateMs() - DATE_MS;
                long sincePress = helper.getTick() - pressedAt[0];
                helper.assertTrue(elapsedMs % 50 == 0 && elapsedMs >= 150 && elapsedMs <= sincePress * 50,
                        names[step] + " : date + " + elapsedMs + " ms");
            });
        }
        sequence.thenExecute(() -> List.of(other, walker, victim).forEach(player -> leave(helper, player)))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void aDoubleClickKeepsTheSeat(GameTestHelper helper) {
        AudioRackBlockEntity rack = linked(helper);
        AudioKeyboardBlockEntity keyboard = helper.getBlockEntity(KEYBOARD);
        BlockPos at = helper.absolutePos(KEYBOARD);
        ServerPlayer player = player(helper);
        click(helper, player, KEYBOARD);
        click(helper, player, KEYBOARD);
        // Le premier écran se ferme quand le second arrive.
        KeyboardPayloadHandlers.leave(player, new LeaveKeyboardPayload(at));
        helper.assertTrue(!press(player, at, RELEASED) && !keyboard.isSeated(player), "assis en lâchant");
        helper.assertTrue(press(player, at, PRESSED) && rack.signals().key().equals(PRESSED), "touche refusée");
        helper.assertTrue(keyboard.isSeated(player), "pas assis en jouant");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void theNextPlayerDoesNotInheritTheNote(GameTestHelper helper) {
        AudioRackBlockEntity rack = linked(helper);
        AudioKeyboardBlockEntity keyboard = helper.getBlockEntity(KEYBOARD);
        ServerPlayer first = player(helper);
        ServerPlayer second = player(helper);
        click(helper, first, KEYBOARD);
        helper.assertTrue(press(first, helper.absolutePos(KEYBOARD), PRESSED), "touche refusée");
        leave(helper, first);
        click(helper, second, KEYBOARD); // avant le tick du clavier
        helper.assertTrue(keyboard.isSeated(second), "place gardée par un absent");
        helper.assertTrue(rack.signals().key().equals(RELEASED), "note du précédent tenue");
        leave(helper, second);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void aRobotDoesNotTakeTheSeat(GameTestHelper helper) {
        AudioKeyboardBlockEntity keyboard = keyboard(helper, KEYBOARD);
        FakePlayer robot = FakePlayerFactory.getMinecraft(helper.getLevel());
        robot.setPos(Vec3.atBottomCenterOf(helper.absolutePos(RACK.north())));
        click(helper, robot, KEYBOARD);
        helper.assertTrue(!keyboard.isSeated(robot), "robot assis");
        helper.succeed();
    }

    /** Seul dans son lot : la cadence est celle du serveur entier. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200, batch = "tick_rate")
    public static void theRackClockFollowsTheTickRate(GameTestHelper helper) {
        AudioRackBlockEntity rack = linked(helper);
        ServerPlayer player = player(helper);
        ServerPlayer other = watcher(helper);
        BlockPos at = helper.absolutePos(KEYBOARD);
        var ticking = helper.getLevel().getServer().tickRateManager();
        float usual = ticking.tickrate();
        helper.startSequence().thenIdle(WATCH_TICKS).thenExecute(() -> {
            click(helper, player, KEYBOARD);
            helper.assertTrue(press(player, at, PRESSED), "touche refusée");
            sent(other);
            ticking.setTickRate(40.0F); // 25 ms par tick
        }).thenIdle(20).thenExecute(() -> {
            KeyboardPayloadHandlers.leave(player, new LeaveKeyboardPayload(at));
            ticking.setTickRate(usual);
        }).thenIdle(2).thenExecute(() -> {
            helper.assertTrue(rack.signals().key().equals(RELEASED), "pas lâchée");
            int elapsedMs = keys(other).getLast().dateMs() - DATE_MS;
            helper.assertTrue(elapsedMs >= 19 * 25 && elapsedMs <= 21 * 25, "20 ticks de 25 ms : " + elapsedMs + " ms");
            leave(helper, player);
            leave(helper, other);
        }).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aRackTurnedInPlaceReadsItsNewSides(GameTestHelper helper) {
        BoardTestKit.place(helper, SENDER, Direction.EAST, BoardTestKit.constant(0xA5));
        BoardTestKit.power(helper, SENDER);
        helper.setBlock(CABLE, ModBlocks.BUS_CABLE_8.get());
        AudioRackBlockEntity rack = rack(helper, BUS_RACK, Direction.NORTH); // le câble est derrière
        helper.startSequence().thenIdle(40).thenExecute(() -> {
            helper.assertTrue(rack.signals().bus().equals(BusWord.NONE), "lu par l'arrière");
            rack(helper, BUS_RACK, Direction.EAST);
        }).thenIdle(5).thenExecute(() -> helper.assertTrue(rack.signals().bus().equals(WORD_A5),
                "mot : " + rack.signals().bus())).thenSucceed();
    }

    // ---- Outils -------------------------------------------------------------------------------------------

    private static AudioRackBlockEntity rack(GameTestHelper helper, BlockPos pos, Direction front) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.AUDIO_RACK.get(), front));
        return helper.getBlockEntity(pos);
    }

    private static AudioKeyboardBlockEntity keyboard(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, ModBlocks.AUDIO_KEYBOARD.get());
        return helper.getBlockEntity(pos);
    }

    /** Un rack et son clavier, reliés. */
    private static AudioRackBlockEntity linked(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK, Direction.NORTH);
        keyboard(helper, KEYBOARD);
        link(helper, rack);
        return rack;
    }

    private static void link(GameTestHelper helper, AudioRackBlockEntity rack) {
        AudioKeyboardBlockEntity keyboard = helper.getBlockEntity(KEYBOARD);
        helper.assertTrue(keyboard.addTo(rack), "rack déjà pris");
        keyboard.setRack(rack.getBlockPos());
    }

    /** Un joueur de survie, devant le rack. */
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.joinAsPerson(helper);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(RACK.north())));
        return player;
    }

    /** Un joueur qui reçoit les tronçons : sans client, personne ne confirme leur arrivée. */
    private static ServerPlayer watcher(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.getLevel().getChunkSource().move(player);
        helper.onEachTick(() -> {
            if (!player.isRemoved()) {
                player.connection.chunkSender.onChunkBatchReceivedByClient(64.0F);
            }
        });
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static void click(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        BlockPos at = helper.absolutePos(pos);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    /** Câble audio : clic sur un bloc puis sur l'autre. */
    private static void join(GameTestHelper helper, ServerPlayer player, BlockPos first, BlockPos second) {
        click(helper, player, first);
        click(helper, player, second);
    }

    private static void assertJoin(GameTestHelper helper, ServerPlayer player, BlockPos first, BlockPos second,
                                   String expected) {
        sent(player);
        join(helper, player, first, second);
        List<String> found = messages(sent(player));
        helper.assertTrue(found.equals(List.of(AudioCableItem.FIRST_KEY, expected)),
                "messages " + found + " au lieu de " + expected);
    }

    private static boolean press(ServerPlayer player, BlockPos keyboard, RackSignals.Key key) {
        return KeyboardPayloadHandlers.key(player, new KeyboardKeyPayload(keyboard, DATE_MS, key));
    }

    private static List<Object> sent(ServerPlayer player) {
        EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        channel.flush(); // le serveur retient les envois pendant son tick
        channel.runPendingTasks();
        List<Object> packets = new ArrayList<>();
        for (Object packet = channel.readOutbound(); packet != null; packet = channel.readOutbound()) {
            packets.add(packet);
        }
        return packets;
    }

    private static List<CustomPacketPayload> payloads(ServerPlayer player) {
        List<CustomPacketPayload> found = new ArrayList<>();
        for (Object packet : sent(player)) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload().type().id().getNamespace().equals(SiliciumCraft.MODID)) {
                found.add(custom.payload());
            }
        }
        return found;
    }

    private static List<RackKeyPayload> keys(ServerPlayer player) {
        return payloads(player).stream().filter(RackKeyPayload.class::isInstance).map(RackKeyPayload.class::cast)
                .toList();
    }

    /** @return les clés des messages affichés au-dessus de la barre d'objets */
    private static List<String> messages(List<Object> packets) {
        List<String> found = new ArrayList<>();
        for (Object packet : packets) {
            if (packet instanceof ClientboundSystemChatPacket chat && chat.overlay()
                    && chat.content().getContents() instanceof TranslatableContents text) {
                found.add(text.getKey());
            }
        }
        return found;
    }
}
