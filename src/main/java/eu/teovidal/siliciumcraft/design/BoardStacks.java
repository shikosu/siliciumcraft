package eu.teovidal.siliciumcraft.design;

import java.util.Optional;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import net.minecraft.world.item.ItemStack;

/** Lit et écrit ce qui définit une carte sur un item : un plan ou une carte fabriquée. */
public final class BoardStacks {

    private BoardStacks() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * Le brochage est complété au passage : les ports que le joueur n'a pas placés, ou qui ont changé
     * depuis, le sont automatiquement.
     *
     * @return vide si l'item ne porte pas de plan, ou si ses ports ne tiennent pas sur une carte
     */
    public static Optional<BoardDesign> read(ItemStack stack) {
        LogicDesign logic = stack.get(ModDataComponents.LOGIC);
        if (logic == null) {
            return Optional.empty();
        }
        return stack.getOrDefault(ModDataComponents.PINOUT, Pinout.EMPTY).complete(BoardPort.of(logic))
                .map(pinout -> new BoardDesign.Logic(logic, pinout));
    }

    public static void write(ItemStack stack, BoardDesign design) {
        switch (design) {
            case BoardDesign.Logic logic -> stack.set(ModDataComponents.LOGIC, logic.design());
        }
        stack.set(ModDataComponents.PINOUT, design.pinout());
    }
}
