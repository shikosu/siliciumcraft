package eu.teovidal.siliciumcraft.client;

import java.util.Optional;

import eu.teovidal.siliciumcraft.client.screen.TerminalChildScreen;
import eu.teovidal.siliciumcraft.client.screen.TerminalScreen;
import eu.teovidal.siliciumcraft.network.ComputerStatusPayload;
import eu.teovidal.siliciumcraft.network.DebugNoticePayload;
import eu.teovidal.siliciumcraft.network.DebugStatePayload;
import eu.teovidal.siliciumcraft.network.SourceTextPayload;
import eu.teovidal.siliciumcraft.network.TerminalOutputPayload;
import eu.teovidal.siliciumcraft.network.TerminalSnapshotPayload;
import eu.teovidal.siliciumcraft.network.UploadResultPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;

/**
 * Paquets du terminal, côté client. Un paquet arrivé après la fermeture de l'écran est ignoré ; un écran
 * ouvert depuis le terminal (éditeur, import) lui transmet ce qu'il reçoit.
 */
public final class TerminalClientHandlers {

    private TerminalClientHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    private static Optional<TerminalScreen> terminal(BlockPos pos) {
        Screen screen = Minecraft.getInstance().screen;
        TerminalScreen terminal = screen instanceof TerminalScreen open ? open
                : screen instanceof TerminalChildScreen child ? child.terminal() : null;
        return Optional.ofNullable(terminal).filter(found -> found.pos().equals(pos));
    }

    public static void snapshot(TerminalSnapshotPayload payload) {
        Optional<TerminalScreen> known = terminal(payload.pos());
        if (known.isPresent()) {
            known.get().load(payload.screen());
        } else if (payload.open()) {
            TerminalScreen opened = new TerminalScreen(payload.pos());
            opened.load(payload.screen());
            Minecraft.getInstance().setScreen(opened);
        }
    }

    public static void output(TerminalOutputPayload payload) {
        terminal(payload.pos()).ifPresent(screen -> screen.output(payload.data()));
    }

    public static void status(ComputerStatusPayload payload) {
        terminal(payload.pos()).ifPresent(screen -> screen.status(payload));
    }

    public static void debugNotice(DebugNoticePayload payload) {
        terminal(payload.pos()).ifPresent(screen -> screen.debugNotice(payload.notice()));
    }

    public static void debugState(DebugStatePayload payload) {
        terminal(payload.pos()).ifPresent(screen -> screen.debugState(payload.state()));
    }

    public static void sourceText(SourceTextPayload payload) {
        terminal(payload.pos()).ifPresent(screen -> screen.openEditor(payload));
    }

    public static void uploadResult(UploadResultPayload payload) {
        terminal(payload.pos()).ifPresent(screen -> screen.uploadResult(payload));
    }
}
