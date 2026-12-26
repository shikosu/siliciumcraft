package eu.teovidal.siliciumcraft.progression;

import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.item.MacroPlanItem;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import eu.teovidal.siliciumcraft.sim.silicon.MacroUnlock;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** L'établi logique écrit un plan de puce d'après les inventions du joueur. */
public final class MacroPlans {

    public static final String WRITTEN_KEY = "message.siliciumcraft.macro_plan.written";
    public static final String LOCKED_KEY = "message.siliciumcraft.macro_plan.locked";

    private MacroPlans() {
        // Classe utilitaire : pas d'instance.
    }

    private static List<GateModel> gates(ServerPlayer player) {
        return player.getData(ModAttachments.INVENTIONS).list().stream().map(Invention::gateModel).toList();
    }

    /** @return vrai si les portes que connaît ce joueur suffisent au plan du processeur de référence */
    static boolean opensReferenceCpu(ServerPlayer player) {
        return MacroUnlock.unlock(MacroKind.CPU, gates(player)).isPresent();
    }

    /**
     * Écrit sur le plan la puce permise qui suit celle qu'il porte (RAM, ROM, CPU, régulateur, AOP, AOP audio, OTA, puis
     * de nouveau RAM) : des clics successifs les font défiler. Le processeur est recalculé à chaque fois, avec les meilleures
     * portes du joueur.
     */
    public static void write(ServerPlayer player, ItemStack plan) {
        List<GateModel> inventions = gates(player);
        MacroSpec current = plan.get(ModDataComponents.MACRO);
        int from = current == null ? 0 : current.kind().ordinal() + 1;
        MacroKind[] kinds = MacroKind.values();
        for (int step = 0; step < kinds.length; step++) {
            Optional<MacroSpec> found = MacroUnlock.unlock(kinds[(from + step) % kinds.length], inventions);
            if (found.isPresent()) {
                plan.set(ModDataComponents.MACRO, found.get());
                if (found.get().kind() == MacroKind.CPU) {
                    Milestone.REFERENCE_CPU.reachedBy(player);
                }
                player.displayClientMessage(Component.translatable(WRITTEN_KEY,
                        Component.translatable(MacroPlanItem.kindKey(found.get().kind()))), true);
                return;
            }
        }
        player.displayClientMessage(Component.translatable(LOCKED_KEY), true);
    }
}
