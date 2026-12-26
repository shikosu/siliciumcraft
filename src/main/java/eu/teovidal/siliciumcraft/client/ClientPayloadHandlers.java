package eu.teovidal.siliciumcraft.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioRackView;
import eu.teovidal.siliciumcraft.client.screen.AudioKeyboardScreen;
import eu.teovidal.siliciumcraft.client.screen.AudioRackScreen;
import eu.teovidal.siliciumcraft.client.screen.AudioReportScreen;
import eu.teovidal.siliciumcraft.client.screen.BoardScreen;
import eu.teovidal.siliciumcraft.client.screen.ElectronicEditorScreen;
import eu.teovidal.siliciumcraft.client.screen.ExamplePlansScreen;
import eu.teovidal.siliciumcraft.client.screen.InventionReportScreen;
import eu.teovidal.siliciumcraft.client.screen.LogicEditorScreen;
import eu.teovidal.siliciumcraft.client.screen.PinoutScreen;
import eu.teovidal.siliciumcraft.client.screen.SheetEditorScreen;
import eu.teovidal.siliciumcraft.client.sound.RackSoundscape;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.network.AudioReportPayload;
import eu.teovidal.siliciumcraft.network.BenchReportPayload;
import eu.teovidal.siliciumcraft.network.BoardStatusPayload;
import eu.teovidal.siliciumcraft.network.OpenBoardPayload;
import eu.teovidal.siliciumcraft.network.OpenEditorPayload;
import eu.teovidal.siliciumcraft.network.OpenKeyboardPayload;
import eu.teovidal.siliciumcraft.network.OpenLogicEditorPayload;
import eu.teovidal.siliciumcraft.network.OpenRackPayload;
import eu.teovidal.siliciumcraft.network.RackBusPayload;
import eu.teovidal.siliciumcraft.network.RackEditPayload;
import eu.teovidal.siliciumcraft.network.RackKeyPayload;
import eu.teovidal.siliciumcraft.network.RackSettingsPayload;
import eu.teovidal.siliciumcraft.network.SaveDesignPayload;
import eu.teovidal.siliciumcraft.network.SaveDesignResultPayload;
import eu.teovidal.siliciumcraft.network.SaveLogicPayload;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Réception des paquets du serveur, sur le fil principal du client. */
public final class ClientPayloadHandlers {

    private ClientPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    /** Le schéma est déjà sur le client, dans le plan en main : le serveur ne le renvoie pas. */
    public static void openEditor(OpenEditorPayload payload, IPayloadContext context) {
        ItemStack plan = context.player().getItemInHand(payload.hand());
        Minecraft.getInstance().setScreen(new ElectronicEditorScreen(
                plan.getOrDefault(ModDataComponents.SCHEMATIC, SchematicDesign.EMPTY),
                plan.getOrDefault(ModDataComponents.PINOUT, Pinout.EMPTY),
                (edited, pinout) -> PacketDistributor.sendToServer(
                        new SaveDesignPayload(payload.pos(), payload.hand(), edited, pinout))));
    }

    /** Les inventions du joueur et les plans de son inventaire sont déjà connus du client. */
    public static void openLogicEditor(OpenLogicEditorPayload payload, IPayloadContext context) {
        Player player = context.player();
        ItemStack plan = player.getItemInHand(payload.hand());
        List<GateModel> gates = player.getData(ModAttachments.INVENTIONS).list().stream()
                .map(Invention::gateModel).toList();
        List<LogicEditorScreen.Importable> importable = new ArrayList<>();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            LogicDesign design = stack.get(ModDataComponents.LOGIC);
            if (design != null && stack != plan && !design.sheet().name().isBlank()) {
                SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
                LogicEditorScreen.Importable item = new LogicEditorScreen.Importable(design,
                        Optional.ofNullable(chip).map(silicon -> silicon.key().tier()));
                if (!importable.contains(item)) {
                    importable.add(item);
                }
            }
        }
        Minecraft.getInstance().setScreen(new LogicEditorScreen(
                plan.getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY),
                plan.getOrDefault(ModDataComponents.PINOUT, Pinout.EMPTY), gates, importable,
                (edited, pinout) -> PacketDistributor.sendToServer(
                        new SaveLogicPayload(payload.pos(), payload.hand(), edited, pinout))));
    }

    public static void openRack(OpenRackPayload payload, IPayloadContext context) {
        AudioRackScreen.open(payload.pos());
    }

    /** Geste d'un autre joueur, ou porte relâchée par le serveur. */
    public static void rackEdit(RackEditPayload payload, IPayloadContext context) {
        if (context.player().level().getBlockEntity(payload.pos()) instanceof AudioRackView rack) {
            rack.apply(payload.edit());
        }
    }

    public static void rackBus(RackBusPayload payload, IPayloadContext context) {
        if (context.player().level().getBlockEntity(payload.pos()) instanceof AudioRackView rack) {
            rack.receive(rack.signals().with(payload.word()));
            RackSoundscape.bus(payload.pos(), payload.dateMs(), payload.word());
        }
    }

    public static void rackKey(RackKeyPayload payload, IPayloadContext context) {
        if (context.player().level().getBlockEntity(payload.pos()) instanceof AudioRackView rack) {
            rack.receive(rack.signals().with(payload.key()));
            RackSoundscape.key(payload.pos(), payload.dateMs(), payload.key());
        }
    }

    public static void openKeyboard(OpenKeyboardPayload payload, IPayloadContext context) {
        AudioKeyboardScreen.open(payload.pos(), payload.rack());
    }

    public static void rackSettings(RackSettingsPayload payload, IPayloadContext context) {
        if (context.player().level().getBlockEntity(payload.pos()) instanceof AudioRackBlockEntity rack) {
            if (Minecraft.getInstance().screen instanceof AudioRackScreen facade) {
                facade.flush(); // un bouton tourné depuis le dernier tick n'est pas encore parti : il serait effacé
            }
            rack.settle(payload.settings(), payload.heard());
        }
    }

    public static void openBoard(OpenBoardPayload payload, IPayloadContext context) {
        Minecraft.getInstance().setScreen(new BoardScreen(payload.pos()));
    }

    /** Une réponse arrivée après la fermeture de l'écran est ignorée. */
    public static void boardStatus(BoardStatusPayload payload, IPayloadContext context) {
        if (Minecraft.getInstance().screen instanceof BoardScreen screen) {
            screen.update(payload);
        }
    }

    public static void saveDesignResult(SaveDesignResultPayload payload, IPayloadContext context) {
        Screen screen = Minecraft.getInstance().screen;
        // La réponse peut arriver alors que le joueur est déjà passé au brochage ou aux montages d'exemple.
        if (screen instanceof PinoutScreen pins) {
            screen = pins.parent();
        } else if (screen instanceof ExamplePlansScreen examples) {
            screen = examples.parent();
        }
        if (screen instanceof SheetEditorScreen<?> editor) {
            editor.showSaveResult(payload.saved(), payload.issues());
        }
    }

    /** L'essai dure un moment : un écran ouvert entre-temps est retrouvé en fermant la fiche. */
    public static void benchReport(BenchReportPayload payload, IPayloadContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new InventionReportScreen(minecraft.screen,
                payload.designName(), payload.issues(), payload.report()));
    }

    public static void audioReport(AudioReportPayload payload, IPayloadContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new AudioReportScreen(minecraft.screen, payload.designName(), payload.report()));
    }
}
