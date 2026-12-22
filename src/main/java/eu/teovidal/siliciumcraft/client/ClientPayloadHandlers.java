package eu.teovidal.siliciumcraft.client;

import eu.teovidal.siliciumcraft.network.BenchReportPayload;
import eu.teovidal.siliciumcraft.network.OpenEditorPayload;
import eu.teovidal.siliciumcraft.network.OpenLogicEditorPayload;
import eu.teovidal.siliciumcraft.network.SaveDesignResultPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Réception des paquets du serveur, sur le fil principal du client. */
public final class ClientPayloadHandlers {

    private ClientPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    public static void openEditor(OpenEditorPayload payload, IPayloadContext context) {
        // branché avec l'écran
    }

    public static void openLogicEditor(OpenLogicEditorPayload payload, IPayloadContext context) {
        // branché avec l'écran
    }

    public static void saveDesignResult(SaveDesignResultPayload payload, IPayloadContext context) {
        // branché avec l'écran
    }

    public static void benchReport(BenchReportPayload payload, IPayloadContext context) {
        // branché avec l'écran
    }
}
