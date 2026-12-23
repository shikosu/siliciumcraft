package eu.teovidal.siliciumcraft.block.industry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.menu.SupervisionMenu;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.PanelLayout;
import eu.teovidal.siliciumcraft.sim.industry.ProductionOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Poste de supervision : quatre plans, chacun avec sa commande. Il cherche ses machines le long du câble réseau
 * et leur prête ses plans ; ce sont elles qui lui demandent si elles peuvent travailler.
 */
public class SupervisionStationBlockEntity extends GridDeviceBlockEntity implements MenuProvider {

    /** Plans suivis à la fois. */
    public static final int PLANS = 4;
    /** Tension nominale, en volts. */
    public static final double NOMINAL_V = 24.0;
    /** Puissance permanente, en watts. */
    public static final double NOMINAL_W = 12.0;

    /** Il s'éteint en dessous de la moitié de sa puissance (sans unité). */
    private static final double MIN_POWER_SHARE = 0.5;
    /** Parcours du réseau, en ticks (1 s). */
    private static final int SCAN_PERIOD_TICKS = 20;
    /** Durée d'un lien : deux parcours, pour qu'un seul manqué ne coupe rien. */
    private static final int LINK_TICKS = 2 * SCAN_PERIOD_TICKS;

    /** Parcours sans aucune pièce sur la ligne avant de la dire vide : 1 min, plus qu'un long convoyeur. */
    private static final int EMPTY_SCANS = 60;

    private static final String ORDERS_KEY = "orders";
    private static final String MACHINES_KEY = "machines";
    static final String TAKEN_KEY = "screen.siliciumcraft.supervision_station.taken";

    /**
     * Une machine du réseau, pour l'écran.
     *
     * @param icon   son bloc
     * @param report son état, en clair
     */
    public record MachineLine(ItemStack icon, Component report) {

