package eu.teovidal.siliciumcraft.client;

import eu.teovidal.siliciumcraft.client.screen.ElectronicEditorScreen;
import eu.teovidal.siliciumcraft.client.screen.InventionReportScreen;
import eu.teovidal.siliciumcraft.network.BenchReportPayload;
import eu.teovidal.siliciumcraft.network.OpenEditorPayload;
import eu.teovidal.siliciumcraft.network.OpenLogicEditorPayload;
import eu.teovidal.siliciumcraft.network.SaveDesignPayload;
import eu.teovidal.siliciumcraft.network.SaveDesignResultPayload;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Réception des paquets du serveur, sur le fil principal du client. */
public final class ClientPayloadHandlers {

    private ClientPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    /** Le schéma est déjà sur le client, dans le plan en main : le serveur ne le renvoie pas. */
    public static void openEditor(OpenEditorPayload payload, IPayloadContext context) {
        SchematicDesign design = context.player().getItemInHand(payload.hand())
                .getOrDefault(ModDataComponents.SCHEMATIC, SchematicDesign.EMPTY);
        Minecraft.getInstance().setScreen(new ElectronicEditorScreen(design, edited ->
                PacketDistributor.sendToServer(new SaveDesignPayload(payload.pos(), payload.hand(), edited))));
    }

    public static void openLogicEditor(OpenLogicEditorPayload payload, IPayloadContext context) {
        // branché avec l'écran
    }

    public static void saveDesignResult(SaveDesignResultPayload payload, IPayloadContext context) {
        if (Minecraft.getInstance().screen instanceof ElectronicEditorScreen editor) {
            editor.showSaveResult(payload.saved(), payload.issues());
        }
    }

    /** L'essai dure un moment : un écran ouvert entre-temps est retrouvé en fermant la fiche. */
    public static void benchReport(BenchReportPayload payload, IPayloadContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new InventionReportScreen(minecraft.screen,
                payload.designName(), payload.issues(), payload.report()));
    }
}
