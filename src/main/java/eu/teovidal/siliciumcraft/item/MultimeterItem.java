package eu.teovidal.siliciumcraft.item;

import java.util.Locale;

import eu.teovidal.siliciumcraft.block.BusCableBlockEntity;
import eu.teovidal.siliciumcraft.board.BoardManager;
import eu.teovidal.siliciumcraft.energy.GridBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Multimètre : un clic droit sur un câble ou un appareil affiche U, I et P dans la barre
 * d'action (la ligne au-dessus de l'inventaire rapide).
 *
 * <p>U est mesurée par rapport à la masse commune. I est le courant qui traverse le câble,
 * ou celui de l'appareil. P = U·I est donc la puissance <i>transportée</i> par le câble, et
 * non celle qu'il perd en chaleur.
 */
public class MultimeterItem extends Item {

    /** Clé de traduction de l'affichage : trois arguments, U, I et P. */
    public static final String READING_KEY = "message.siliciumcraft.multimeter";

    /** Sur un câble de bus, il sert de sonde logique ; un argument, la valeur. */
    public static final String BUS_KEY = "message.siliciumcraft.multimeter.bus";

    public MultimeterItem(Properties properties) {
        super(properties);
    }

    /**
     * {@code onItemUseFirst} (ajout de NeoForge) passe <b>avant</b> l'action du bloc,
     * contrairement à {@code useOn}. C'est nécessaire ici : sinon un clic sur la dynamo la
     * ferait tourner au lieu de la mesurer.
     */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        BlockEntity target = context.getLevel().getBlockEntity(context.getClickedPos());
        if (target instanceof BusCableBlockEntity) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                BoardManager.get(player.serverLevel()).signals().readingAt(context.getClickedPos())
                        .ifPresent(bus -> player.displayClientMessage(Component.translatable(BUS_KEY,
                                bus.word().text(0, bus.width())), true));
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        if (!(target instanceof GridBlockEntity node)) {
            return InteractionResult.PASS; // pas un élément du réseau : comportement normal
        }
        // Les mesures n'existent que sur le serveur, qui connaît aussi la langue du joueur.
        if (context.getPlayer() instanceof ServerPlayer player) {
            Locale locale = Locale.forLanguageTag(player.clientInformation().language().replace('_', '-'));
            double voltageV = node.voltageV();
            double currentA = Math.abs(node.currentA());
            player.displayClientMessage(Component.translatable(READING_KEY,
                    EngineeringFormat.format(voltageV, "V", locale),
                    EngineeringFormat.format(currentA, "A", locale),
                    EngineeringFormat.format(Math.abs(voltageV) * currentA, "W", locale)), true);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }
}
