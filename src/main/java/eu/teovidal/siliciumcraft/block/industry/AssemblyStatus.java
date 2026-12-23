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
    /** Il manque au panneau ses composants traversants : il n'est pas passé par l'inséreuse et la vague. */
    THROUGH_HOLE(true),
    /** Une bobine ou des puces manquent. */
    MISSING_PARTS(true),
    /** Four éteint. */
    OFF(false),
    HEATING(false),
    /** Le panneau attend encore ses composants de surface. */
    SURFACE_PARTS(true),
    /** Plus de soudure dans la machine à vague. */
    NO_SOLDER(true),
    /** Le plan est en cours de vérification. */
    CHECKING(false),
    /** Ligne de gravure sans plan ni poste. */
    PLAN_NEEDED(true),
    /** Tout est là, mais aucune commande du poste ne le demande. */
    AWAITING_ORDER(false),
    /** Ligne de composants sans modèle à reproduire. */
    NO_MODEL(true),
    NO_REEL(true),
    /** Une matière manque pour le modèle choisi. */
    MISSING_MATERIALS(true),
    /** Chaque bobine demandée est prête. */
    STOCKED(false),
    /** {@code SEL} désigne une colonne sans modèle. */
    EMPTY_COLUMN(true),
    /** La bobine sous un modèle porte un autre composant. */
    OTHER_REEL(true);

    private final boolean fault;

    AssemblyStatus(boolean fault) {
        this.fault = fault;
    }

    /** @return vrai si la machine ne repartira pas sans qu'on s'en occupe */
    public boolean isFault() {
        return fault;
    }

    /** @return vrai s'il ne manque que l'ordre de travailler */
    public boolean isReady() {
        return this == READY || this == AWAITING_ORDER;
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
        return switch (this) {
            case NO_POWER, REFUSED, THROUGH_HOLE, SURFACE_PARTS, PLAN_NEEDED, AWAITING_ORDER,
                 NO_MODEL, MISSING_MATERIALS, STOCKED, EMPTY_COLUMN, OTHER_REEL ->
                    Component.translatable(key() + ".short");
            default -> text();
        };
    }
}
