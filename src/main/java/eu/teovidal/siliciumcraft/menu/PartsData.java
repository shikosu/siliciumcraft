package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.fabrication.PartsCounter;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import java.util.List;
import net.minecraft.world.inventory.ContainerData;

/**
 * Besoins et stocks d'une machine qui monte des composants, rangés dans les valeurs d'un menu : une ligne par
 * type de composant, puis une par puce du plan. Chaque ligne a le besoin et la quantité détenue, sur deux
 * valeurs chacun : le réseau n'en transmet que 16 bits.
 */
public final class PartsData {

    private static final int VALUES_PER_LINE = 4;
    /** Puces différentes affichées, au plus ; les suivantes sont montées quand même. */
    public static final int MAX_CHIP_LINES = 12;

    private PartsData() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return le nombre de lignes, vides comprises */
    public static int lines() {
        return ModItems.components().size() + MAX_CHIP_LINES;
    }

    /** @return le nombre de valeurs à réserver dans le menu */
    public static int size() {
        return lines() * VALUES_PER_LINE;
    }

    /** Côté serveur. @return la valeur numéro {@code offset}, poids faible d'abord */
    public static int encode(PartsCounter counter, int offset) {
        int part = offset % VALUES_PER_LINE;
        int value = lineValue(counter, offset / VALUES_PER_LINE, part < 2);
        return part % 2 == 0 ? value & 0xFFFF : value >>> 16;
    }

    private static int lineValue(PartsCounter counter, int line, boolean required) {
        int kinds = ModItems.components().size();
        if (line < kinds) {
            String id = ModItems.components().get(line).getId().getPath();
            return required ? counter.requiredComponents().getOrDefault(id, 0) : counter.ownedComponents(id);
        }
        List<PartsList.Chips> chips = counter.requiredChips();
        if (line - kinds >= chips.size()) {
            return 0;
        }
        PartsList.Chips chip = chips.get(line - kinds);
        return required ? chip.count() : counter.ownedChips(chip.key());
    }

    /**
     * Côté client.
     *
     * @param first première valeur de la zone réservée
     * @param line  rang du composant dans {@link ModItems#components()} ; les puces viennent ensuite
     */
    public static int required(ContainerData data, int first, int line) {
        return decode(data, first + line * VALUES_PER_LINE);
    }

    public static int owned(ContainerData data, int first, int line) {
        return decode(data, first + line * VALUES_PER_LINE + 2);
    }

    private static int decode(ContainerData data, int low) {
        return (data.get(low) & 0xFFFF) | (data.get(low + 1) & 0xFFFF) << 16;
    }
}