        static final Codec<MachineLine> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ItemStack.CODEC.fieldOf("icon").forGetter(MachineLine::icon),
                ComponentSerialization.CODEC.fieldOf("report").forGetter(MachineLine::report)
        ).apply(instance, MachineLine::new));

        private boolean isSameAs(MachineLine other) {
            return report.equals(other.report) && ItemStack.isSameItem(icon, other.icon);
        }
    }

    private static final Codec<ProductionOrder> ORDER_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.optionalFieldOf("id", ProductionOrder.NO_ID).forGetter(ProductionOrder::id),
            Codec.INT.fieldOf("requested").forGetter(ProductionOrder::requested),
            Codec.INT.fieldOf("started").forGetter(ProductionOrder::started),
            Codec.INT.fieldOf("finished").forGetter(ProductionOrder::finished),
            Codec.BOOL.fieldOf("active").forGetter(ProductionOrder::active)
    ).apply(instance, ProductionOrder::new));

    private final NonNullList<ItemStack> stacks = NonNullList.withSize(PLANS, ItemStack.EMPTY);
    private final ItemStackHandler items = new ItemStackHandler(stacks) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isOrderable(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            planChanged(slot);
        }
    };
    private final ProductionOrder[] orders = new ProductionOrder[PLANS];
    /** Plans lus, longs à relire. */
    private final Plan[] plans = new Plan[PLANS];
    private List<MachineLine> machines = List.of();
    private int emptyScans;

    public SupervisionStationBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUPERVISION_STATION.get(), pos, state);
        Arrays.fill(orders, ProductionOrder.NONE);
    }

    public static boolean isPlan(ItemStack stack) {
        return stack.is(ModItems.LOGIC_PLAN.get()) || stack.is(ModItems.SCHEMATIC_PLAN.get());
    }

    /** @return vrai si une commande peut porter sur cet objet : un plan de carte, ou les masques d'une puce */
    public static boolean isOrderable(ItemStack stack) {
        return isPlan(stack) || isMasks(stack);
    }

    /** @return vrai si la commande compte des wafers, et non des cartes */
    public static boolean isMasks(ItemStack stack) {
        return stack.has(ModDataComponents.MASKS);
    }

    // ---- Accès -----------------------------------------------------------------------------------

    public ItemStackHandler items() {
        return items;
    }

    public ProductionOrder order(int slot) {
        return orders[slot];
    }

    /** @return les machines trouvées au dernier parcours */
    public List<MachineLine> machines() {
        return machines;
    }

    public boolean isPowered() {
        return voltageV() * currentA() >= MIN_POWER_SHARE * NOMINAL_W;
    }

    @Override
    public GridTerminal terminal() {
        return GridTerminal.Load.fromRating(NOMINAL_V, NOMINAL_W);
    }

    @Nullable
    private Plan planAt(int slot) {
        ItemStack stack = stacks.get(slot);
        if (plans[slot] == null || !plans[slot].isFrom(stack)) {
            plans[slot] = Plan.read(stack);
        }
        return plans[slot];
    }

    /** @return les emplacements qui portent ce plan */
    private IntStream slotsOf(String fingerprint) {
        return IntStream.range(0, PLANS)
                .filter(slot -> planAt(slot) != null && planAt(slot).fingerprint().equals(fingerprint));
    }

    // ---- Ce que lui demandent les machines -----------------------------------------------------------

    /** @return le plan de cette empreinte ; {@code null} s'il ne l'a pas */
    @Nullable
    Plan plan(String fingerprint) {
        return slotsOf(fingerprint).mapToObj(this::planAt).findFirst().orElse(null);
    }

    /** @return l'item qui porte ce plan ; vide s'il ne l'a pas */
    ItemStack planStack(String fingerprint) {
        return slotsOf(fingerprint).mapToObj(stacks::get).findFirst().orElse(ItemStack.EMPTY);
    }

    /** @return les plans dont la commande est en cours */
    List<Plan> activePlans() {
        return IntStream.range(0, PLANS).filter(slot -> orders[slot].active() && planAt(slot) != null)
                .mapToObj(this::planAt).toList();
    }

    /** @return vrai si une commande en cours a besoin de ce composant */
    boolean needsPart(String kindId) {
        return activePlans().stream().anyMatch(plan -> plan.parts() != null
                && plan.parts().discrete().counts().containsKey(kindId));
    }

    /** @return les plans dont il reste des cartes à lancer, dans l'ordre des commandes */
    List<Plan> startablePlans() {
        return IntStream.range(0, PLANS).filter(slot -> orders[slot].mayStart() && planAt(slot) != null)
                .mapToObj(this::planAt).toList();
    }

    /** @return le nombre de panneaux qu'il reste à lancer pour ce plan, à tant de cartes par panneau */
    int panelsToStart(String fingerprint, int boards) {
        return openSlot(fingerprint).map(slot -> Math.ceilDiv(orders[slot].boardsToStart(), boards)).orElse(0);
    }

    /** @return la première commande de puces dont il reste des wafers à lancer ; {@code null} s'il n'y en a pas */
    @Nullable
    UUID openLotOrder() {
        return IntStream.range(0, PLANS).filter(slot -> isMasks(stacks.get(slot)) && orders[slot].mayStart())
                .mapToObj(slot -> orders[slot].id()).findFirst().orElse(null);
    }

    /** @return les masques de cette commande ; {@code null} si elle n'est pas d'ici, ou porte sur des cartes */
    @Nullable
    MaskSet masks(@Nullable UUID order) {
        return slotOf(order).map(slot -> stacks.get(slot).get(ModDataComponents.MASKS)).orElse(null);
    }

    /** @return vrai si une commande au moins est en cours */
    boolean isBusy() {
        return Arrays.stream(orders).anyMatch(ProductionOrder::active);
    }

    /** @return le premier emplacement où il reste des cartes de ce plan à lancer */
    private Optional<Integer> openSlot(String fingerprint) {
        return slotsOf(fingerprint).boxed().filter(slot -> orders[slot].mayStart()).findFirst();
    }

    /** @return la commande où il reste des cartes de ce plan à lancer ; {@code null} s'il n'y en a pas */
    @Nullable
    UUID openOrder(String fingerprint) {
        return openSlot(fingerprint).map(slot -> orders[slot].id()).orElse(null);
    }

    private Optional<Integer> slotOf(@Nullable UUID order) {
        return IntStream.range(0, PLANS).boxed()
                .filter(slot -> order != null && orders[slot].id().equals(order)).findFirst();
    }

    /** @return vrai si cette commande est une des siennes, même arrêtée ou terminée */
    boolean owns(@Nullable UUID order) {
        return slotOf(order).isPresent();
    }

    /** @return vrai si les panneaux de cette commande peuvent avancer */
    boolean letsThrough(@Nullable UUID order) {
        return slotOf(order).filter(slot -> orders[slot].letsThrough()).isPresent();
    }

    /** @param boards nombre de cartes lancées d'un coup */
    void panelsStarted(UUID order, int boards) {
        slotOf(order).ifPresent(slot -> change(slot, found -> found.withStarted(boards)));
    }

    /** Un panneau lancé est redevenu de la matière première. */
    void panelReturned(@Nullable UUID order, int boards) {
        slotOf(order).ifPresent(slot -> change(slot, found -> found.withReturned(boards)));
    }

    void boardsFinished(@Nullable UUID order, int boards) {
        slotOf(order).ifPresent(slot -> change(slot, found -> found.withFinished(boards)));
    }

    // ---- Écran -----------------------------------------------------------------------------------

    /** Lance ou arrête une commande. */
    public void toggle(int slot) {
        if (planAt(slot) != null || isMasks(stacks.get(slot))) {
            change(slot, order -> order.active() ? order.stop()
                    : (isLineEmpty() ? order.abandon() : order).start(UUID.randomUUID()));
        }
    }

    /** @param steps cartes en plus ou en moins ; pour une puce, lots de wafers complets */
    public void addRequested(int slot, int steps) {
        int unit = isMasks(stacks.get(slot)) ? PodContent.CAPACITY : 1;
        change(slot, order -> order.withRequested(order.requested() + steps * unit));
    }

    private void change(int slot, UnaryOperator<ProductionOrder> action) {
        ProductionOrder changed = action.apply(orders[slot]);
        if (!changed.equals(orders[slot])) {
            orders[slot] = changed;
            sync();
        }
    }

    /** Nouveau plan, nouvelle commande : on propose un panneau, ou un lot de wafers. */
    private void planChanged(int slot) {
        Plan plan = planAt(slot);
        int boards = isMasks(stacks.get(slot)) ? PodContent.CAPACITY
                : plan == null || plan.parts() == null ? 0 : PanelLayout.boards(plan.parts().total());
        orders[slot] = ProductionOrder.NONE.withRequested(boards);
        setChanged();
        if (level != null && !level.isClientSide) {
            sync();
        }
    }

    // ---- Fonctionnement ------------------------------------------------------------------------------

    /** @return vrai si aucune machine ne tient de pièce depuis assez longtemps pour qu'aucune ne soit en route */
    private boolean isLineEmpty() {
        return emptyScans >= EMPTY_SCANS;
    }

    /**
     * Toutes les cartes sont lancées et la ligne reste vide : des panneaux ont été retirés ou perdus. On arrête, au
     * lieu de chauffer le four pour rien. On ne relance pas : avec un câble coupé, on viderait le stock.
     */
    private void stopStalledOrders() {
        for (int slot = 0; slot < PLANS; slot++) {
            change(slot, order -> order.active() && !order.mayStart() ? order.abandon() : order);
        }
    }

    void serverTick() {
        long now = level.getGameTime();
        if (Math.floorMod(now + worldPosition.hashCode(), SCAN_PERIOD_TICKS) != 0) {
            return;
        }
        boolean powered = isPowered();
        if (getBlockState().getValue(SupervisionStationBlock.LIT) != powered) {
            level.setBlock(worldPosition, getBlockState().setValue(SupervisionStationBlock.LIT, powered),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        List<MachineLine> found = new ArrayList<>();
        boolean holding = false;
        if (powered) {
            for (Supervised machine : SupervisionNetwork.find(level, worldPosition)) {
                boolean linked = machine.supervisor().renew(worldPosition, now, now + LINK_TICKS);
                holding |= machine.isHoldingWork();
                found.add(new MachineLine(new ItemStack(level.getBlockState(machine.getBlockPos()).getBlock()),
                        linked ? machine.report() : Component.translatable(TAKEN_KEY)));
            }
        }
        emptyScans = holding || found.isEmpty() ? 0 : Math.min(EMPTY_SCANS, emptyScans + 1);
        if (isLineEmpty()) {
            stopStalledOrders();
        }
        boolean same = found.size() == machines.size()
                && IntStream.range(0, found.size()).allMatch(i -> found.get(i).isSameAs(machines.get(i)));
        if (!same) {
            machines = List.copyOf(found);
            sync();
        }
    }

    void dropContents() {
        for (ItemStack stack : stacks) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
        stacks.clear();
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new SupervisionMenu(containerId, inventory, worldPosition, items);
    }

    // ---- Sauvegarde et envoi au client ---------------------------------------------------------------

    private void sync() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, stacks, registries);
        saveOrders(tag);
    }

    private void saveOrders(CompoundTag tag) {
        ORDER_CODEC.listOf().encodeStart(NbtOps.INSTANCE, List.of(orders)).ifSuccess(list -> tag.put(ORDERS_KEY, list));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stacks.clear(); // NonNullList : remet chaque case à vide, sans changer la taille
        ContainerHelper.loadAllItems(tag, stacks, registries);
        List<ProductionOrder> saved = ORDER_CODEC.listOf().parse(NbtOps.INSTANCE, tag.get(ORDERS_KEY))
                .result().orElse(List.of());
        for (int slot = 0; slot < PLANS; slot++) {
            ProductionOrder order = slot < saved.size() ? saved.get(slot) : ProductionOrder.NONE;
            // Commande d'avant les identités : ses panneaux ne se reconnaissent plus, il faut la relancer.
            orders[slot] = order.id().equals(ProductionOrder.NO_ID) ? order.abandon() : order;
        }
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        machines = MachineLine.CODEC.listOf().parse(ops, tag.get(MACHINES_KEY)).resultOrPartial().orElse(List.of());
    }

    /** Commandes et état des machines ; les plans, qui peuvent être gros, passent par le menu. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveOrders(tag);
        MachineLine.CODEC.listOf().encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), machines)
                .ifSuccess(list -> tag.put(MACHINES_KEY, list));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
