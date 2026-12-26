package eu.teovidal.siliciumcraft.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.SerialHost;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.TerminalBlock;
import eu.teovidal.siliciumcraft.block.ChassisStatus;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.network.ComputerControlPayload;
import eu.teovidal.siliciumcraft.network.ComputerStatusPayload;
import eu.teovidal.siliciumcraft.network.DebugNoticePayload;
import eu.teovidal.siliciumcraft.network.DebugStatePayload;
import eu.teovidal.siliciumcraft.network.DebuggerPayload;
import eu.teovidal.siliciumcraft.network.RequestSourcePayload;
import eu.teovidal.siliciumcraft.network.SourceTextPayload;
import eu.teovidal.siliciumcraft.network.TerminalInputPayload;
import eu.teovidal.siliciumcraft.network.TerminalOutputPayload;
import eu.teovidal.siliciumcraft.network.TerminalPayloadHandlers;
import eu.teovidal.siliciumcraft.network.TerminalSnapshotPayload;
import eu.teovidal.siliciumcraft.network.UploadChunkPayload;
import eu.teovidal.siliciumcraft.network.UploadResultPayload;
import eu.teovidal.siliciumcraft.network.WatchTerminalPayload;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Monitor;
import eu.teovidal.siliciumcraft.sim.cpu.TerminalBuffer;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Assembler;
import eu.teovidal.siliciumcraft.sim.cpu.asm.SymbolTable;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Terminal série : abonnements, débits, envois de fichiers. L'ordinateur est factice. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class TerminalGameTests {

    private static final BlockPos TERMINAL = new BlockPos(3, 1, 3);
    private static final Monitor RUNNING = new Monitor(8, java.util.Collections.nCopies(32, 0), Optional.empty(),
            0, false, 1.0e6);

    /** Ordinateur factice : retient ce qu'on lui envoie. */
    private static final class FakeHost implements SerialHost {
        private final StringBuilder typed = new StringBuilder();
        private final List<Computer.Control> controls = new ArrayList<>();

        @Override
        public void type(byte[] keys) {
            typed.append(new String(keys, StandardCharsets.ISO_8859_1));
        }

        @Override
        public void control(Computer.Control control) {
            controls.add(control);
        }

        @Override
        public ChassisStatus status() {
            return ChassisStatus.RUNNING;
        }

        @Override
        public Optional<Monitor> monitor() {
            return Optional.of(RUNNING);
        }

        @Override
        public double speed() {
            return 1;
        }

        @Override
        public double powerW() {
            return 0.01;
        }
    }

    private record Setup(TerminalBlockEntity terminal, BlockPos pos, FakeHost host) {
    }

    /** Un terminal tourné vers le nord, l'ordinateur factice derrière lui. */
    private static Setup place(GameTestHelper helper) {
        helper.setBlock(TERMINAL, ModBlocks.TERMINAL.get().defaultBlockState()
                .setValue(TerminalBlock.FACING, Direction.NORTH));
        TerminalBlockEntity terminal = helper.getBlockEntity(TERMINAL);
        FakeHost host = new FakeHost();
        BlockPos pos = helper.absolutePos(TERMINAL);
        terminal.setHostLookup(at -> at.equals(pos.south()) ? Optional.of(host) : Optional.empty());
        return new Setup(terminal, pos, host);
    }

    /** @param spectator vrai quand le joueur passe en mode spectateur */
    private static ServerPlayer player(GameTestHelper helper, BlockPos near, AtomicBoolean spectator) {
        ServerPlayer player = MockPlayers.join(helper, spectator::get);
        player.moveTo(near.getX() + 0.5, near.getY(), near.getZ() + 1.5);
        drain(player);
        return player;
    }

    private static ServerPlayer player(GameTestHelper helper, BlockPos near) {
        return player(helper, near, new AtomicBoolean());
    }

    private static void remove(GameTestHelper helper, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    /** @return les paquets du mod envoyés à ce joueur depuis le dernier appel */
    private static List<CustomPacketPayload> drain(ServerPlayer player) {
        EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        channel.runPendingTasks();
        List<CustomPacketPayload> payloads = new ArrayList<>();
        for (Object sent = channel.readOutbound(); sent != null; sent = channel.readOutbound()) {
            if (sent instanceof ClientboundCustomPayloadPacket packet
                    && packet.payload().type().id().getNamespace().equals(SiliciumCraft.MODID)) {
                payloads.add(packet.payload());
            }
        }
        return payloads;
    }

    private static <T> List<T> of(List<CustomPacketPayload> payloads, Class<T> type) {
        return payloads.stream().filter(type::isInstance).map(type::cast).toList();
    }

    private static boolean watch(ServerPlayer player, BlockPos pos) {
        return TerminalPayloadHandlers.watch(player, new WatchTerminalPayload(pos, true));
    }

    private static boolean type(ServerPlayer player, BlockPos pos, String keys) {
        return TerminalPayloadHandlers.input(player,
                new TerminalInputPayload(pos, keys.getBytes(StandardCharsets.ISO_8859_1)));
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void terminalRefusesStrangers(GameTestHelper helper) {
        Setup setup = place(helper);
        AtomicBoolean spectator = new AtomicBoolean();
        ServerPlayer player = player(helper, setup.pos, spectator);

        helper.assertTrue(!type(player, setup.pos, "a"), "tapé sans regarder");
        BlockPos far = setup.pos.offset(100_000, 0, 0);
        helper.assertTrue(!watch(player, far) && !helper.getLevel().isLoaded(far), "chunk chargé par un client");
        player.moveTo(setup.pos.getX() + 0.5, setup.pos.getY(), setup.pos.getZ() + 30.5);
        helper.assertTrue(!watch(player, setup.pos), "regardé de trop loin");
        player.moveTo(setup.pos.getX() + 0.5, setup.pos.getY(), setup.pos.getZ() + 1.5);
        spectator.set(true);
        helper.assertTrue(!watch(player, setup.pos), "spectateur abonné");
        spectator.set(false);

        helper.assertTrue(watch(player, setup.pos) && type(player, setup.pos, "ok"), "refusé de près");
        helper.assertValueEqual(setup.host.typed.toString(), "ok", "touches");
        // Devenu spectateur ou parti après l'abonnement : plus rien ne passe, et l'abonnement tombe.
        spectator.set(true);
        helper.assertTrue(!type(player, setup.pos, "x"), "un spectateur tape");
        spectator.set(false);
        player.moveTo(setup.pos.getX() + 0.5, setup.pos.getY(), setup.pos.getZ() + 30.5);
        helper.assertTrue(!type(player, setup.pos, "x"), "tapé de trop loin");
        helper.assertTrue(!TerminalPayloadHandlers.control(player,
                new ComputerControlPayload(setup.pos, Computer.Control.RESET)), "remis à zéro de trop loin");
        helper.runAfterDelay(2, () -> {
            helper.assertValueEqual(setup.terminal.watcherCount(), 0, "abonnés");
            helper.assertTrue(player.getData(ModAttachments.TERMINAL_SESSION).watched() == null, "session");
            remove(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void terminalServesTwoPlayers(GameTestHelper helper) {
        Setup setup = place(helper);
        ServerPlayer alice = player(helper, setup.pos);
        ServerPlayer bob = player(helper, setup.pos);
        // Utiliser le bloc ouvre l'écran : le premier paquet le dit.
        helper.useBlock(TERMINAL, alice);
        helper.assertTrue(of(drain(alice), TerminalSnapshotPayload.class).getFirst().open(), "pas d'ouverture");
        setup.terminal.receive(setup.pos.south(), "Salut \u001B[3".getBytes(StandardCharsets.ISO_8859_1));
        // Bob arrive au milieu d'une séquence, avant que le tick ait envoyé quoi que ce soit.
        helper.assertTrue(watch(bob, setup.pos), "Bob refusé");
        setup.terminal.receive(setup.pos.south(), "1mrouge".getBytes(StandardCharsets.ISO_8859_1));
        helper.assertTrue(type(alice, setup.pos, "A") && type(bob, setup.pos, "B"), "les deux tapent");
        helper.assertValueEqual(setup.host.typed.toString(), "AB", "touches");
        helper.assertTrue(TerminalPayloadHandlers.control(bob,
                new ComputerControlPayload(setup.pos, Computer.Control.STEP)), "pas à pas");

        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    for (ServerPlayer player : List.of(alice, bob)) {
                        TerminalBuffer copy = new TerminalBuffer();
                        for (CustomPacketPayload payload : drain(player)) {
                            if (payload instanceof TerminalSnapshotPayload snapshot) {
                                copy = TerminalBuffer.load(snapshot.screen());
                            } else if (payload instanceof TerminalOutputPayload output) {
                                copy.write(output.data());
                            }
                        }
                        helper.assertTrue(Arrays.equals(copy.save(), setup.terminal.screen().save()),
                                "écran différent : " + copy.line(0));
                    }
                    helper.assertValueEqual(setup.terminal.screen().line(0), "Salut rouge", "écran");
                    helper.assertValueEqual(setup.host.controls, List.of(Computer.Control.STEP), "commandes");
                    TerminalPayloadHandlers.watch(bob, new WatchTerminalPayload(setup.pos, false));
                    drain(bob);
                    // Plus d'octets d'un coup que ne tient un paquet : l'écran entier repart.
                    setup.terminal.receive(setup.pos.south(), "x".repeat(5_000).getBytes(StandardCharsets.ISO_8859_1));
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertTrue(!of(drain(alice), TerminalSnapshotPayload.class).isEmpty(), "pas de resynchro");
                    helper.assertTrue(of(drain(bob), TerminalSnapshotPayload.class).isEmpty(), "Bob reçoit encore");
                    alice.discard(); // comme une déconnexion : l'entité disparaît
                })
                .thenIdle(2)
                .thenExecute(() -> {
                    helper.assertValueEqual(setup.terminal.watcherCount(), 0, "abonnés");
                    remove(helper, alice, bob);
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void terminalLimitsRates(GameTestHelper helper) {
        Setup setup = place(helper);
        ServerPlayer player = player(helper, setup.pos);
        watch(player, setup.pos);
        int watches = 1;
        for (int i = 0; i < 1_000; i++) {
            type(player, setup.pos, "0123456789012345678901234567890123456789012345678901234567890123");
            TerminalPayloadHandlers.control(player,
                    new ComputerControlPayload(setup.pos, Computer.Control.STEP));
            watches += watch(player, setup.pos) ? 1 : 0;
        }
        helper.assertValueEqual(setup.host.typed.length(), 512, "octets en une rafale");
        helper.assertValueEqual(setup.host.controls.size(), 10, "commandes en une rafale");
        helper.assertValueEqual(watches, 6, "abonnements en une rafale");
        drain(player);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    int statuses = of(drain(player), ComputerStatusPayload.class).size();
                    helper.assertTrue(statuses >= 4 && statuses <= 6, "états en 2 s : " + statuses);
                    helper.assertTrue(helper.getBlockState(TERMINAL).getValue(TerminalBlock.LIT), "éteint");
                    remove(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void terminalIgnoresHostAtItsFrontAndSavesItsScreen(GameTestHelper helper) {
        Setup setup = place(helper);
        setup.terminal.receive(setup.pos.south(), "garde-moi \u001B[1".getBytes(StandardCharsets.ISO_8859_1));
        byte[] screen = setup.terminal.screen().save();
        CompoundTag tag = setup.terminal.saveCustomOnly(helper.getLevel().registryAccess());
        TerminalBlockEntity copy = new TerminalBlockEntity(setup.pos, setup.terminal.getBlockState());
        GridTestKit.load(helper, copy, tag);
        helper.assertTrue(Arrays.equals(copy.screen().save(), screen), "écran perdu à la sauvegarde");

        setup.terminal.setHostLookup(at -> at.equals(setup.pos.north()) ? Optional.of(setup.host)
                : Optional.empty());
        helper.assertTrue(setup.terminal.host().isEmpty(), "ordinateur accolé à l'écran");
        setup.terminal.receive(setup.pos.north(), "non".getBytes(StandardCharsets.ISO_8859_1));
        helper.assertTrue(Arrays.equals(setup.terminal.screen().save(), screen), "reçu par l'avant");
        helper.succeed();
    }

    /** Seul l'ordinateur que {@code host()} désigne écrit : jamais celui de devant, ni un second. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void terminalOnlyListensToItsHost(GameTestHelper helper) {
        BlockPos at = new BlockPos(3, 2, 3);
        helper.setBlock(at, ModBlocks.TERMINAL.get().defaultBlockState()
                .setValue(TerminalBlock.FACING, Direction.NORTH));
        TerminalBlockEntity terminal = helper.getBlockEntity(at);
        BlockPos pos = helper.absolutePos(at);
        ChassisBlockEntity front = ComputerTestKit.place(helper, at.north());
        ChassisBlockEntity behind = ComputerTestKit.place(helper, at.south());
        send(terminal, front, "devant");
        helper.assertValueEqual(terminal.screen().line(0), "", "châssis de devant");
        send(terminal, behind, "derrière");
        helper.assertValueEqual(terminal.screen().line(0), "derrière", "châssis de derrière");

        // Deux ordinateurs valables : le premier dans l'ordre des directions, ici celui du dessous.
        ChassisBlockEntity below = ComputerTestKit.place(helper, at.below());
        helper.assertTrue(terminal.host().orElse(null) == below, "hôte : " + terminal.host());
        send(terminal, behind, " non");
        send(terminal, below, "+dessous");
        helper.assertValueEqual(terminal.screen().line(0), "derrière+dessous", "deux châssis");
        helper.assertTrue(pos.below().equals(below.getBlockPos()), "position");
        helper.succeed();
    }

    private static void send(TerminalBlockEntity terminal, ChassisBlockEntity from, String text) {
        terminal.receive(from.getBlockPos(), text.getBytes(StandardCharsets.UTF_8));
    }

    // ---- Envois ----------------------------------------------------------------------

    private static ItemStack holdTape(ServerPlayer player) {
        ItemStack tape = ModItems.PROGRAM_TAPE.toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, tape);
        return tape;
    }

    private static Optional<UploadResultPayload> chunk(ServerPlayer player, BlockPos pos, BlobStore store,
                                                       boolean source, byte[] file, int offset) {
        int end = Math.min(file.length, offset + 16 * 1024);
        return TerminalPayloadHandlers.upload(player, new UploadChunkPayload(pos, InteractionHand.MAIN_HAND,
                "essai§c", source, file.length, offset, Arrays.copyOfRange(file, offset, end)), store);
    }

    /** Envoie un fichier entier ; @return la réponse immédiate, s'il y en a une */
    private static Optional<UploadResultPayload> send(ServerPlayer player, BlockPos pos, BlobStore store,
                                                      boolean source, byte[] file) {
        Optional<UploadResultPayload> reply = Optional.empty();
        for (int offset = 0; offset < file.length && reply.isEmpty(); offset += 16 * 1024) {
            reply = chunk(player, pos, store, source, file, offset);
        }
        return reply;
    }

    private static BlobStore smallStore(long quota) {
        try {
            return new BlobStore(Files.createTempDirectory("blobs"), quota, quota, System::currentTimeMillis);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Écrit « OK> », puis renvoie chaque octet reçu. */
    private static final String ECHO = """
            .equ PERIPH, 0xF0000000
                li   t0, PERIPH
                li   a0, 'O'
                sw   a0, 0x10(t0)
                li   a0, 'K'
                sw   a0, 0x10(t0)
                li   a0, '>'
                sw   a0, 0x10(t0)
            attente:
                lw   a1, 0x14(t0)       # bit 8 : un octet est arrivé
                andi a2, a1, 0x100
                beqz a2, attente
                andi a1, a1, 0xff
                sw   a1, 0x10(t0)
                sw   zero, 0x14(t0)     # octet suivant
                j    attente
            """;

    /**
     * De bout en bout, avec un vrai châssis : le texte envoyé par le terminal est assemblé par le serveur sur
     * la bande, gravé sur une carte ROM, et le programme dialogue avec le joueur.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 400)
    public static void programTypedAtTheTerminalTalksBack(GameTestHelper helper) {
        BlockPos chassisPos = new BlockPos(3, 2, 4);
        BlockPos terminalPos = chassisPos.above();
        helper.setBlock(terminalPos, ModBlocks.TERMINAL.get());
        TerminalBlockEntity terminal = helper.getBlockEntity(terminalPos);
        BlockPos pos = helper.absolutePos(terminalPos);
        ServerPlayer player = player(helper, pos);
        ItemStack tape = holdTape(player);
        watch(player, pos);
        BlobStore store = BlobStore.get(helper.getLevel().getServer());
        send(player, pos, store, true, ECHO.getBytes(StandardCharsets.UTF_8));
        MachineBlockEntity burner = MachineGameTests.place(helper, ModBlocks.ROM_BURNER.get(), 24);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(tape.has(ModDataComponents.PROGRAM), "pas assemblé"))
                .thenExecute(() -> SiliconGameTests.fill(burner, ComputerTestKit.memoryCard(helper,
                        ModItems.ROM_CARD.toStack(), MacroKind.ROM), tape.copy()))
                .thenWaitUntil(() -> helper.assertValueEqual(burner.status(), MachineStatus.WORKING, "graveur"))
                .thenExecute(() -> SiliconGameTests.setProgress(helper, burner, 1.0e9))
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, burner, ModItems.ROM_CARD.get()))
                .thenExecute(() -> {
                    ChassisBlockEntity chassis = ComputerTestKit.place(helper, chassisPos);
                    BoardTestKit.power(helper, chassisPos);
                    ComputerTestKit.fill(helper, chassis);
                    chassis.items().setStackInSlot(3, MachineGameTests.output(burner).copy());
                    drain(player);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(terminal.screen().line(0), "OK>", "accueil"))
                .thenExecute(() -> helper.assertTrue(type(player, pos, "x"), "touche refusée"))
                .thenWaitUntil(() -> helper.assertValueEqual(terminal.screen().line(0), "OK>x", "écho"))
                .thenIdle(12)
                .thenExecute(() -> {
                    List<CustomPacketPayload> received = drain(player);
                    StringBuilder seen = new StringBuilder();
                    of(received, TerminalOutputPayload.class)
                            .forEach(output -> seen.append(new String(output.data(), StandardCharsets.ISO_8859_1)));
                    helper.assertValueEqual(seen.toString(), "OK>x", "octets reçus par le joueur");
                    helper.assertTrue(of(received, ComputerStatusPayload.class).stream()
                            .anyMatch(status -> status.connected() && status.monitor().isPresent()), "pas d'état");
                    helper.assertTrue(helper.getBlockState(terminalPos).getValue(TerminalBlock.LIT), "éteint");
                    remove(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void serverAssemblesTheSourceItself(GameTestHelper helper) {
        Setup setup = place(helper);
        BlobStore store = BlobStore.get(helper.getLevel().getServer());
        ServerPlayer player = player(helper, setup.pos);
        ItemStack tape = holdTape(player);
        watch(player, setup.pos);
        String source = "start:\n    li a0, 42\n    j start\n";
        String wrong = "    li a0, 42\n    frobnicate\n";
        helper.assertTrue(send(player, setup.pos, store, true, source.getBytes(StandardCharsets.UTF_8)).isEmpty(),
                "refusé");
        List<CustomPacketPayload> received = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(tape.has(ModDataComponents.PROGRAM), "pas assemblé"))
                .thenExecute(() -> {
                    BlobRef program = tape.get(ModDataComponents.PROGRAM);
                    helper.assertValueEqual(program.name(), "essaic", "nom nettoyé");
                    helper.assertTrue(Arrays.equals(store.read(program).orElseThrow(),
                            Assembler.assemble(source).image()), "image");
                    helper.assertTrue(TerminalPayloadHandlers.requestSource(player,
                            new RequestSourcePayload(setup.pos, InteractionHand.MAIN_HAND), store)
                            .map(reply -> new String(reply.utf8(), StandardCharsets.UTF_8))
                            .equals(Optional.of(source)), "texte non rendu");
                    drain(player);
                    send(player, setup.pos, store, true, wrong.getBytes(StandardCharsets.UTF_8));
                    // La source est à l'abri tout de suite, et l'ancien programme a disparu.
                    helper.assertTrue(!tape.has(ModDataComponents.PROGRAM)
                            && store.read(tape.get(ModDataComponents.SOURCE)).isPresent(), "bande incohérente");
                })
                .thenWaitUntil(() -> {
                    received.addAll(drain(player));
                    helper.assertTrue(!of(received, UploadResultPayload.class).isEmpty(), "pas de réponse");
                })
                .thenExecute(() -> {
                    UploadResultPayload result = of(received, UploadResultPayload.class).getFirst();
                    helper.assertTrue(result.status() == UploadResultPayload.Status.SOURCE_ERRORS
                            && result.errors() == 1 && !tape.has(ModDataComponents.PROGRAM), "réponse : " + result);
                    remove(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void binariesAreReadByTheServer(GameTestHelper helper) {
        Setup setup = place(helper);
        BlobStore store = BlobStore.get(helper.getLevel().getServer());
        ServerPlayer player = player(helper, setup.pos);
        ItemStack tape = holdTape(player);
        watch(player, setup.pos);

        byte[] raw = new byte[40_001]; // trois morceaux
        Arrays.fill(raw, (byte) 0x13);
        UploadResultPayload done = send(player, setup.pos, store, false, raw).orElseThrow();
        helper.assertTrue(done.status() == UploadResultPayload.Status.OK && done.bytes() == 40_004,
                "réponse : " + done);
        BlobRef program = tape.get(ModDataComponents.PROGRAM);
        helper.assertTrue(program != null && program.size() == 40_004, "programme : " + program);

        byte[] elf = {0x7F, 'E', 'L', 'F', 2, 1, 1, 0};
        UploadResultPayload refused = send(player, setup.pos, store, false, elf).orElseThrow();
        helper.assertTrue(refused.status() == UploadResultPayload.Status.INVALID
                && refused.reason().equals("truncated"), "réponse : " + refused);
        helper.assertTrue(program.equals(tape.get(ModDataComponents.PROGRAM)), "bande modifiée");
        // Un texte qui n'est pas de l'UTF-8.
        helper.assertTrue(send(player, setup.pos, store, true, new byte[] {(byte) 0xC3}).orElseThrow().status()
                == UploadResultPayload.Status.INVALID, "octets acceptés comme texte");
        remove(helper, player);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void uploadsAreBounded(GameTestHelper helper) {
        Setup setup = place(helper);
        ServerPlayer player = player(helper, setup.pos);
        ItemStack tape = holdTape(player);
        watch(player, setup.pos);
        BlobStore tiny = smallStore(100);

        // Quota atteint : la bande reste telle quelle.
        helper.assertTrue(send(player, setup.pos, tiny, false, new byte[104]).orElseThrow().status()
                == UploadResultPayload.Status.STORE_FULL, "quota ignoré");
        helper.assertTrue(send(player, setup.pos, tiny, true, "nop\n".repeat(40).getBytes()).orElseThrow()
                .status() == UploadResultPayload.Status.STORE_FULL, "quota ignoré (texte)");
        helper.assertTrue(!tape.has(ModDataComponents.PROGRAM) && !tape.has(ModDataComponents.SOURCE),
                "bande écrite malgré le quota");

        // Taille annoncée trop grande : refusée avant toute allocation.
        UploadResultPayload huge = TerminalPayloadHandlers.upload(player, new UploadChunkPayload(setup.pos,
                InteractionHand.MAIN_HAND, "x", false, Integer.MAX_VALUE, 0, new byte[4]), tiny).orElseThrow();
        helper.assertTrue(huge.status() == UploadResultPayload.Status.INVALID, "taille acceptée : " + huge);

        // Sans bande.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertTrue(send(player, setup.pos, tiny, false, new byte[4]).orElseThrow().status()
                == UploadResultPayload.Status.NO_TAPE, "écrit sans bande");

        // Un morceau vide est ignoré sans réponse.
        helper.assertTrue(TerminalPayloadHandlers.upload(player, new UploadChunkPayload(setup.pos,
                InteractionHand.MAIN_HAND, "x", false, 4, 0, new byte[0]), tiny).isEmpty(), "morceau vide");

        // Envois trop rapprochés : la cinquième demande est repoussée.
        holdTape(player);
        helper.assertTrue(send(player, setup.pos, tiny, false, new byte[4]).orElseThrow().status()
                == UploadResultPayload.Status.REFUSED, "pas de limite");
        remove(helper, player);
        helper.succeed();
    }

    /** Un fichier entier livré d'un coup, horloge arrêtée : rien n'est perdu après un à-coup du réseau. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void uploadsSurviveABurst(GameTestHelper helper) {
        Setup setup = place(helper);
        ServerPlayer player = player(helper, setup.pos);
        holdTape(player);
        watch(player, setup.pos);
        AtomicLong clock = new AtomicLong(1_000_000);
        player.getData(ModAttachments.TERMINAL_SESSION).setUploadClock(clock::get);
        BlobStore store = smallStore(100);
        byte[] file = new byte[BlobStore.MAX_BLOB_BYTES];

        // Le dernier morceau répond : le fichier est arrivé en entier (et il est trop gros pour une ROM).
        UploadResultPayload reply = send(player, setup.pos, store, false, file).orElseThrow();
        helper.assertTrue(reply.reason().equals("too_large"), "réponse : " + reply);
        // La réserve est vide : le premier morceau d'un second fichier est ignoré, puis passe 50 ms plus tard.
        byte[] small = new byte[16 * 1024];
        helper.assertTrue(chunk(player, setup.pos, store, false, small, 0).isEmpty(), "réserve infinie");
        clock.addAndGet(50);
        helper.assertTrue(chunk(player, setup.pos, store, false, small, 0).isPresent(), "réserve non remplie");
        remove(helper, player);
        helper.succeed();
    }

    /** Un programme effacé du serveur : l'éditeur le dit et le graveur de ROM ne grave rien. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 100)
    public static void lostProgramsAreReported(GameTestHelper helper) {
        Setup setup = place(helper);
        ServerPlayer player = player(helper, setup.pos);
        ItemStack tape = holdTape(player);
        watch(player, setup.pos);
        BlobRef gone = new BlobRef("0".repeat(64), 16, "perdu");
        tape.set(ModDataComponents.SOURCE, gone);
        tape.set(ModDataComponents.PROGRAM, gone);
        SourceTextPayload reply = TerminalPayloadHandlers.requestSource(player,
                new RequestSourcePayload(setup.pos, InteractionHand.MAIN_HAND),
                BlobStore.get(helper.getLevel().getServer())).orElseThrow();
        helper.assertTrue(reply.missing() && reply.utf8().length == 0, "texte disparu non signalé");
        remove(helper, player);
        MachineBlockEntity burner = MachineGameTests.place(helper, ModBlocks.ROM_BURNER.get(), 24);
        SiliconGameTests.fill(burner,
                ComputerTestKit.memoryCard(helper, ModItems.ROM_CARD.toStack(), MacroKind.ROM), tape.copy());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(burner.status(), MachineStatus.PROGRAM_MISSING, "état"))
                .thenExecute(() -> helper.assertTrue(MachineGameTests.output(burner).isEmpty(), "gravé"))
                .thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void uploadsCanBeInterrupted(GameTestHelper helper) {
        Setup setup = place(helper);
        BlobStore store = BlobStore.get(helper.getLevel().getServer());
        ServerPlayer player = player(helper, setup.pos);
        ServerPlayer other = player(helper, setup.pos);
        ItemStack tape = holdTape(player);
        ItemStack otherTape = holdTape(other);
        watch(player, setup.pos);
        watch(other, setup.pos);
        byte[] file = new byte[40_000];
        byte[] small = {0x13, 0, 0, 0};

        helper.assertTrue(chunk(player, setup.pos, store, false, file, 0).isEmpty(), "premier morceau");
        // Un second envoi du même joueur ne remplace pas le premier.
        helper.assertTrue(chunk(player, setup.pos, store, false, small, 0).orElseThrow().status()
                == UploadResultPayload.Status.BUSY, "deux envois");
        // Celui d'un autre joueur ne le dérange pas.
        helper.assertTrue(send(other, setup.pos, store, false, small).orElseThrow().status()
                == UploadResultPayload.Status.OK && otherTape.has(ModDataComponents.PROGRAM), "autre joueur");
        helper.assertTrue(chunk(player, setup.pos, store, false, file, 16 * 1024).isEmpty(), "suite");
        // Fermer l'écran abandonne l'envoi : le dernier morceau est ignoré.
        TerminalPayloadHandlers.watch(player, new WatchTerminalPayload(setup.pos, false));
        helper.assertTrue(chunk(player, setup.pos, store, false, file, 32 * 1024).isEmpty(), "après abandon");
        watch(player, setup.pos);
        helper.assertTrue(chunk(player, setup.pos, store, false, file, 32 * 1024).isEmpty(), "morceau orphelin");
        helper.assertTrue(!tape.has(ModDataComponents.PROGRAM), "bande écrite par un envoi abandonné");
        // Un morceau qui saute : refusé.
        chunk(player, setup.pos, store, false, file, 0);
        helper.assertTrue(chunk(player, setup.pos, store, false, file, 32 * 1024).orElseThrow().status()
                == UploadResultPayload.Status.REFUSED, "trou accepté");
        // Un envoi qui n'avance plus est libéré.
        chunk(player, setup.pos, store, false, file, 0);
        helper.assertTrue(player.getData(ModAttachments.TERMINAL_SESSION).upload() != null, "pas d'envoi");
        helper.runAfterDelay(215, () -> {
            helper.assertTrue(player.getData(ModAttachments.TERMINAL_SESSION).upload() == null, "pas expiré");
            remove(helper, player, other);
            helper.succeed();
        });
    }

    // ---- Débogueur -----------------------------------------------------------------

    /** Compte jusqu'à 3, s'arrête sur un EBREAK, puis met 5 dans s1. */
    private static final String COUNT_AND_BREAK = """
                li   s0, 0
            boucle:
                addi s0, s0, 1
                li   t0, 3
                beq  s0, t0, pause
                j    boucle
            pause:
                ebreak
                li   s1, 5
            fin:
                j    fin
            """;

    private static boolean debug(ServerPlayer player, BlockPos pos, DebuggerPayload.Action action, int address,
                                 String target) {
        return TerminalPayloadHandlers.debug(player, new DebuggerPayload(pos, action, address, target));
    }

    private static int register(ChassisBlockEntity chassis, int index) {
        return chassis.monitor().map(monitor -> monitor.registers().get(index)).orElse(-1);
    }

    private static boolean stoppedOn(ChassisBlockEntity chassis, CpuTrap.Cause cause) {
        return chassis.monitor().flatMap(Monitor::stop).equals(Optional.of(cause));
    }

    /**
     * Du texte au point d'arrêt : le serveur range les étiquettes sur la bande, le graveur les copie, le
     * débogueur pose un point d'arrêt par son nom, et il survit à un rechargement.
     */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 600)
    public static void debuggerStopsResumesAndIsSaved(GameTestHelper helper) {
        BlockPos chassisPos = new BlockPos(3, 2, 4);
        BlockPos terminalPos = chassisPos.above();
        helper.setBlock(terminalPos, ModBlocks.TERMINAL.get());
        BlockPos pos = helper.absolutePos(terminalPos);
        ServerPlayer player = player(helper, pos);
        ItemStack tape = holdTape(player);
        helper.assertTrue(!debug(player, pos, DebuggerPayload.Action.OPEN, 0, ""), "débogué sans regarder");
        watch(player, pos);
        BlobStore store = BlobStore.get(helper.getLevel().getServer());
        send(player, pos, store, true, COUNT_AND_BREAK.getBytes(StandardCharsets.UTF_8));
        MachineBlockEntity burner = MachineGameTests.place(helper, ModBlocks.ROM_BURNER.get(), 24);
        ChassisBlockEntity[] chassis = new ChassisBlockEntity[1];
        int loop = 4;
        List<CustomPacketPayload> received = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(tape.has(ModDataComponents.SYMBOLS), "sans étiquettes"))
                .thenExecute(() -> SiliconGameTests.fill(burner, ComputerTestKit.memoryCard(helper,
                        ModItems.ROM_CARD.toStack(), MacroKind.ROM), tape.copy()))
                .thenWaitUntil(() -> helper.assertValueEqual(burner.status(), MachineStatus.WORKING, "graveur"))
                .thenExecute(() -> SiliconGameTests.setProgress(helper, burner, 1.0e9))
                .thenWaitUntil(() -> MachineGameTests.assertOutput(helper, burner, ModItems.ROM_CARD.get()))
                .thenExecute(() -> {
                    chassis[0] = ComputerTestKit.place(helper, chassisPos);
                    BoardTestKit.power(helper, chassisPos);
                    ComputerTestKit.fill(helper, chassis[0]);
                    chassis[0].items().setStackInSlot(3, MachineGameTests.output(burner).copy());
                })
                .thenWaitUntil(() -> helper.assertTrue(stoppedOn(chassis[0], CpuTrap.Cause.EBREAK), "EBREAK"))
                .thenExecute(() -> {
                    helper.assertValueEqual(register(chassis[0], 8), 3, "s0");
                    helper.assertTrue(TerminalPayloadHandlers.control(player,
                            new ComputerControlPayload(pos, Computer.Control.RUN)), "Marche refusée");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(register(chassis[0], 9), 5, "reprise après EBREAK"))
                .thenExecute(() -> {
                    helper.assertValueEqual(register(chassis[0], 8), 3, "registres intacts");
                    helper.assertTrue(debug(player, pos, DebuggerPayload.Action.BREAKPOINT, 0, "boucle"),
                            "étiquette inconnue");
                    helper.assertTrue(!debug(player, pos, DebuggerPayload.Action.BREAKPOINT, 0, "nulle_part"),
                            "étiquette inventée acceptée");
                    TerminalPayloadHandlers.control(player, new ComputerControlPayload(pos, Computer.Control.RESET));
                    drain(player);
                })
                .thenWaitUntil(() -> helper.assertTrue(stoppedOn(chassis[0], CpuTrap.Cause.BREAKPOINT),
                        "point d'arrêt non atteint"))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertValueEqual(chassis[0].monitor().orElseThrow().pc(), loop, "pc");
                    helper.assertValueEqual(register(chassis[0], 8), 0, "s0 avant l'instruction");
                    received.addAll(drain(player));
                    DebugStatePayload state = of(received, DebugStatePayload.class).getLast();
                    helper.assertValueEqual(state.state().view().breakpoints(), List.of(loop), "points d'arrêt");
                    helper.assertTrue(state.state().labels().contains(new SymbolTable.Entry(loop, "boucle")),
                            "étiquettes : " + state.state().labels());
                    FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
                    DebugStatePayload.STREAM_CODEC.encode(buffer, state);
                    DebugStatePayload copy = DebugStatePayload.STREAM_CODEC.decode(buffer);
                    helper.assertTrue(copy.state().view().code().equals(state.state().view().code())
                            && copy.state().labels().equals(state.state().labels())
                            && Arrays.equals(copy.state().view().memory(), state.state().view().memory())
                            && !buffer.isReadable(), "paquet relu différemment");
                    CompoundTag tag = chassis[0].saveWithFullMetadata(helper.getLevel().registryAccess());
                    GridTestKit.load(helper, chassis[0], tag);
                })
                .thenWaitUntil(() -> helper.assertTrue(stoppedOn(chassis[0], CpuTrap.Cause.BREAKPOINT),
                        "arrêt perdu au rechargement"))
                .thenExecute(() -> TerminalPayloadHandlers.control(player,
                        new ComputerControlPayload(pos, Computer.Control.RUN)))
                .thenWaitUntil(() -> helper.assertTrue(register(chassis[0], 8) == 1
                        && stoppedOn(chassis[0], CpuTrap.Cause.BREAKPOINT), "point d'arrêt perdu : "
                        + register(chassis[0], 8)))
                .thenExecute(() -> {
                    drain(player);
                    // Trois de plus tiennent, pas un cinquième, même avant le calcul suivant.
                    for (int address = 0x100; address < 0x10C; address += 4) {
                        helper.assertTrue(debug(player, pos, DebuggerPayload.Action.BREAKPOINT, address, ""),
                                "point refusé");
                    }
                    helper.assertTrue(!debug(player, pos, DebuggerPayload.Action.BREAKPOINT, 0x10C, ""),
                            "cinquième accepté");
                    helper.assertTrue(debug(player, pos, DebuggerPayload.Action.CODE, 0x40, ""), "vue refusée");
                    received.clear();
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    received.addAll(drain(player));
                    helper.assertTrue(of(received, DebugNoticePayload.class).stream().anyMatch(
                            refused -> refused.notice() == DebugNoticePayload.Notice.TOO_MANY_BREAKPOINTS),
                            "refus muet");
                    helper.assertTrue(!of(received, DebugStatePayload.class).getLast().state().followsPc(),
                            "vue non déplacée");
                    // Rouvert seul : la vue suit de nouveau pc.
                    debug(player, pos, DebuggerPayload.Action.CLOSE, 0, "");
                    debug(player, pos, DebuggerPayload.Action.OPEN, 0, "");
                    received.clear();
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    received.addAll(drain(player));
                    helper.assertTrue(of(received, DebugStatePayload.class).getLast().state().followsPc(),
                            "vue restée ailleurs");
                })
                .thenExecute(() -> {
                    // Trop loin : ni pose, ni réception.
                    player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 30.5);
                    helper.assertTrue(!debug(player, pos, DebuggerPayload.Action.BREAKPOINT, loop, ""),
                            "débogué de trop loin");
                    player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
                    watch(player, pos);
                })
                // Ce qui était déjà en route arrive ; ensuite, le débogueur n'ayant pas été rouvert, le
                // terminal n'envoie plus que l'état.
                .thenIdle(2)
                .thenExecute(() -> drain(player))
                .thenIdle(12)
                .thenExecute(() -> {
                    List<CustomPacketPayload> later = drain(player);
                    helper.assertTrue(of(later, DebugStatePayload.class).isEmpty(), "envoi non demandé");
                    helper.assertTrue(!of(later, ComputerStatusPayload.class).isEmpty(), "pas d'état");
                    remove(helper, player);
                })
                .thenSucceed();
    }
}
