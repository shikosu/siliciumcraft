package eu.teovidal.siliciumcraft.design;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.item.CardItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.computer.CardChip;
import eu.teovidal.siliciumcraft.sim.computer.CardContent;
import eu.teovidal.siliciumcraft.sim.computer.CardKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Les puces d'une carte, rangées dans {@code minecraft:container}, comme le contenu d'une boîte de
 * Shulker : une puce par case.
 */
public final class CardStacks {

    private CardStacks() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return la sorte de carte ; vide si cet item n'en est pas une */
    public static Optional<CardKind> kind(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof CardItem card
                ? Optional.of(card.kind()) : Optional.empty();
    }

    /** @return des copies des puces montées */
    public static List<ItemStack> chips(ItemStack card) {
        return card.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                .nonEmptyStream().map(ItemStack::copy).toList();
    }

    /** @return une carte portant ces puces, une par case */
    public static ItemStack mount(ItemStack blank, List<ItemStack> chips) {
        ItemStack card = blank.copyWithCount(1);
        card.set(DataComponents.CONTAINER,
                ItemContainerContents.fromItems(chips.stream().map(chip -> chip.copyWithCount(1)).toList()));
        return card;
    }

    /** @return la carte vierge ; son programme part avec les puces, puisqu'il est dedans */
    public static ItemStack dismount(ItemStack card) {
        ItemStack blank = card.copyWithCount(1);
        blank.remove(DataComponents.CONTAINER);
        blank.remove(ModDataComponents.PROGRAM);
        blank.remove(ModDataComponents.SYMBOLS);
        return blank;
    }

    /** @return ce qu'est cette puce ; vide si cet item n'est pas une puce */
    public static Optional<CardChip> chip(ItemStack stack) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        return chip == null ? Optional.empty()
                : Optional.of(new CardChip(chip.key(), Optional.ofNullable(stack.get(ModDataComponents.MACRO))));
    }

    /**
     * @return vrai si cette puce peut se monter sur cette sorte de carte ; une carte processeur accepte aussi
     *         une puce logique du joueur, que le châssis refusera tant qu'elle n'est pas certifiée
     */
    public static boolean fits(CardKind card, ItemStack stack) {
        Optional<CardChip> chip = chip(stack);
        if (chip.isEmpty()) {
            return false;
        }
        Optional<MacroKind> macro = chip.get().macro().map(MacroSpec::kind);
        return switch (card) {
            case RAM -> macro.equals(Optional.of(MacroKind.RAM));
            case ROM -> macro.equals(Optional.of(MacroKind.ROM));
            case CPU -> macro.equals(Optional.of(MacroKind.CPU))
                    || macro.isEmpty() && stack.has(ModDataComponents.LOGIC);
            case POWER, IO -> false;
        };
    }

    /** @return la carte et ses puces, sans rien du jeu ; vide si cet item n'est pas une carte */
    public static Optional<CardContent> content(ItemStack card) {
        return kind(card).map(kind -> new CardContent(kind,
                chips(card).stream().flatMap(stack -> chip(stack).stream()).toList()));
    }
}
