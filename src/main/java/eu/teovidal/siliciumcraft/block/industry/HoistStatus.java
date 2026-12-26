package eu.teovidal.siliciumcraft.block.industry;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Ce que fait un chariot, pour l'écran de sa station et son connecteur. */
public enum HoistStatus {

    /** Aucun rail devant la station. */
    NO_RAIL(true),
    /** Rien sous le rail. */
    NO_STOP(true),
    /** Une autre station commande déjà ce rail. */
    SHARED_RAIL(true),
    /** Rien à transporter. */
    WAITING(false),
    /** Un transport est possible, mais rien ne le demande. */
    READY(false),
    WORKING(false),
    /** Une boîte dans la pince, et plus de place où la poser. */
    BLOCKED(false),
    NO_POWER(true);

    private final boolean fault;

    HoistStatus(boolean fault) {
        this.fault = fault;
    }

    /** @return vrai si le chariot ne repartira pas sans qu'on s'en occupe */
    public boolean isFault() {
        return fault;
    }

    public Component text() {
        return Component.translatable("screen.siliciumcraft.hoist_dock.status." + name().toLowerCase(Locale.ROOT));
    }
}
