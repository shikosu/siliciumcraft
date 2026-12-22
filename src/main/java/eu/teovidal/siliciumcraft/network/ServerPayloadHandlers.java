package eu.teovidal.siliciumcraft.network;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.schematic.DesignValidator;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Réception des paquets des clients. Rien de ce qu'ils disent n'est cru sans vérification. */
public final class ServerPayloadHandlers {

    /** Marge au-delà de la portée du joueur, en blocs : celle des coffres et fours vanilla. */
    private static final double REACH_MARGIN = 4.0;

    private ServerPayloadHandlers() {
        // Classe utilitaire : pas d'instance.
    }

    static void saveDesign(SaveDesignPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, save(player, payload));
        }
    }

    /** Enregistre le schéma si tout est en règle. */
    public static SaveDesignResultPayload save(ServerPlayer player, SaveDesignPayload payload) {
        ItemStack plan = player.getItemInHand(payload.hand());
        BlockPos pos = payload.pos();
        // La portée d'abord : le bloc n'est lu que près du joueur, donc dans un chunk chargé.
        if (!player.isAlive() || player.isSpectator() || !plan.is(ModItems.SCHEMATIC_PLAN)
                || !player.canInteractWithBlock(pos, REACH_MARGIN)
                || !player.level().getBlockState(pos).is(ModBlocks.ELECTRONIC_WORKBENCH)) {
            return new SaveDesignResultPayload(false, List.of());
        }
        List<ErcIssue> issues = DesignValidator.validate(payload.design());
        if (issues.isEmpty()) {
            plan.set(ModDataComponents.SCHEMATIC, payload.design());
        }
        return new SaveDesignResultPayload(issues.isEmpty(), issues);
    }
}
