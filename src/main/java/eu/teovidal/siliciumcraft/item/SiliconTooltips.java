package eu.teovidal.siliciumcraft.item;

import java.util.List;

import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Lignes communes aux infobulles du silicium. */
public final class SiliconTooltips {

    public static final String TIER_KEY = "tooltip.siliciumcraft.silicon.tier";

    private SiliconTooltips() {
        // Classe utilitaire : pas d'instance.
    }

    /** Ajoute le nom du plan et le tier de gravure. */
    static void addDesign(List<Component> tooltip, String name, Lithography tier) {
        Component shown = name.isBlank()
                ? Component.translatable(DesignedPlateItem.UNNAMED_KEY) : Component.literal(name);
        tooltip.add(Component.translatable(DesignedPlateItem.DESIGN_KEY, shown).withStyle(ChatFormatting.AQUA));
        add(tooltip, TIER_KEY, tier.name());
    }

    static void addDetail(List<Component> tooltip, String key, Object... arguments) {
        tooltip.add(Component.translatable(key, arguments).withStyle(ChatFormatting.DARK_GRAY));
    }

    static void add(List<Component> tooltip, String key, Object... arguments) {
        tooltip.add(Component.translatable(key, arguments).withStyle(ChatFormatting.GRAY));
    }
}
