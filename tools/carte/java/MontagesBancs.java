package eu.teovidal.siliciumcraft.gametest;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import eu.teovidal.siliciumcraft.block.BenchStatus;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlockEntity;
import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.challenge.ChallengeService;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.network.AudioReportPayload;
import eu.teovidal.siliciumcraft.network.BenchReportPayload;
import eu.teovidal.siliciumcraft.network.ChallengePayloadHandlers;
import eu.teovidal.siliciumcraft.network.ChallengeResultPayload;
import eu.teovidal.siliciumcraft.network.OpenChallengesPayload;
import eu.teovidal.siliciumcraft.network.OpenEditorPayload;
import eu.teovidal.siliciumcraft.network.OpenLogicEditorPayload;
import eu.teovidal.siliciumcraft.network.SaveDesignPayload;
import eu.teovidal.siliciumcraft.network.SaveLogicPayload;
import eu.teovidal.siliciumcraft.network.ServerPayloadHandlers;
import eu.teovidal.siliciumcraft.network.SubmitChallengePayload;
import eu.teovidal.siliciumcraft.progression.BenchService;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.audio.example.ModuleExample;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.reference.AnalogPen;
import eu.teovidal.siliciumcraft.sim.challenge.reference.References;
import eu.teovidal.siliciumcraft.sim.curves.BodeSettings;
import eu.teovidal.siliciumcraft.sim.curves.CurveCalculation;
import eu.teovidal.siliciumcraft.sim.curves.CurveRequest;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult;
import eu.teovidal.siliciumcraft.sim.curves.SweepSettings;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import eu.teovidal.siliciumcraft.sim.schematic.CircuitExtractor;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSession;
import eu.teovidal.siliciumcraft.sim.schematic.PreviewSnapshot;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.Technology;
import eu.teovidal.siliciumcraft.sim.schematic.TimeBase;
import eu.teovidal.siliciumcraft.sim.scope.Measurements;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Établis et bancs de test : électronique, logique, invention, certification, défis.
 *
 * <p>La vérification fait entrer sur le serveur un joueur sans client (comme {@link MockPlayers}), en survie, qui prend
 * les objets dans le coffre du montage, clique sur les blocs et lit les paquets que le serveur lui envoie. Les seuls
 * gestes d'écran simulés sont ceux des boutons « Enregistrer » et « Essayer » : la méthode serveur du paquet est appelée.
 * Les instruments de l'éditeur (Bode, Courbes, Oscillo) tournent chez le client : on lance ici les mêmes classes de
 * {@code sim}, avec leurs réglages d'office.
 */
final class MontagesBancs implements FamilleDeMontages {

    /** Passe-bas : f = 1 / (2π·R·C), environ 995 Hz. */
    private static final double RC_OHM = 1.6e3;
    private static final double RC_F = 1.0e-7;
    private static final double ZENER_V = 5.1;
    /** Astable : f ≈ 1 / (2·ln 2·R·C), environ 720 Hz. */
    private static final double ASTABLE_BASE_OHM = 1.0e4;
    private static final double ASTABLE_F = 1.0e-7;
    /** Simulé avant de mesurer l'astable, en secondes. */
    private static final double SCOPE_S = 0.02;
    /** Ralentit le sprint pendant qu'un calcul tourne sur un autre fil, en millisecondes par tick. */
    private static final long WAIT_MS = 5;
    /** Au-delà, on ne ralentit plus : le calcul attendu ne viendra pas, en secondes. */
    private static final double PATIENCE_S = 60;

    /** Où en est la preuve d'un montage. */
    private static final class Proof {
        private ServerPlayer player;
        private int step;
        private boolean done;
        private boolean curvesOk;
        private long startedNs;
        private PreviewSession scope;
        private final StringBuilder notes = new StringBuilder();

        private void note(String text) {
            notes.append(" · ").append(text);
        }
    }

    private final Map<String, Proof> proofs = new HashMap<>();
    private LogicDesign cpu;

    @Override
    public String nom() {
        return "bancs";
    }

    @Override
    public String titre() {
        return "établis et bancs de test";
    }

    // ---- Objets des coffres ------------------------------------------------------------------------------

