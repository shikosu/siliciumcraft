package eu.teovidal.siliciumcraft.fabrication;

import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.design.BoardStacks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.board.BoardDesign;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.schematic.ErcException;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import net.minecraft.world.item.ItemStack;

/**
 * Ce qu'une machine tire d'un plan posé. Long à calculer : la machine le garde tant que
 * {@link #isFrom} est vrai.
 *
 * @param drawing     le dessin, logique ou électronique
 * @param pinout      le brochage choisi, s'il y en a un
 * @param design      la carte décrite ; vide si ses ports ne tiennent pas sur une carte
 * @param fingerprint empreinte de la carte ; vide sans carte
 * @param parts       pièces à souder ; {@code null} si on ne peut pas les compter
 * @param partsRefusal pourquoi on ne peut pas les compter
 */
public record Plan(Object drawing, @Nullable Pinout pinout, Optional<BoardDesign> design,
                   String fingerprint, @Nullable PartsList parts,
                   @Nullable ErcIssue.Code partsRefusal) {

    @Nullable
    private static Object drawingOf(ItemStack stack) {
        Object logic = stack.get(ModDataComponents.LOGIC);
        return logic != null ? logic : stack.get(ModDataComponents.SCHEMATIC);
    }

    /** @return vrai si ce plan vient de ces données ; les comparer par référence suffit, elles sont immuables */
    public boolean isFrom(ItemStack stack) {
        return drawing == drawingOf(stack) && pinout == stack.get(ModDataComponents.PINOUT);
    }

    /** @return le plan que porte cet item ; {@code null} s'il n'en porte pas */
    @Nullable
    public static Plan read(ItemStack stack) {
        Object drawing = drawingOf(stack);
        if (drawing == null) {
            return null;
        }
        Optional<BoardDesign> design = BoardStacks.read(stack);
        PartsList parts = null;
        ErcIssue.Code partsRefusal = null;
        if (design.isPresent()) {
            try {
                parts = design.get().parts();
            } catch (ErcException refused) {
                partsRefusal = refused.issue().code();
            }
        }
        return new Plan(drawing, stack.get(ModDataComponents.PINOUT), design,
                design.map(BoardDesign::fingerprint).orElse(""), parts, partsRefusal);
    }
}
