package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.client.ChallengeClientHandlers;
import eu.teovidal.siliciumcraft.client.ClientPayloadHandlers;
import eu.teovidal.siliciumcraft.client.TerminalClientHandlers;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Déclaration des paquets du mod. Les réceptions s'exécutent sur le fil principal (par défaut). */
public final class ModNetworking {

    /** Version du protocole : à changer si le format d'un paquet change. */
    private static final String PROTOCOL = "11";

    private ModNetworking() {
        // Classe utilitaire : pas d'instance.
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL);
        registrar.playToServer(SaveDesignPayload.TYPE, SaveDesignPayload.STREAM_CODEC,
                ServerPayloadHandlers::saveDesign);
        registrar.playToServer(SaveLogicPayload.TYPE, SaveLogicPayload.STREAM_CODEC,
                ServerPayloadHandlers::saveLogic);
        registrar.playToServer(WatchBoardPayload.TYPE, WatchBoardPayload.STREAM_CODEC,
                BoardPayloadHandlers::watch);
        registrar.playToServer(SetSlowdownPayload.TYPE, SetSlowdownPayload.STREAM_CODEC,
                BoardPayloadHandlers::setSlowdown);
        // Un geste de façade va dans les deux sens : demandé au serveur, puis annoncé aux autres joueurs.
        registrar.playBidirectional(RackEditPayload.TYPE, RackEditPayload.STREAM_CODEC, new DirectionalPayloadHandler<>(
                (payload, context) -> ClientPayloadHandlers.rackEdit(payload, context), RackPayloadHandlers::edit));
        registrar.playToClient(RackSettingsPayload.TYPE, RackSettingsPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.rackSettings(payload, context));
        registrar.playToClient(OpenRackPayload.TYPE, OpenRackPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.openRack(payload, context));
        registrar.playToClient(RackBusPayload.TYPE, RackBusPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.rackBus(payload, context));
        registrar.playToClient(RackKeyPayload.TYPE, RackKeyPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.rackKey(payload, context));
        registrar.playToClient(OpenKeyboardPayload.TYPE, OpenKeyboardPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.openKeyboard(payload, context));
        registrar.playToServer(KeyboardKeyPayload.TYPE, KeyboardKeyPayload.STREAM_CODEC, KeyboardPayloadHandlers::key);
        registrar.playToServer(LeaveKeyboardPayload.TYPE, LeaveKeyboardPayload.STREAM_CODEC,
                KeyboardPayloadHandlers::leave);
        TerminalPayloadHandlers.register(registrar);
        registrar.playToClient(TerminalSnapshotPayload.TYPE, TerminalSnapshotPayload.STREAM_CODEC,
                (payload, context) -> TerminalClientHandlers.snapshot(payload));
        registrar.playToClient(TerminalOutputPayload.TYPE, TerminalOutputPayload.STREAM_CODEC,
                (payload, context) -> TerminalClientHandlers.output(payload));
        registrar.playToClient(ComputerStatusPayload.TYPE, ComputerStatusPayload.STREAM_CODEC,
                (payload, context) -> TerminalClientHandlers.status(payload));
        registrar.playToClient(DebugNoticePayload.TYPE, DebugNoticePayload.STREAM_CODEC,
                (payload, context) -> TerminalClientHandlers.debugNotice(payload));
        registrar.playToClient(DebugStatePayload.TYPE, DebugStatePayload.STREAM_CODEC,
                (payload, context) -> TerminalClientHandlers.debugState(payload));
        registrar.playToClient(SourceTextPayload.TYPE, SourceTextPayload.STREAM_CODEC,
                (payload, context) -> TerminalClientHandlers.sourceText(payload));
        registrar.playToClient(UploadResultPayload.TYPE, UploadResultPayload.STREAM_CODEC,
                (payload, context) -> TerminalClientHandlers.uploadResult(payload));
        registrar.playToClient(CertificationVerdictPayload.TYPE, CertificationVerdictPayload.STREAM_CODEC,
                CertificationVerdictPayload::handle);
        registrar.playToServer(RequestLeaderboardPayload.TYPE, RequestLeaderboardPayload.STREAM_CODEC,
                ChallengePayloadHandlers::leaderboard);
        registrar.playToServer(SubmitChallengePayload.TYPE, SubmitChallengePayload.STREAM_CODEC,
                ChallengePayloadHandlers::submit);
        registrar.playToClient(OpenChallengesPayload.TYPE, OpenChallengesPayload.STREAM_CODEC,
                (payload, context) -> ChallengeClientHandlers.open(payload));
        registrar.playToClient(LeaderboardPayload.TYPE, LeaderboardPayload.STREAM_CODEC,
                (payload, context) -> ChallengeClientHandlers.leaderboard(payload));
        registrar.playToClient(ChallengeResultPayload.TYPE, ChallengeResultPayload.STREAM_CODEC,
                (payload, context) -> ChallengeClientHandlers.result(payload));
        // Des lambdas et non des références de méthode : un serveur dédié ne charge ainsi jamais
        // la classe client.
        registrar.playToClient(OpenEditorPayload.TYPE, OpenEditorPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.openEditor(payload, context));
        registrar.playToClient(OpenLogicEditorPayload.TYPE, OpenLogicEditorPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.openLogicEditor(payload, context));
        registrar.playToClient(SaveDesignResultPayload.TYPE, SaveDesignResultPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.saveDesignResult(payload, context));
        registrar.playToClient(BenchReportPayload.TYPE, BenchReportPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.benchReport(payload, context));
        registrar.playToClient(AudioReportPayload.TYPE, AudioReportPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.audioReport(payload, context));
        registrar.playToClient(OpenBoardPayload.TYPE, OpenBoardPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.openBoard(payload, context));
        registrar.playToClient(BoardStatusPayload.TYPE, BoardStatusPayload.STREAM_CODEC,
                (payload, context) -> ClientPayloadHandlers.boardStatus(payload, context));
    }
}