    @Override
    public Optional<ItemStack> objet(String nom) {
        return Optional.ofNullable(switch (nom) {
            case "banc_rc" -> plan("Filtre RC (Bode)", rc());
            case "banc_zener" -> plan("Diode Zener (Courbes)", zener());
            case "banc_astable" -> plan("Astable (Oscillo)", astable());
            case "banc_non" -> plan("NON", inverter("NON", "pmos"));
            case "banc_non_rate" -> plan("NON ratée (refusée)", inverter("NON ratée", "nmos"));
            case "banc_nand" -> plan("NAND", nand());
            case "banc_module" -> plan("Oscillateur (module)", module());
            case "banc_vierge" -> named("Plan logique vierge", ModItems.LOGIC_PLAN.toStack());
            case "banc_cpu" -> named("Processeur RV32I (certifié)", SiliconGameTests.plan(cpu()));
            case "banc_cpu_rate" -> named("Processeur vide (refusé)",
                    SiliconGameTests.plan(CertificationTestKit.inert("VIDE")));
            case "banc_additionneur" -> logicChallenge("Additionneur complet (réussi)", "full_adder");
            case "banc_passe_bas" -> plan("Passe-bas (réussi)", reference("low_pass"));
            case "banc_tension" -> plan("Référence 3,3 V (réussi)", reference("voltage_reference"));
            case "banc_passe_bas_rate" -> plan("Passe-bas trop lent (raté)", slowLowPass());
            default -> null;
        });
    }

    private static ItemStack named(String name, ItemStack stack) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private static ItemStack plan(String name, SchematicDesign design) {
        ItemStack stack = ModItems.SCHEMATIC_PLAN.toStack();
        stack.set(ModDataComponents.SCHEMATIC, design);
        return named(name, stack);
    }

    private static ItemStack logicChallenge(String name, String id) {
        return named(name, SiliconGameTests.plan(References.logic(ChallengeCatalog.find(id).orElseThrow())));
    }

    private static SchematicDesign reference(String id) {
        return References.analog(ChallengeCatalog.find(id).orElseThrow()).withName(id);
    }

    /** Le passe-bas de référence avec un condensateur dix fois trop gros : coupure vers 100 Hz. */
    private static SchematicDesign slowLowPass() {
        return new AnalogPen(Technology.AUDIO).resistor("R1", RC_OHM, "IN", "OUT")
                .capacitor("C1", 10 * RC_F, "OUT", "GND").design().withName("low_pass lent");
    }

    private static SchematicDesign rc() {
        SchematicDesign design = new AnalogPen(Technology.CMOS)
                .part("sine_source", "V1", Map.of("offset", 0.0, "amplitude", 1.0, "frequency", 1.0e3), "E", "GND")
                .resistor("R1", RC_OHM, "E", "S")
                .capacitor("C1", RC_F, "S", "GND")
                .design();
        return probed(design.withName("Filtre RC"), "R1:0", "R1:1");
    }

    private static SchematicDesign zener() {
        SchematicDesign design = new AnalogPen(Technology.CMOS)
                .part("dc_source", "V1", Map.of("volts", 10.0), "E", "GND")
                .resistor("R1", 330.0, "E", "K")
                .zener("DZ1", ZENER_V, "GND", "K")
                .design();
        return probed(design.withName("Zener 5,1 V"), "R1:1");
    }

    private static SchematicDesign astable() {
        SchematicDesign design = new AnalogPen(Technology.CMOS)
                .resistor("R1", 1.0e3, "VCC", "QA")
                .resistor("R2", ASTABLE_BASE_OHM, "VCC", "BA")
                .resistor("R3", ASTABLE_BASE_OHM, "VCC", "BB")
                .resistor("R4", 1.0e3, "VCC", "QB")
                .capacitor("C1", ASTABLE_F, "QA", "BB")
                .capacitor("C2", ASTABLE_F, "QB", "BA")
                .npn("Q1", "QA", "BA", "GND")
                .npn("Q2", "QB", "BB", "GND")
                .design();
        return probed(design.withName("Astable"), "R4:1", "R1:1");
    }

