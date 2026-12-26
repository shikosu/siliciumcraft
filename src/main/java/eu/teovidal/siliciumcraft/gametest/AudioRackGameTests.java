package eu.teovidal.siliciumcraft.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.AudioRackBlock;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioSpeakerBlockEntity;
import eu.teovidal.siliciumcraft.block.HandCrankDynamoBlockEntity;
import eu.teovidal.siliciumcraft.block.RackGeometry;
import eu.teovidal.siliciumcraft.item.AudioCableItem;
import eu.teovidal.siliciumcraft.network.RackEditPayload;
import eu.teovidal.siliciumcraft.network.RackPayloadHandlers;
import eu.teovidal.siliciumcraft.network.RackSettingsPayload;
import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackEdit;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSettings;
import eu.teovidal.siliciumcraft.sim.audio.rack.RackSync;
import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Rack de synthé et haut-parleur. Le rack est tourné vers le nord : sa prise réseau est au sud. */
@GameTestHolder(SiliciumCraft.MODID)
@PrefixGameTestTemplate(false)
public final class AudioRackGameTests {

    private static final BlockPos RACK = new BlockPos(2, 1, 1);
    private static final BlockPos CABLE = new BlockPos(2, 1, 2);
    private static final BlockPos SOURCE = new BlockPos(2, 1, 3);
    /** Ticks laissés au réseau pour suivre un changement. */
    private static final int SETTLE_TICKS = 10;

