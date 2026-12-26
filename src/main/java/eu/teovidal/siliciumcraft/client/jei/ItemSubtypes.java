package eu.teovidal.siliciumcraft.client.jei;

import eu.teovidal.siliciumcraft.design.PodContent;
import java.util.List;
import java.util.function.Function;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.design.CardStacks;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.world.item.ItemStack;

/**
 * Pour JEI, deux piles du même item sont la même chose : une puce RAM et un processeur n'auraient qu'une
 * page à eux deux. On lui dit ici ce qui distingue vraiment deux piles. Le nom du plan et les performances
 * n'en font pas partie : le wafer d'un joueur doit retrouver la recette de l'étape où il en est, et une puce
 * qu'il a dessinée, celle du testeur.
 */
final class ItemSubtypes {

    private ItemSubtypes() {
        // Classe utilitaire : pas d'instance.
    }

    /** @param key ce qui distingue une pile ; {@code null} pour la version de base de l'item */
    private record Interpreter(Function<ItemStack, Object> key) implements ISubtypeInterpreter<ItemStack> {

        @Override
        @Nullable
        public Object getSubtypeData(ItemStack stack, UidContext context) {
            return key.apply(stack);
        }

        /** Ancien format de JEI, encore exigé par l'interface ; il ne sert qu'à relire de vieux favoris. */
        @Override
        public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
            Object data = key.apply(stack);
            return data == null ? "" : data.toString();
        }
    }

    static void register(ISubtypeRegistration registration) {
        registration.registerSubtypeInterpreter(ModItems.WAFER.get(), new Interpreter(ItemSubtypes::wafer));
        registration.registerSubtypeInterpreter(ModItems.MASK_SET.get(), new Interpreter(stack -> {
            MaskSet masks = stack.get(ModDataComponents.MASKS);
            return masks == null ? null : masks.tier();
        }));
        registration.registerSubtypeInterpreter(ModItems.CHIP.get(), new Interpreter(ItemSubtypes::chip));
        registration.registerSubtypeInterpreter(ModItems.COMPONENT_REEL.get(), new Interpreter(stack -> {
            ReelContent content = stack.get(ModDataComponents.REEL);
            return content == null ? null : content.item();
        }));
        // Les fiches ne montrent qu'un exemple : une boîte retrouve celles des machines où elle peut aller.
        registration.registerSubtypeInterpreter(ModItems.WAFER_POD.get(), new Interpreter(stack -> {
            PodContent content = stack.get(ModDataComponents.POD);
            return content == null ? null : content.stage();
        }));
        registration.registerSubtypeInterpreter(ModItems.MACRO_PLAN.get(), new Interpreter(stack -> {
            MacroSpec spec = stack.get(ModDataComponents.MACRO);
            return spec == null ? null : spec.kind();
        }));
        Interpreter card = new Interpreter(ItemSubtypes::card);
        registration.registerSubtypeInterpreter(ModItems.RAM_CARD.get(), card);
        registration.registerSubtypeInterpreter(ModItems.ROM_CARD.get(), card);
        registration.registerSubtypeInterpreter(ModItems.CPU_CARD.get(), card);
    }

    /** Un wafer se distingue par la finesse de sa gravure et par l'étape où il en est. */
    @Nullable
    private static Object wafer(ItemStack stack) {
        WaferState state = stack.get(ModDataComponents.WAFER);
        return state == null || state.tier().isEmpty() ? null
                : List.of(state.tier().get(), state.stepsDone(), state.exposed());
    }

    /**
     * Une RAM T1 et une RAM T3 n'ont pas la même capacité, et ne vont pas ensemble sur une carte. Une puce
     * dessinée par le joueur est la version de base de l'item.
     */
    @Nullable
    private static Object chip(ItemStack stack) {
        MacroSpec spec = stack.get(ModDataComponents.MACRO);
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        return spec == null || chip == null ? null : List.of(spec.kind(), chip.key().tier());
    }

    /** Une carte est vierge, montée ou programmée. */
    @Nullable
    private static Object card(ItemStack stack) {
        return CardStacks.chips(stack).isEmpty() ? null
                : stack.has(ModDataComponents.PROGRAM) ? "programmed" : "mounted";
    }
}