    /** Pose une sonde sur des broches, écrites {@code "repère:numéro"} à partir de 0. */
    private static SchematicDesign probed(SchematicDesign design, String... pins) {
        List<GridPoint> probes = new ArrayList<>();
        for (String pin : pins) {
            String[] part = pin.split(":");
            Part found = design.parts().stream().filter(each -> each.ref().equals(part[0])).findFirst().orElseThrow();
            probes.add(found.positionOf(ComponentCatalog.find(found.kind()).orElseThrow().pins()
                    .get(Integer.parseInt(part[1]))));
        }
        return new SchematicDesign(design.name(), design.family(), design.parts(), design.wires(), probes);
    }

    private static Part part(String kind, int x, int y, String ref) {
        return new Part(kind, x, y, Orientation.R0, ref, Map.of());
    }

    private static WireSegment wire(int x1, int y1, int x2, int y2) {
        return new WireSegment(x1, y1, x2, y2);
    }

    /** L'inverseur CMOS des GameTests du banc ; avec un NMOS à la place du PMOS, il ne monte plus à VCC. */
    private static SchematicDesign inverter(String name, String top) {
        return SchematicDesign.EMPTY.withName(name)
                .withParts(List.of(part(top, 0, 0, "M1"), part("nmos", 0, 6, "M2"), part("supply", 1, -2, "VCC1"),
                        part("ground", 1, 8, "GND1"), part("input", -2, 3, "A"), part("output", 1, 3, "Y")))
                .withWires(List.of(wire(-2, 0, -2, 3), wire(-2, 3, -2, 6), wire(1, 2, 1, 3), wire(1, 3, 1, 4)));
    }

    /** NAND CMOS : deux PMOS en parallèle vers VCC, deux NMOS en série vers la masse. */
    private static SchematicDesign nand() {
        return SchematicDesign.EMPTY.withName("NAND")
                .withParts(List.of(part("pmos", 0, 0, "M1"), part("pmos", 8, 0, "M2"),
                        part("nmos", 8, 8, "M3"), part("nmos", 8, 12, "M4"),
                        part("supply", 1, -2, "VCC1"), part("supply", 9, -2, "VCC2"), part("ground", 9, 14, "GND1"),
                        part("input", -5, 0, "A"), part("input", -5, 12, "B"), part("output", 11, 4, "Y")))
                .withWires(List.of(
                        // A : grilles de M1 et M3.
                        wire(-5, 0, -4, 0), wire(-4, 0, -2, 0), wire(-4, 0, -4, 8), wire(-4, 8, 6, 8),
                        // B : grilles de M2 et M4.
                        wire(-5, 12, 4, 12), wire(4, 12, 6, 12), wire(4, 0, 4, 12), wire(4, 0, 6, 0),
                        // Sortie : drains des deux PMOS et du NMOS du haut.
                        wire(1, 2, 1, 4), wire(1, 4, 9, 4), wire(9, 2, 9, 4), wire(9, 4, 9, 6), wire(9, 4, 11, 4)));
    }

    private static SchematicDesign module() {
        return ModuleExample.RELAXATION.design().withName("Oscillateur à relaxation");
    }