    /** Aluminium du mod ou d'un autre : les deux orthographes du tag commun mènent aux recettes. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aluminiumGoesByBothNames(GameTestHelper helper) {
        ItemStack ingot = ModItems.ALUMINIUM_INGOT.toStack();
        for (TagKey<Item> tag : List.of(ModTags.ALUMINUM_INGOTS, ModTags.ALUMINIUM_INGOTS, ModTags.ANY_ALUMINIUM_INGOT,
                ModTags.RACK_FACEPLATES)) {
            helper.assertTrue(ingot.is(tag), "le lingot n'est pas dans " + tag.location());
        }
        CraftingInput grid = CraftingInput.of(3, 1,
                List.of(ingot, new ItemStack(Items.PAPER), ModItems.COPPER_WIRE.toStack()));
        ItemStack made = helper.getLevel().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel())
                .map(recipe -> recipe.value().assemble(grid, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(made.is(ModItems.CAPACITOR_POLARIZED) && made.getCount() == 4, "condensateurs : " + made);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void aModuleIsAssembledFromABoardItsSheetAndAFaceplate(GameTestHelper helper) {
        SchematicDesign design = design("RC", 0);
        ItemStack sheet = ModItems.INVENTION_SHEET.toStack();
        sheet.set(ModDataComponents.AUDIO_INVENTION, invention(filter(0.1), design));
        // Le nom et les sondes ne comptent pas.
        ItemStack board = board(design.withName("autre").withProbes(List.of(new GridPoint(1, 1))));

        CraftingInput grid = CraftingInput.of(3, 1, List.of(board, sheet, new ItemStack(Items.IRON_INGOT)));
        var recipe = helper.getLevel().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).orElse(null);
        helper.assertTrue(recipe != null, "aucune recette");
        ItemStack module = recipe.value().assemble(grid, helper.getLevel().registryAccess());
        helper.assertTrue(module.is(ModItems.RACK_MODULE) && sheet.get(ModDataComponents.AUDIO_INVENTION)
                .equals(module.get(ModDataComponents.AUDIO_INVENTION)), "module : " + module);
        ItemStack returned = recipe.value().getRemainingItems(grid).get(1);
        helper.assertTrue(ItemStack.isSameItemSameComponents(returned, sheet) && returned.getCount() == 1,
                "fiche non rendue : " + returned);
        CraftingInput aluminium = CraftingInput.of(3, 1, List.of(board, sheet, ModItems.ALUMINIUM_INGOT.toStack()));
        helper.assertTrue(recipe.value().matches(aluminium, helper.getLevel()), "façade d'aluminium refusée");

        CraftingInput wrong = CraftingInput.of(3, 1,
                List.of(board(design("RC", 4)), sheet, new ItemStack(Items.IRON_INGOT)));
        helper.assertTrue(helper.getLevel().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, wrong, helper.getLevel()).isEmpty(), "mauvais schéma accepté");
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void modulesGoInAndComeOut(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, module(filter(0.1)));
        click(helper, player, slotHit(helper, RACK, 5));
        helper.assertTrue(player.getMainHandItem().isEmpty(), "module pas pris");
        helper.assertTrue(rack.state().modules().get(5).isPresent(), "module pas posé");

        // Un emplacement occupé ne prend rien.
        player.setItemInHand(InteractionHand.MAIN_HAND, module(filter(0.2)));
        click(helper, player, slotHit(helper, RACK, 5));
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "module pris sur un emplacement occupé");

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD)); // ne doit rien empêcher
        player.setShiftKeyDown(true);
        click(helper, player, slotHit(helper, RACK, 5));
        helper.assertTrue(player.getMainHandItem().is(ModItems.RACK_MODULE), "module pas rendu");
        helper.assertTrue(rack.state().modules().get(5).isEmpty(), "module resté");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void editsAreCheckedAndLimited(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(filter(0.1)));
        rack.insert(1, module(filter(0.1)));
        ServerPlayer player = player(helper);
        BlockPos pos = helper.absolutePos(RACK);

        helper.assertTrue(edit(player, pos, new RackEdit.Plug(0, 1, JackSignal.AUDIO)), "cordon refusé");
        helper.assertTrue(rack.state().settings().source(1, JackSignal.AUDIO).orElse(-1) == 0, "cordon absent");
        helper.assertTrue(edit(player, pos, new RackEdit.TurnPot(0, 0, 0.25)), "bouton refusé");
        helper.assertTrue(rack.state().positions(0).equals(List.of(0.25)), "bouton pas tourné");
        helper.assertTrue(!edit(player, pos, new RackEdit.Plug(3, 1, JackSignal.AUDIO)), "cordon sans module");
        helper.assertTrue(!edit(player, pos, new RackEdit.TurnPot(0, 1, 0.5)), "bouton qui n'existe pas");

        Vec3 near = player.position();
        player.setPos(near.add(40, 0, 0));
        helper.assertTrue(!edit(player, pos, new RackEdit.SetVolume(0.9)), "geste hors de portée");
        player.setPos(near);

        helper.startSequence().thenIdle(2).thenExecute(() -> {
            helper.assertTrue(!edit(player, pos, new RackEdit.TurnPot(0, 0, 0.25)), "geste sans effet annoncé");
            int accepted = 0;
            while (accepted <= RackPayloadHandlers.EDITS_IN_RESERVE
                    && edit(player, pos, new RackEdit.SetVolume(accepted % 2 * 0.4))) {
                accepted++;
            }
            // Un geste de moins : celui qui n'a rien changé compte aussi.
            helper.assertTrue(accepted == RackPayloadHandlers.EDITS_IN_RESERVE - 1, "gestes acceptés : " + accepted);
        }).thenIdle(2).thenExecute(() -> {
            helper.assertTrue(edit(player, pos, new RackEdit.SetVolume(1.0)), "limite non remise à zéro");
            leave(helper, player);
        }).thenSucceed();
    }

    /** Un gel du serveur fait arriver des centaines de gestes d'un coup : la porte doit se fermer quand même. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aGateAlwaysClosesEvenBeyondTheLimit(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(envelope(0.1)));
        ServerPlayer player = player(helper);
        BlockPos pos = helper.absolutePos(RACK);
        helper.assertTrue(edit(player, pos, new RackEdit.SetLevel(0, JackSignal.GATE, 5.0)), "porte refusée");
        for (int i = 0; i <= RackPayloadHandlers.EDITS_IN_RESERVE; i++) {
            edit(player, pos, new RackEdit.SetVolume(i % 2));
        }
        helper.assertTrue(!edit(player, pos, new RackEdit.SetVolume(0.7)), "limite absente");
        helper.assertTrue(edit(player, pos, new RackEdit.SetLevel(0, JackSignal.GATE, 0.0)), "relâchement refusé");
        assertGate(helper, rack, 0.0);
        leave(helper, player);
        helper.succeed();
    }

    /** Une porte écrite ouverte dans une sauvegarde n'est tenue par personne. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void aGateNobodyHoldsCloses(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(envelope(0.1)));
        rack.apply(new RackEdit.SetLevel(0, JackSignal.GATE, 5.0));
        helper.startSequence().thenIdle(2).thenExecute(() -> assertGate(helper, rack, 0.0)).thenSucceed();
    }

    /** Un geste arrive chez les autres, et les réglages qui font foi arrivent ensuite chez tous. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void gesturesReachTheOtherPlayers(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(filter(0.1)));
        ServerPlayer author = player(helper);
        ServerPlayer other = player(helper);
        BlockPos pos = helper.absolutePos(RACK);
        List<ServerPlayer> both = List.of(author, other);
        both.forEach(player -> helper.getLevel().getChunkSource().move(player));
        // Sans client, personne ne confirme l'arrivée des tronçons.
        helper.onEachTick(() -> both.stream().filter(player -> !player.isRemoved())
                .forEach(player -> player.connection.chunkSender.onChunkBatchReceivedByClient(64.0F)));

        RackEdit turn = new RackEdit.SetVolume(0.25);
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            both.forEach(AudioRackGameTests::received);
            RackPayloadHandlers.edit(author, new RackEditPayload(pos, turn, 17));
        }).thenIdle(1).thenExecute(() -> {
            assertReceived(helper, author, List.of());
            assertReceived(helper, other, List.of(new RackEditPayload(pos, turn, RackEditPayload.FROM_SERVER)));
        }).thenIdle(RackSync.SETTLE_TICKS).thenExecute(() -> {
            RackSettings settings = rack.state().settings();
            helper.assertTrue(settings.volume() == 0.25, "volume : " + settings.volume());
            assertReceived(helper, author, List.of(new RackSettingsPayload(pos, settings, 17)));
            assertReceived(helper, other, List.of(new RackSettingsPayload(pos, settings, 0)));
            // Un geste refusé est corrigé de la même façon.
            RackPayloadHandlers.edit(author, new RackEditPayload(pos, new RackEdit.SetVolume(7.0), 18));
        }).thenIdle(RackSync.SETTLE_TICKS + 1).thenExecute(() -> {
            assertReceived(helper, author, List.of(new RackSettingsPayload(pos, rack.state().settings(), 18)));
            both.forEach(player -> leave(helper, player));
        }).thenSucceed();
    }

    /** Une manivelle ne porte pas trois racks de 12 W : la tension baisse, mais elle se stabilise. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 300)
    public static void aWeakSourceSettlesInsteadOfCollapsing(GameTestHelper helper) {
        List<AudioRackBlockEntity> racks = List.of(rack(helper, RACK, Direction.NORTH),
                rack(helper, CABLE.east(), Direction.EAST), rack(helper, CABLE.west(), Direction.WEST));
        helper.setBlock(CABLE, ModBlocks.COPPER_CABLE.get());
        helper.setBlock(SOURCE, GridTestKit.machine(ModBlocks.HAND_CRANK_DYNAMO.get(), Direction.SOUTH));
        HandCrankDynamoBlockEntity crank = helper.getBlockEntity(SOURCE);
        racks.forEach(rack -> rack.insert(0, module(filter(12.0))));
        helper.onEachTick(crank::crank);
        long[] solves = new long[1];
        helper.startSequence().thenIdle(100).thenExecute(() -> solves[0] = racks.getFirst().solveCount())
                .thenExecuteFor(100, () -> helper.assertTrue(racks.getFirst().voltageV() > 5.0,
                        "tension effondrée : " + racks.getFirst().voltageV() + " V"))
                .thenExecute(() -> {
                    long added = racks.getFirst().solveCount() - solves[0];
                    helper.assertTrue(added < 5, added + " calculs du réseau en 100 ticks");
                }).thenSucceed();
    }

    /** {@code /clone … move} vide l'original avant de l'enlever, comme un coffre. */
    @GameTest(template = GridTestKit.EMPTY)
    public static void movingARackByCommandDoesNotDoubleItsModules(GameTestHelper helper) {
        rack(helper, RACK).insert(0, module(filter(0.1)));
        String from = commandArgument(helper.absolutePos(RACK));
        String to = commandArgument(helper.absolutePos(SOURCE));
        MinecraftServer server = helper.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(helper.getLevel())
                .withSuppressedOutput(), "clone " + from + " " + from + " " + to + " replace move");
        AudioRackBlockEntity copy = helper.getBlockEntity(SOURCE);
        helper.assertTrue(copy.state().modules().getFirst().isPresent(), "module perdu");
        helper.assertTrue(modulesOnTheGround(helper).isEmpty(), "module en double");
        helper.succeed();
    }

    /** {@code /setblock} du même bloc le vide sans le remplacer : les joueurs doivent l'apprendre. */
    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aRackEmptiedByCommandTellsThePlayers(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(filter(0.1)));
        ServerPlayer player = player(helper);
        BlockPos pos = helper.absolutePos(RACK);
        helper.getLevel().getChunkSource().move(player);
        helper.onEachTick(() -> {
            if (!player.isRemoved()) { // sans client, personne ne confirme l'arrivée des tronçons
                player.connection.chunkSender.onChunkBatchReceivedByClient(64.0F);
            }
        });
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            sent(player);
            MinecraftServer server = helper.getLevel().getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(helper.getLevel())
                    .withSuppressedOutput(), "setblock " + commandArgument(pos) + " "
                            + BlockStateParser.serialize(rack.getBlockState()));
        }).thenIdle(2).thenExecute(() -> {
            helper.assertTrue(helper.getBlockEntity(RACK) == rack, "bloc remplacé : l'essai ne prouve rien");
            helper.assertTrue(rack.state().modules().getFirst().isEmpty(), "module gardé");
            helper.assertTrue(sent(player).stream().anyMatch(packet -> packet instanceof ClientboundBlockEntityDataPacket data
                    && data.getPos().equals(pos)), "les joueurs voient encore les modules");
            leave(helper, player);
        }).thenSucceed();
    }

    private static String commandArgument(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void aRackIsSavedAndReadBack(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(filter(0.1)));
        rack.insert(7, module(envelope(0.1)));
        rack.apply(new RackEdit.PlugOutput(0));
        rack.apply(new RackEdit.SetLevel(0, JackSignal.CONTROL, 2.5));
        rack.apply(new RackEdit.SetLevel(7, JackSignal.GATE, 5.0));
        rack.apply(new RackEdit.TapGate(1, 31));
        rack.addSpeaker(helper.absolutePos(new BlockPos(0, 1, 1)));

        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = rack.saveCustomOnly(registries);
        AudioRackBlockEntity copy = rack(helper, new BlockPos(4, 1, 1));
        GridTestKit.load(helper, copy, saved);
        helper.assertTrue(copy.state().modules().equals(rack.state().modules()), "modules perdus");
        helper.assertTrue(copy.speakers().equals(rack.speakers()), "haut-parleurs perdus");
        helper.assertTrue(copy.state().settings().outputSlot() == 0
                && copy.state().settings().levelV(0, JackSignal.CONTROL) == 2.5, "réglages perdus");
        helper.assertTrue(copy.state().settings().taps().equals(rack.state().settings().taps())
                && copy.state().settings().taps().gates().get(1) == 31, "conducteurs du bus perdus");
        helper.assertTrue(copy.state().settings().levelV(7, JackSignal.GATE) == 0.0, "porte gardée ouverte");

        // Le client, lui, reçoit la porte.
        GridTestKit.load(helper, copy, rack.getUpdateTag(registries));
        helper.assertTrue(copy.state().settings().levelV(7, JackSignal.GATE) == 5.0, "porte non envoyée");

        // Un item illisible donne un emplacement vide.
        saved.getList("Items", Tag.TAG_COMPOUND).getCompound(0).putString("id", "siliciumcraft:disparu");
        GridTestKit.load(helper, copy, saved);
        helper.assertTrue(copy.state().modules().get(0).isEmpty() && copy.state().modules().get(7).isPresent(),
                "item illisible mal traité");
        helper.assertTrue(copy.state().settings().outputSlot() == RackSettings.NO_OUTPUT, "sortie vers le vide");
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void theRackPlaysWhenPoweredAndNotOverloaded(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        helper.setBlock(CABLE, ModBlocks.COPPER_CABLE.get());
        helper.setBlock(SOURCE, GridTestKit.machine(ModBlocks.FE_TO_GRID_CONVERTER.get(), Direction.NORTH));
        CompoundTag setpoint = new CompoundTag();
        setpoint.putInt("setpoint_v", 12);
        GridTestKit.load(helper, helper.getBlockEntity(SOURCE), setpoint);
        helper.onEachTick(() -> GridTestKit.fill(GridTestKit.energy(helper, SOURCE)));
        rack.insert(0, module(filter(0.9)));

        helper.startSequence().thenIdle(SETTLE_TICKS).thenExecute(() -> {
            assertPlaying(helper, rack, true);
            // 0,96 W de pertes à vide, plus les modules divisés par le rendement de 0,9.
            assertDraws(helper, rack, 0.96 + 0.9 / 0.9);
            rack.insert(1, module(filter(8.0)));
            rack.insert(2, module(filter(8.0)));
            assertPlaying(helper, rack, false);
        }).thenIdle(SETTLE_TICKS).thenExecute(() -> {
            assertPlaying(helper, rack, false);
            rack.extract(1);
            rack.extract(2);
        }).thenIdle(SETTLE_TICKS).thenExecute(() -> {
            assertPlaying(helper, rack, true);
            helper.setBlock(CABLE, Blocks.AIR);
        }).thenIdle(SETTLE_TICKS).thenExecute(() -> {
            assertPlaying(helper, rack, false);
            helper.setBlock(CABLE, ModBlocks.COPPER_CABLE.get());
        }).thenIdle(SETTLE_TICKS).thenExecute(() -> assertPlaying(helper, rack, true)).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void speakersAreLinkedByTheAudioCable(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.AUDIO_CABLE.toStack());
        List<BlockPos> speakers = List.of(new BlockPos(0, 1, 0), new BlockPos(1, 1, 0), new BlockPos(2, 1, 0),
                new BlockPos(3, 1, 0), new BlockPos(4, 1, 0));
        speakers.forEach(pos -> helper.setBlock(pos, ModBlocks.AUDIO_SPEAKER.get()));

        speakers.forEach(speaker -> join(helper, player, RACK, speaker));
        helper.assertTrue(rack.speakers().size() == AudioRackBlockEntity.MAX_SPEAKERS, "liés : " + rack.speakers());
        helper.assertTrue(player.getMainHandItem().getCount() == 1
                && !player.getMainHandItem().has(ModDataComponents.AUDIO_CABLE_END), "câble usé ou resté engagé");
        // Dans l'autre sens, et une seconde fois : détaché.
        join(helper, player, speakers.get(0), RACK);
        helper.assertTrue(rack.speakers().size() == 3, "pas détaché");

        BlockPos second = new BlockPos(4, 1, 2);
        rack(helper, second);
        join(helper, player, second, speakers.get(1));
        helper.assertTrue(((AudioRackBlockEntity) helper.getBlockEntity(second)).speakers().isEmpty(),
                "haut-parleur à deux racks");

        BlockPos far = RACK.above(AudioCableItem.MAX_LENGTH + 1);
        helper.setBlock(far, ModBlocks.AUDIO_SPEAKER.get());
        player.setPos(Vec3.atCenterOf(helper.absolutePos(RACK)));
        join(helper, player, RACK, far);
        helper.assertTrue(rack.speakers().size() == 3, "trop loin accepté");
        helper.setBlock(far, Blocks.AIR);

        helper.setBlock(speakers.get(1), Blocks.AIR);
        helper.assertTrue(rack.speakers().size() == 2
                && !rack.speakers().contains(helper.absolutePos(speakers.get(1))), "cassé, resté lié");
        AudioSpeakerBlockEntity linked = helper.getBlockEntity(speakers.get(2));
        helper.assertTrue(linked.linkedRack().isPresent(), "lien oublié");
        helper.setBlock(RACK, Blocks.AIR);
        helper.assertTrue(linked.linkedRack().isEmpty(), "toujours lié à un rack disparu");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = GridTestKit.EMPTY, timeoutTicks = 200)
    public static void aHeldGateIsReleasedWhenThePlayerLeaves(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(envelope(0.1)));
        ServerPlayer player = player(helper);
        BlockPos pos = helper.absolutePos(RACK);
        Vec3 near = player.position();
        RackEdit press = new RackEdit.SetLevel(0, JackSignal.GATE, 5.0);

        helper.assertTrue(edit(player, pos, press), "porte refusée");
        helper.startSequence().thenIdle(3).thenExecute(() -> {
            assertGate(helper, rack, 5.0);
            player.setPos(near.add(40, 0, 0));
        }).thenIdle(3).thenExecute(() -> {
            assertGate(helper, rack, 0.0);
            player.setPos(near);
            helper.assertTrue(edit(player, pos, press), "porte refusée au retour");
            leave(helper, player);
        }).thenIdle(3).thenExecute(() -> assertGate(helper, rack, 0.0)).thenSucceed();
    }

    @GameTest(template = GridTestKit.EMPTY)
    public static void aBrokenRackDropsItsModules(GameTestHelper helper) {
        AudioRackBlockEntity rack = rack(helper, RACK);
        rack.insert(0, module(filter(0.1)));
        rack.insert(3, module(envelope(0.1)));
        helper.setBlock(RACK, Blocks.AIR);
        List<ItemEntity> dropped = modulesOnTheGround(helper);
        helper.assertTrue(dropped.size() == 2, "modules au sol : " + dropped.size());
        dropped.forEach(ItemEntity::discard);
        helper.succeed();
    }

    // ---- Outils -------------------------------------------------------------------------------------------

    private static AudioRackBlockEntity rack(GameTestHelper helper, BlockPos pos) {
        return rack(helper, pos, Direction.NORTH);
    }

    private static AudioRackBlockEntity rack(GameTestHelper helper, BlockPos pos, Direction front) {
        helper.setBlock(pos, GridTestKit.machine(ModBlocks.AUDIO_RACK.get(), front));
        return helper.getBlockEntity(pos);
    }

    private static List<ItemEntity> modulesOnTheGround(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(RACK)).inflate(2.0),
                item -> item.getItem().is(ModItems.RACK_MODULE));
    }

    /** @return les paquets de rack envoyés à ce joueur depuis la dernière lecture */
    private static List<CustomPacketPayload> received(ServerPlayer player) {
        List<CustomPacketPayload> found = new ArrayList<>();
        for (Object packet : sent(player)) {
            if (packet instanceof ClientboundCustomPayloadPacket custom && (custom.payload() instanceof RackEditPayload
                    || custom.payload() instanceof RackSettingsPayload)) {
                found.add(custom.payload());
            }
        }
        return found;
    }

    /** @return tous les paquets envoyés à ce joueur depuis la dernière lecture */
    private static List<Object> sent(ServerPlayer player) {
        EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        channel.runPendingTasks();
        List<Object> packets = new ArrayList<>();
        for (Object packet = channel.readOutbound(); packet != null; packet = channel.readOutbound()) {
            packets.add(packet);
        }
        return packets;
    }

    private static void assertReceived(GameTestHelper helper, ServerPlayer player, List<CustomPacketPayload> expected) {
        List<CustomPacketPayload> found = received(player);
        helper.assertTrue(found.equals(expected), "reçu " + found + " au lieu de " + expected);
    }

    /** Un joueur de survie, devant le rack. */
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = MockPlayers.joinAsPerson(helper);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(RACK.north())));
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static void click(GameTestHelper helper, ServerPlayer player, BlockHitResult hit) {
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    /** Clic au milieu d'un emplacement de la face nord. */
    private static BlockHitResult slotHit(GameTestHelper helper, BlockPos pos, int slot) {
        BlockPos at = helper.absolutePos(pos);
        double width = (RackGeometry.RIGHT - RackGeometry.LEFT) / RackGeometry.COLUMNS;
        double height = (RackGeometry.TOP - RackGeometry.BOTTOM) / RackGeometry.ROWS;
        double fromLeft = RackGeometry.LEFT + (slot % RackGeometry.COLUMNS + 0.5) * width;
        double fromBottom = RackGeometry.TOP - (slot / RackGeometry.COLUMNS + 0.5) * height;
        return new BlockHitResult(new Vec3(at.getX() + 1.0 - fromLeft, at.getY() + fromBottom, at.getZ()),
                Direction.NORTH, at, false);
    }

    /** Câble audio : clic sur un bloc puis sur l'autre. */
    private static void join(GameTestHelper helper, ServerPlayer player, BlockPos first, BlockPos second) {
        for (BlockPos pos : List.of(first, second)) {
            BlockPos at = helper.absolutePos(pos);
            click(helper, player, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        }
    }

    private static boolean edit(ServerPlayer player, BlockPos pos, RackEdit edit) {
        return RackPayloadHandlers.edit(player, new RackEditPayload(pos, edit, 1));
    }

    private static void assertPlaying(GameTestHelper helper, AudioRackBlockEntity rack, boolean playing) {
        helper.assertTrue(rack.isPlaying() == playing
                        && rack.getBlockState().getValue(AudioRackBlock.LIT) == playing,
                "attendu " + (playing ? "en train de jouer" : "muet") + " à " + rack.voltageV() + " V");
    }

    private static void assertDraws(GameTestHelper helper, AudioRackBlockEntity rack, double watts) {
        double drawn = rack.voltageV() * rack.currentA();
        helper.assertTrue(Math.abs(drawn / watts - 1.0) < 0.05, "puissance : " + drawn + " W au lieu de " + watts);
    }

    private static void assertGate(GameTestHelper helper, AudioRackBlockEntity rack, double volts) {
        double found = rack.state().settings().levelV(0, JackSignal.GATE);
        helper.assertTrue(found == volts, "porte : " + found + " V au lieu de " + volts);
    }

    private static ItemStack board(SchematicDesign design) {
        ItemStack board = ModItems.PCB.toStack();
        board.set(ModDataComponents.SCHEMATIC, design);
        return board;
    }

    static ItemStack module(AudioModule measured) {
        ItemStack stack = ModItems.RACK_MODULE.toStack();
        stack.set(ModDataComponents.AUDIO_INVENTION, invention(measured, design("RC", 0)));
        return stack;
    }

    private static AudioInvention invention(AudioModule measured, SchematicDesign design) {
        return new AudioInvention(UUID.randomUUID(), MockPlayers.NAME, measured, design);
    }

    /** Un potentiomètre seul : il suffit au rack, qui ne recalcule rien. */
    private static SchematicDesign design(String name, int x) {
        return new SchematicDesign(name, "AUDIO",
                List.of(new Part("potentiometer", x, 0, Orientation.R0, "P1", Map.of())), List.of(), List.of());
    }

    /** Des mesures inventées : le serveur ne lit que la puissance et les entrées. */
    static AudioModule filter(double powerW) {
        return new AudioModule.Filter(AudioModule.Filter.Kind.LOW_PASS, Optional.of(JackSignal.CONTROL),
                List.of(new AudioModule.Filter.Point(0.0, 1.0e3, 1.0, 1.0, 6.0,
                        Collections.nCopies(AudioModule.RESPONSE_POINTS, 1.0))),
                List.of(new AudioModule.Harmonic(1.0, 0.0)), powerW);
    }

    static AudioModule envelope(double powerW) {
        List<AudioModule.Envelope.Point> curve =
                List.of(new AudioModule.Envelope.Point(0.0, 0.0), new AudioModule.Envelope.Point(1.0, 5.0));
        return new AudioModule.Envelope(0.0, 5.0, 5.0, 0.01, 0.0, 0.01, curve, curve, curve, powerW);
    }
}
