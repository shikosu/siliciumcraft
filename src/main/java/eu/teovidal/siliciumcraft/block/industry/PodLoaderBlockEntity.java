package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import java.util.Comparator;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Chargeur : range des wafers identiques dans une boîte. C'est ici qu'un lot entre dans une commande.
 *
 * <p>À la main, il prend ce qu'il a. À distance, il attend un lot complet : une étape de procédé dure autant pour un
 * wafer que pour vingt-cinq.
 */
final class PodLoaderBlockEntity extends PodMachineBlockEntity {

    /** Durée par wafer, en ticks : cinq par seconde. */
    private static final double WAFER_TICKS = 4;

    PodLoaderBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** @return la commande que servirait le prochain lot ; {@code null} si aucune n'en demande */
    @Nullable
    private UUID openOrder() {
        SupervisionStationBlockEntity station = supervisor().get(level);
        return station == null ? null : station.openLotOrder();
    }

    private boolean followsStation() {
        return isRemote() && !isRunning();
    }

    /** @return les wafers les plus nombreux ; vide s'il n'y en a pas. Une commande part de wafers vierges */
    private ItemStack chooseWafers() {
        return supplies().mapToObj(this::stack).filter(stack -> !stack.isEmpty()
                        && (!followsStation() || stack.get(ModDataComponents.WAFER).masks().isEmpty()))
                .max(Comparator.comparingInt(this::alike)).orElse(ItemStack.EMPTY);
    }

    private int alike(ItemStack wafer) {
        return count(stack -> ItemStack.isSameItemSameComponents(stack, wafer));
    }

    @Override
    AssemblyStatus prepare(ItemStack pod) {
        if (!readyPod().isEmpty()) {
            return AssemblyStatus.OUTPUT_FULL;
        }
        ItemStack wafers = chooseWafers();
        return wafers.isEmpty() || isRemote() && alike(wafers) < PodContent.CAPACITY ? AssemblyStatus.NO_WAFERS
                : AssemblyStatus.READY;
    }

    @Override
    boolean isOrdered(ItemStack pod) {
        return followsStation() ? openOrder() != null : super.isOrdered(pod);
    }

    /** Remplit la boîte. Elle ne perd rien si la machine est cassée : les wafers y sont déjà. */
    @Override
    double start(ItemStack pod) {
        ItemStack wafers = chooseWafers().copy();
        int count = Math.min(PodContent.CAPACITY, alike(wafers));
        consume(stack -> ItemStack.isSameItemSameComponents(stack, wafers), count);
        WaferState state = wafers.get(ModDataComponents.WAFER);
        WaferPodItem.fill(pod, new PodContent(state, count));
        UUID order = state.masks().isEmpty() ? openOrder() : null;
        if (order != null) {
            pod.set(ModDataComponents.ORDER, order);
            supervisor().get(level).panelsStarted(order, count);
        }
        return WAFER_TICKS * count;
    }

    @Override
    ItemStack finish(ItemStack pod) {
        return pod;
    }
}