    /** Le processeur des GameTests, {@code CpuDesign.buildCompact()} tel qu'un plan le porterait. */
    private LogicDesign cpu() {
        if (cpu == null) {
            try (InputStream file = CarteUsines.class.getResourceAsStream("cpu.nbt")) {
                cpu = LogicCodecs.CODEC.parse(NbtOps.INSTANCE,
                        NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).get("d")).getOrThrow();
            } catch (IOException missing) {
                throw new UncheckedIOException(missing);
            }
        }
        return cpu;
    }

    /** La clé {@code "nomenclature"} d'un coffre : les composants de ces plans, en deux fois ce qu'il faut. */
    @Override
    public void regler(ServerLevel level, BlockPos at, JsonObject block) {
        if (!block.has("nomenclature")) {
            return;
        }
        Map<String, Integer> counts = new java.util.TreeMap<>();
        block.getAsJsonArray("nomenclature").forEach(name -> Bom.of(objet(name.getAsString()).orElseThrow()
                .get(ModDataComponents.SCHEMATIC)).counts()
                .forEach((kind, count) -> counts.merge(kind, count, Integer::sum)));
        Container chest = (Container) level.getBlockEntity(at);
        int slot = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            while (!chest.getItem(slot).isEmpty()) {
                slot++;
            }
            chest.setItem(slot, new ItemStack(ModItems.forComponent(entry.getKey()).orElseThrow(),
                    2 * entry.getValue()));
        }
        chest.setChanged();
    }

    // ---- Le joueur de la vérification --------------------------------------------------------------------

    private static ServerPlayer join(ServerLevel level, BlockPos at) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), "banc" + (at.getX() & 0xFFF)), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(),
                cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5, 180, 0);
        player.getInventory().clearContent();
        return player;
    }

    private static <T extends CustomPacketPayload> Optional<T> last(ServerPlayer player, Class<T> type) {
        EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        return channel.outboundMessages().stream().filter(ClientboundCustomPayloadPacket.class::isInstance)
                .map(packet -> ((ClientboundCustomPayloadPacket) packet).payload())
                .filter(type::isInstance).map(type::cast).reduce((first, second) -> second);
    }

    private static void forget(ServerPlayer player) {
        ((EmbeddedChannel) player.connection.getConnection().channel()).outboundMessages().clear();
    }

    /** Prend dans le coffre, comme un joueur, la pile dont l'objet porte ce nom. */
    private static void take(ServerLevel level, BlockPos chest, ServerPlayer player, int slot, String name) {
        Container container = (Container) level.getBlockEntity(chest);
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (container.getItem(i).getHoverName().getString().equals(name)) {
                player.getInventory().setItem(slot, container.removeItemNoUpdate(i));
                container.setChanged();
                return;
            }
        }
        throw new IllegalStateException("absent du coffre : " + name);
    }

    /** Prend dans le coffre tout ce qui n'est pas un plan : les composants. */
    private static void takeParts(ServerLevel level, BlockPos chest, ServerPlayer player) {
        Container container = (Container) level.getBlockEntity(chest);
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty() && !stack.has(ModDataComponents.SCHEMATIC) && !stack.has(ModDataComponents.LOGIC)
                    && !stack.is(ModItems.LOGIC_PLAN.get())) {
                player.getInventory().add(container.removeItemNoUpdate(i));
            }
        }
    }

    /** Clic droit sur le bloc avec ce que le joueur tient dans la main. */
    private static void useOn(ServerLevel level, ServerPlayer player, BlockPos at) {
        BlockState state = level.getBlockState(at);
        state.useItemOn(player.getItemInHand(InteractionHand.MAIN_HAND), level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static boolean hold(ServerPlayer player, int slot) {
        player.getInventory().selected = slot;
        return !player.getMainHandItem().isEmpty();
    }

    private static void pause(Proof proof) {
        if (seconds(proof) > PATIENCE_S) {
            return;
        }
        try {
            Thread.sleep(WAIT_MS);
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- Preuves -----------------------------------------------------------------------------------------

    @Override
    public void jouer(ServerLevel level, String plan, BlockPos origine, int tick) {
        if (!plan.startsWith("banc-")) {
            return;
        }
        Proof proof = proofs.computeIfAbsent(plan, id -> new Proof());
        if (proof.done || proof.step < 0) { // une étape négative : la preuve a échoué, l'état dit pourquoi
            return;
        }
        if (proof.player == null) {
            proof.player = join(level, origine);
            proof.startedNs = System.nanoTime();
        }
        switch (plan) {
            case "banc-electronique" -> electronics(level, origine, proof);
            case "banc-invention" -> invention(level, origine, proof);
            case "banc-module" -> audio(level, origine, proof);
            case "banc-certification" -> certification(level, origine, proof);
            case "banc-defis" -> challenges(level, origine, proof);
            default -> throw new IllegalStateException(plan);
        }
        if (proof.done) {
            level.getServer().getPlayerList().remove(proof.player);
        }
    }

    private static double seconds(Proof proof) {
        return (System.nanoTime() - proof.startedNs) / 1.0e9;
    }

    private static String format(String text, Object... values) {
        return String.format(Locale.ROOT, text, values);
    }

    /** Ouvre chaque plan à l'établi, l'enregistre, puis lance l'instrument annoncé sur le plan enregistré. */
    private void electronics(ServerLevel level, BlockPos origine, Proof proof) {
        ServerPlayer player = proof.player;
        BlockPos chest = origine;
        BlockPos bench = origine.offset(2, 0, 0);
        if (proof.step == 0) {
            take(level, chest, player, 0, "Filtre RC (Bode)");
            take(level, chest, player, 1, "Diode Zener (Courbes)");
            take(level, chest, player, 2, "Astable (Oscillo)");
            for (int slot = 0; slot < 3; slot++) {
                hold(player, slot);
                forget(player);
                useOn(level, player, bench);
                SchematicDesign design = player.getMainHandItem().get(ModDataComponents.SCHEMATIC);
                if (last(player, OpenEditorPayload.class).isEmpty() || !ServerPayloadHandlers.save(player,
                        new SaveDesignPayload(bench, InteractionHand.MAIN_HAND, design, Pinout.EMPTY)).saved()) {
                    throw new IllegalStateException("l'établi refuse " + design.name() + " : " + ServerPayloadHandlers
                            .save(player, new SaveDesignPayload(bench, InteractionHand.MAIN_HAND, design,
                                    Pinout.EMPTY)).issues());
                }
            }
            SchematicDesign filter = player.getInventory().getItem(0).get(ModDataComponents.SCHEMATIC);
            double cutoffHz = curve(filter, new BodeSettings().request(filter)) instanceof CurveResult.Bode bode
                    && !bode.measures().cutoffs().isEmpty() ? bode.measures().cutoffs().getFirst().hertz() : 0;
            SchematicDesign diode = player.getInventory().getItem(1).get(ModDataComponents.SCHEMATIC);
            double clampV = curve(diode, new SweepSettings().request(diode)) instanceof CurveResult.Sweep sweep
                    ? java.util.Arrays.stream(sweep.traces().getFirst().y()).max().orElse(0) : 0;
            proof.note(format("Bode fc=%.0f Hz", cutoffHz));
            proof.note(format("Zener max=%.2f V", clampV));
            double expectedHz = 1 / (2 * Math.PI * RC_OHM * RC_F);
            proof.curvesOk = Math.abs(cutoffHz - expectedHz) < 0.02 * expectedHz && Math.abs(clampV - ZENER_V) < 0.3;
            proof.step = 1;
            SchematicDesign flasher = player.getInventory().getItem(2).get(ModDataComponents.SCHEMATIC);
            proof.scope = new PreviewSession();
            proof.scope.start(1, CircuitExtractor.forPreview(flasher), flasher.probes(), TimeBase.DEFAULT);
            proof.startedNs = System.nanoTime();
            return;
        }
        pause(proof);
        PreviewSnapshot shown = proof.scope.latest();
        if (shown.revision() == 1 && shown.timeS() >= SCOPE_S) {
            double[] times = shown.scope().timesS();
            Measurements out = Measurements.of(times, shown.scope().values()[0], SCOPE_S / 2, shown.timeS());
            proof.note(format("Oscillo %.0f Hz, %.1f V crête à crête après %.1f s", out.frequencyHz(),
                    out.peakToPeak(), seconds(proof)));
            proof.done = proof.curvesOk && out.frequencyHz() > 500 && out.frequencyHz() < 900
                    && out.peakToPeak() > 3;
            proof.step = -1;
            proof.scope.close();
        }
    }

    private static CurveResult curve(SchematicDesign design, CurveRequest request) {
        return new CurveCalculation(design, request, circuit -> circuit.circuit().components()).run();
    }

    /** NON et NAND acceptées, NON ratée refusée ; puis un ET dessiné avec les portes du joueur à l'établi logique. */
    private void invention(ServerLevel level, BlockPos origine, Proof proof) {
        ServerPlayer player = proof.player;
        BlockPos bench = origine.offset(2, 0, 0);
        BlockPos logic = origine.offset(4, 0, 0);
        if (BenchService.QUEUE.isBusy(player)) {
            pause(proof);
            return;
        }
        switch (proof.step) {
            case 0 -> {
                take(level, origine, player, 0, "NON");
                take(level, origine, player, 1, "NAND");
                take(level, origine, player, 2, "NON ratée (refusée)");
                take(level, origine, player, 3, "Plan logique vierge");
                takeParts(level, origine, player);
            }
            case 2, 4 -> {
                String expected = proof.step == 2 ? "NON" : "NAND";
                Optional<InventionReport> verdict = last(player, BenchReportPayload.class).orElseThrow().report();
                if (!(verdict.orElse(null) instanceof InventionReport.Accepted accepted
                        && accepted.type() == (proof.step == 2 ? GateType.NOT : GateType.NAND))) {
                    proof.note(expected + " refusée : " + last(player, BenchReportPayload.class));
                    proof.step = -1;
                    return;
                }
                proof.note(expected + " acceptée");
            }
            case 6 -> {
                BenchReportPayload report = last(player, BenchReportPayload.class).orElseThrow();
                if (report.report().orElse(null) instanceof InventionReport.Accepted) {
                    proof.note("la NON ratée a été acceptée");
                    proof.step = -1;
                    return;
                }
                proof.note("NON ratée refusée");
                assemble(level, logic, proof);
                return;
            }
            default -> {
                if (proof.step < 0) {
                    return;
                }
                hold(player, (proof.step - 1) / 2);
                forget(player);
                useOn(level, player, bench);
            }
        }
        proof.step++;
    }

    /** Un ET = NAND puis NON, avec les portes mesurées sur les circuits du joueur. */
    private void assemble(ServerLevel level, BlockPos logic, Proof proof) {
        ServerPlayer player = proof.player;
        List<Invention> known = player.getData(ModAttachments.INVENTIONS).list();
        GateModel not = gate(known, GateType.NOT);
        GateModel nand = gate(known, GateType.NAND);
        LogicSheet sheet = new LogicSheet("ET", List.of(
                logicPart(new LogicElement.Input(1), 0, -1, "A"), logicPart(new LogicElement.Input(1), 0, 1, "B"),
                logicPart(new LogicElement.Gate(nand.id()), 10, 0, "U1"),
                logicPart(new LogicElement.Gate(not.id()), 20, 0, "U2"),
                logicPart(new LogicElement.Output(1), 30, 0, "Y")),
                List.of(wire(0, -1, 7, -1), wire(0, 1, 7, 1), wire(13, 0, 17, 0), wire(23, 0, 30, 0)));
        LogicDesign and = new LogicDesign(sheet, List.of(), List.of(nand, not), Map.of());
        hold(player, 3);
        forget(player);
        useOn(level, player, logic);
        var saved = ServerPayloadHandlers.saveLogic(player,
                new SaveLogicPayload(logic, InteractionHand.MAIN_HAND, and, Pinout.EMPTY));
        boolean opened = last(player, OpenLogicEditorPayload.class).isPresent();
        boolean sheets = player.getInventory().countItem(ModItems.INVENTION_SHEET.get()) == 2;
        proof.note("établi logique " + (opened ? "ouvert" : "muet") + ", ET "
                + (saved.saved() ? "enregistré" : "refusé " + saved.issues()) + ", fiches=" + sheets
                + format(", en %.1f s", seconds(proof)));
        proof.done = opened && saved.saved() && sheets;
        proof.step = -1;
    }

    private static GateModel gate(List<Invention> known, GateType type) {
        return known.stream().map(Invention::gateModel).filter(model -> model.type() == type).findFirst().orElseThrow();
    }

    private static LogicPart logicPart(LogicElement element, int x, int y, String ref) {
        return new LogicPart(element, x, y, Orientation.R0, ref);
    }

    private void audio(ServerLevel level, BlockPos origine, Proof proof) {
        ServerPlayer player = proof.player;
        if (BenchService.QUEUE.isBusy(player)) {
            pause(proof);
            return;
        }
        if (proof.step == 0) {
            take(level, origine, player, 0, "Oscillateur (module)");
            takeParts(level, origine, player);
            hold(player, 0);
            useOn(level, player, origine.offset(2, 0, 0));
            proof.step = 1;
        } else if (proof.step == 1) {
            boolean accepted = last(player, AudioReportPayload.class)
                    .filter(report -> report.report() instanceof AudioReport.Accepted).isPresent();
            boolean sheet = player.getInventory().items.stream()
                    .anyMatch(stack -> stack.has(ModDataComponents.AUDIO_INVENTION));
            proof.note("module " + (accepted ? "accepté" : "refusé " + last(player, AudioReportPayload.class)
                    + last(player, BenchReportPayload.class)) + ", fiche=" + sheet
                    + format(", en %.1f s", seconds(proof)));
            proof.done = accepted && sheet;
            proof.step = -1;
        }
    }

    /** Ouvre le banc alimenté, y met le plan par Maj-clic, attend le verdict ; puis le processeur vide. */
    private void certification(ServerLevel level, BlockPos origine, Proof proof) {
        ServerPlayer player = proof.player;
        BlockPos at = origine.offset(0, 0, 1);
        BlockPos chest = origine.offset(2, 0, 1);
        CertificationBenchBlockEntity bench = (CertificationBenchBlockEntity) level.getBlockEntity(at);
        switch (proof.step) {
            case 0, 2 -> {
                take(level, chest, player, 0,
                        proof.step == 0 ? "Processeur RV32I (certifié)" : "Processeur vide (refusé)");
                player.getInventory().selected = 1; // main vide
                level.getBlockState(at).useWithoutItem(level, player,
                        new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
                // La case de la barre rapide numéro 0 suit l'emplacement du banc et les 27 cases du sac.
                player.containerMenu.quickMoveStack(player, 1 + 27);
                proof.startedNs = System.nanoTime();
                proof.step++;
            }
            case 1, 3 -> {
                if (bench.verdict().isEmpty()) {
                    pause(proof);
                    return;
                }
                BenchStatus wanted = proof.step == 1 ? BenchStatus.CERTIFIED : BenchStatus.REFUSED;
                boolean good = proof.step == 1 ? bench.status() == BenchStatus.CERTIFIED
                        : bench.status() == BenchStatus.REFUSED || bench.status() == BenchStatus.FAILED;
                proof.note(format("%s (voulu %s) en %.1f s", bench.status(), wanted, seconds(proof)));
                if (!good) {
                    proof.note(String.valueOf(bench.verdict()));
                    proof.step = -1;
                    return;
                }
                player.containerMenu.quickMoveStack(player, 0);
                player.closeContainer();
                proof.done = proof.step == 3;
                proof.step++;
                player.getInventory().clearContent();
            }
            default -> {
            }
        }
    }

    /** Trois cartes qui réussissent et une ratée, présentées une par une ; le verdict lu est celui envoyé à l'écran. */
    private void challenges(ServerLevel level, BlockPos origine, Proof proof) {
        ServerPlayer player = proof.player;
        BlockPos bench = origine.offset(2, 0, 0);
        String[] names = {"Additionneur complet (réussi)", "Passe-bas (réussi)", "Référence 3,3 V (réussi)",
            "Passe-bas trop lent (raté)"};
        String[] ids = {"full_adder", "low_pass", "voltage_reference", "low_pass"};
        if (ChallengeService.QUEUE.isBusy(player)) {
            pause(proof);
            return;
        }
        if (proof.step == 0) {
            for (int i = 0; i < names.length; i++) {
                take(level, origine, player, i, names[i]);
            }
            level.getBlockState(bench).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(bench), Direction.UP, bench, false));
            if (last(player, OpenChallengesPayload.class).isEmpty()) {
                throw new IllegalStateException("le banc de défis ne s'ouvre pas");
            }
        } else {
            int done = proof.step - 1;
            ChallengeOutcome outcome = last(player, ChallengeResultPayload.class).orElseThrow().outcome();
            boolean wanted = done < 3 ? outcome instanceof ChallengeOutcome.Passed
                    : outcome instanceof ChallengeOutcome.Failed;
            proof.note(ids[done] + " : " + (outcome instanceof ChallengeOutcome.Passed ? "réussi"
                    : outcome instanceof ChallengeOutcome.Failed ? "raté" : outcome.toString()));
            if (!wanted) {
                proof.note(outcome.toString());
                proof.step = -1;
                return;
            }
        }
        if (proof.step == names.length) {
            proof.note(format("en %.1f s", seconds(proof)));
            proof.done = true;
            return;
        }
        forget(player);
        if (!ChallengePayloadHandlers.submit(player, new SubmitChallengePayload(bench, ids[proof.step], proof.step))) {
            throw new IllegalStateException("essai ignoré : " + ids[proof.step]);
        }
        proof.step++;
    }

    @Override
    public boolean reussi(ServerLevel level, String plan, BlockPos origine, int tick) {
        return !plan.startsWith("banc-") || proofs.containsKey(plan) && proofs.get(plan).done;
    }

    @Override
    public String etat(ServerLevel level, String plan, BlockPos origine) {
        Proof proof = proofs.get(plan);
        return proof == null ? "" : "étape " + proof.step + proof.notes;
    }
}
