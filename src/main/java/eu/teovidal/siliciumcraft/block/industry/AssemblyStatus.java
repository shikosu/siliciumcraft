package eu.teovidal.siliciumcraft.block.industry;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Ce que fait une machine de la ligne de montage, affiché par son écran et par le poste de supervision. */
public enum AssemblyStatus {
    /** Pas de panneau. */
    IDLE(false),
    /** Tout est là : il ne manque que l'ordre. */
    READY(false),
    WORKING(false),
    NO_POWER(true),
    /** Plus de place en sortie. */
    OUTPUT_FULL(false),
    /** Le panneau ne porte pas de plan : il ne vient pas de la station de gravure. */
    BLANK_PANEL(true),
    NO_STENCIL(true),
    NO_PASTE(true),
    /** Aucun plan ne correspond au panneau. */
    NO_PLAN(true),
    /** Le plan a un défaut. */
    REFUSED(true),
    /** Le plan a des composants traversants. */
    THROUGH_HOLE(true),
    /** Une bobine ou des puces manquent. */
    MISSING_PARTS(true),
    /** Four éteint. */
    OFF(false),
    HEATING(false);

    private final boolean fault;

    AssemblyStatus(boolean fault) {
        this.fault = fault;
    }

    /** @return vrai si la machine ne repartira pas sans qu'on s'en occupe */
    public boolean isFault() {
        return fault;
    }

    private String key() {
        return "screen.siliciumcraft.assembly.status." + name().toLowerCase(Locale.ROOT);
    }

    /** @param values valeurs citées par le texte, s'il en attend */
    public Component text(Object... values) {
        return Component.translatable(key(), values);
    }

    /** @return un texte court, sans valeurs, pour la liste du poste de supervision */
    public Component shortText() {
        return this == NO_POWER || this == REFUSED || this == THROUGH_HOLE ? Component.translatable(key() + ".short")
                : text();
    }
}
