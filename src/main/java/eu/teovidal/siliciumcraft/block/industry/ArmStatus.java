package eu.teovidal.siliciumcraft.block.industry;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Ce que fait un bras, pour son écran et son connecteur. */
public enum ArmStatus {

    /** Aucun mouvement appris. */
    NO_MOVES,
    /** Un mouvement est possible, mais rien ne le demande. */
    READY,
    /** Rien à prendre, ou pas de place où déposer. */
    WAITING,
    WORKING,
    /** Une pièce dans la pince, et plus de place à la dépose. */
    BLOCKED,
    NO_POWER;

    public Component text() {
        return Component.translatable("screen.siliciumcraft.robotic_arm.status." + name().toLowerCase(Locale.ROOT));
    }
}
