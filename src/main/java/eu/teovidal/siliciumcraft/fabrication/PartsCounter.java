package eu.teovidal.siliciumcraft.fabrication;

import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import java.util.List;
import java.util.Map;

/** Machine qui monte des composants : ce que demande son plan, et ce qu'elle a déjà. */
public interface PartsCounter {

    /** @return les composants à monter, par type ; vide sans plan */
    Map<String, Integer> requiredComponents();

    /** @return composants de ce type déjà montés ou en attente dans la machine */
    int ownedComponents(String kindId);

    /** @return les puces à monter */
    List<PartsList.Chips> requiredChips();

    /** @return ces puces, déjà montées ou en attente dans la machine */
    int ownedChips(ChipKey key);
}
