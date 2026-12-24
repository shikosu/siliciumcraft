package eu.teovidal.siliciumcraft.design;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.BoardPort;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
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
        return assemble(stack.get(ModDataComponents.LOGIC), stack.get(ModDataComponents.SCHEMATIC),
                stack.get(ModDataComponents.PINOUT));
    }

    /**
     * Réunit les trois morceaux qui définissent une carte. Un seul des deux plans est attendu ; le
     * plan logique l'emporte.
     *
     * @return vide sans plan, ou si ses ports ne tiennent pas sur une carte
     */
    public static Optional<BoardDesign> assemble(@Nullable LogicDesign logic,
                                                 @Nullable SchematicDesign schematic,
                                                 @Nullable Pinout chosen) {
        Pinout pinout = chosen == null ? Pinout.EMPTY : chosen;
        if (logic != null) {
            return pinout.complete(BoardPort.of(logic)).map(full -> new BoardDesign.Logic(logic, full));
        }
        if (schematic != null) {
            return pinout.complete(BoardPort.of(schematic))
                    .map(full -> new BoardDesign.Analog(schematic, full));
        }
        return Optional.empty();
    }

    /**
     * Range sur un plan le brochage envoyé par un éditeur, adapté aux ports du plan : ce que dit le
     * client n'est pas cru tel quel.
     *
     * @param ports ports du plan ; s'ils sont trop nombreux pour une carte, le plan reste sans brochage
     */
    public static void writePinout(ItemStack plan, Pinout chosen, List<BoardPort> ports) {
        chosen.complete(ports).ifPresentOrElse(
                pinout -> plan.set(ModDataComponents.PINOUT, pinout),
                () -> plan.remove(ModDataComponents.PINOUT));
    }

    /** @return des cartes montées de ce plan, à son nom */
    public static ItemStack card(BoardDesign design, int count) {
        ItemStack card = ModItems.PCB.toStack(count);
        write(card, design);
        if (!design.name().isBlank()) {
            card.set(DataComponents.ITEM_NAME, Component.literal(design.name()));
        }
        return card;
    }

    public static void write(ItemStack stack, BoardDesign design) {
        switch (design) {
            case BoardDesign.Logic logic -> stack.set(ModDataComponents.LOGIC, logic.design());
            case BoardDesign.Analog analog -> stack.set(ModDataComponents.SCHEMATIC, analog.design());
        }
        stack.set(ModDataComponents.PINOUT, design.pinout());
    }
}
