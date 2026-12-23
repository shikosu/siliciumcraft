package eu.teovidal.siliciumcraft.client.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Écran ouvert depuis un terminal. Le terminal continue de recevoir et d'envoyer pendant ce temps : on y
 * revient à jour.
 */
public abstract class TerminalChildScreen extends Screen {

    private final TerminalScreen terminal;

    protected TerminalChildScreen(Component title, TerminalScreen terminal) {
        super(title);
        this.terminal = terminal;
    }

    public TerminalScreen terminal() {
        return terminal;
    }

    @Override
    public void tick() {
        if (terminal.pump()) {
            childTick();
        }
    }

    /** Appelée à chaque tick tant que le terminal reste à portée. */
    protected void childTick() {
    }

    protected void back() {
        minecraft.setScreen(terminal);
    }

    @Override
    public void onClose() {
        back();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
