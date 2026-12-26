package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.cleanroom.CleanRooms;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.fabrication.LotProcesses;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Machine qui travaille un lot de wafers entier. La boîte arrive sur un port, et repart d'un port : par le chariot du
 * rail, par un bras ou à la main. Elle ne passe jamais toute seule d'une machine à sa voisine.
 */
abstract class PodMachineBlockEntity extends AssemblyMachineBlockEntity {

    /** « Couche 3/7, 25 wafers ». */
    static final String LOT_KEY = "screen.siliciumcraft.assembly.lot";

    /** Part de la durée pendant laquelle le lot passe du port d'entrée au port de sortie, à l'écran. */
    private static final double SHIFT_SHARE = 0.08;

    PodMachineBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** @return le lot de cette boîte ; {@code null} si elle est vide */
    static PodContent content(ItemStack pod) {
        return pod.get(ModDataComponents.POD);
    }

    // ---- Ce qu'en voit le chariot ------------------------------------------------------------------

    /** @return vrai si cette boîte peut entrer maintenant */
    boolean takesPod(ItemStack pod) {
        return items().insertItem(AssemblyKind.PANEL_SLOT, pod, true).isEmpty();
    }

    /** @return faux si la machine n'est pas équipée pour ce lot : une autre finesse, un autre plan */
    boolean suits(ItemStack pod) {
        return true;
    }

    /** @return la boîte prête à partir ; vide s'il n'y en a pas */
    ItemStack readyPod() {
        return stack(kind().outputSlot());
    }

    /** @return le nombre de lots dans la machine et sur ses ports */
    int lots() {
        return (stack(AssemblyKind.PANEL_SLOT).isEmpty() ? 0 : 1) + (readyPod().isEmpty() ? 0 : 1) + (isBusy() ? 1 : 0);
    }

    // ---- Travail -----------------------------------------------------------------------------------

    @Override
    AssemblyStatus emptyStatus() {
        return AssemblyStatus.NO_POD;
    }

    @Override
    boolean isVisible(int slot) {
        return slot == AssemblyKind.PANEL_SLOT || slot == kind().outputSlot();
    }

    /** @return défauts qu'ajoute une étape, dans l'air de cette pièce */
    final int addedDefects(Lithography tier) {
        return LotProcesses.addedDefects(tier, isoClass());
    }

    /**
     * L'air que traversent les boîtes : celui du plus sale des deux ports. Les cases de la machine, elles, sont des
     * blocs pleins : elles comptent comme des parois et n'appartiennent à aucune salle. On peut donc encastrer la
     * machine dans un mur, façade vers la salle.
     */
    private int isoClass() {
        return Math.max(portIsoClass(kind().podInput()), portIsoClass(kind().podOutput()));
    }

    /** Une boîte arrive par la façade (à la main, par un bras) ou par le dessus (par le chariot) : le plus propre. */
    private int portIsoClass(int cell) {
        ServerLevel server = (ServerLevel) level;
        BlockPos port = worldPosition.relative(AssemblyMachineBlock.flow(getBlockState()), cell);
        Direction front = getBlockState().getValue(AssemblyMachineBlock.FACING);
        return Math.min(CleanRooms.isoClass(server, port.relative(front)), CleanRooms.isoClass(server, port.above()));
    }

    /** @return la même boîte, dont les wafers en sont à cet état */
    static ItemStack withWafer(ItemStack pod, WaferState wafer) {
        ItemStack result = pod.copy();
        WaferPodItem.fill(result, content(pod).withWafer(wafer));
        return result;
    }

    /** @return combien la machine a d'objets de cette sorte dans ses matières */
    final int count(Predicate<ItemStack> filter) {
        return supplies().map(slot -> filter.test(stack(slot)) ? stack(slot).getCount() : 0).sum();
    }

    /** Consomme des matières, déjà comptées. */
    final void consume(Predicate<ItemStack> filter, int count) {
        int left = count;
        for (int slot : supplies().toArray()) {
            if (left > 0 && filter.test(stack(slot))) {
                left -= items().extractItem(slot, left, false).getCount();
            }
        }
    }

    final IntStream supplies() {
        return IntStream.range(AssemblyKind.FIRST_SUPPLY_SLOT, kind().outputSlot());
    }

    @Override
    public Component report() {
        PodContent lot = content(inside());
        if (status() != AssemblyStatus.WORKING || lot == null || lot.wafer().masks().isEmpty()) {
            return super.report();
        }
        int steps = lot.wafer().masks().get().tier().steps().size();
        return Component.translatable(LOT_KEY, Math.min(steps, lot.wafer().stepsDone() + 1), steps, lot.count());
    }

    // ---- Dessin ------------------------------------------------------------------------------------

    /** Les boîtes, sur les ports : celle qui attend, et celle qu'on travaille ou qui est prête. */
    @Override
    public List<PanelView> panels(double partialTick) {
        ItemStack waiting = stack(AssemblyKind.PANEL_SLOT);
        double from = center(kind().podInput());
        double to = center(kind().podOutput());
        if (from == to) {
            ItemStack shown = isBusy() ? inside() : readyPod().isEmpty() ? waiting : readyPod();
            return shown.isEmpty() ? List.of() : List.of(new PanelView(shown, from));
        }
        List<PanelView> views = new ArrayList<>();
        if (isBusy()) {
            double shift = Math.min(1, progress(partialTick) / SHIFT_SHARE);
            views.add(new PanelView(inside(), from + shift * (to - from)));
            if (shift < 1) {
                return views; // le port d'entrée n'est pas encore libre
            }
        } else if (!readyPod().isEmpty()) {
            views.add(new PanelView(readyPod(), to));
        }
        if (!waiting.isEmpty()) {
            views.add(new PanelView(waiting, from));
        }
        return views;
    }

    private double center(int part) {
        return (part + 0.5) / kind().cells();
    }

    /** En plus du lot travaillé, les boîtes posées sur les ports : le client les dessine. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        NonNullList<ItemStack> visible = NonNullList.withSize(items().getSlots(), ItemStack.EMPTY);
        IntStream.range(0, visible.size()).filter(this::isVisible).forEach(slot -> visible.set(slot, stack(slot)));
        ContainerHelper.saveAllItems(tag, visible, registries);
        return tag;
    }

    /** L'écran et le dessin lisent le lot : on l'envoie en entier, il est petit. */
    @Override
    ItemStack sentInside() {
        return inside();
    }
}
