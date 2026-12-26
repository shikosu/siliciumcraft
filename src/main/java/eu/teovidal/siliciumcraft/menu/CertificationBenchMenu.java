package eu.teovidal.siliciumcraft.menu;

import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.block.BenchStatus;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlockEntity;
import eu.teovidal.siliciumcraft.network.CertificationVerdictPayload;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Menu du banc de certification : son emplacement, son état et son verdict. L'état passe par deux nombres ;
 * le verdict, qui porte du texte, par un paquet envoyé quand il change. Le client ne renvoie rien.
 */
public class CertificationBenchMenu extends AbstractContainerMenu {

    public static final int DATA_STATUS = 0;
    public static final int DATA_TESTS_DONE = 1;
    public static final int DATA_COUNT = 2;

    public static final int WIDTH = 230;
    public static final int SLOT_X = 8;
    public static final int SLOT_Y = 18;
    public static final int PLAYER_INVENTORY_Y = 152;
    public static final int HEIGHT = PLAYER_INVENTORY_Y + 82;
    public static final int INVENTORY_X = (WIDTH - 9 * 18) / 2 + 1;

    private static final int SLOT_SPACING = 18;
    private static final int COLUMNS = 9;
    private static final int INVENTORY_ROWS = 3;
    private static final int HOTBAR_OFFSET_Y = 58;
    /** Marge ajoutée à la portée du joueur, en blocs, comme pour les coffres. */
    private static final double REACH_MARGIN = 4.0;

    private final IItemHandlerModifiable items;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final Player player;
    /** Le banc, côté serveur ; {@code null} côté client. */
    @Nullable
    private final CertificationBenchBlockEntity bench;
    /** Serveur : dernier verdict envoyé. Client : dernier verdict reçu. */
    private Optional<CertificationReport> verdict = Optional.empty();

    /** Côté client : emplacement vide, rempli par la synchronisation. */
    public CertificationBenchMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, clientItems(), null, new SimpleContainerData(DATA_COUNT),
                ContainerLevelAccess.NULL);
    }

    public CertificationBenchMenu(int containerId, Inventory inventory, CertificationBenchBlockEntity bench,
                                  ContainerData data, ContainerLevelAccess access) {
        this(containerId, inventory, bench.items(), bench, data, access);
    }

    private CertificationBenchMenu(int containerId, Inventory inventory, IItemHandlerModifiable items,
                                   @Nullable CertificationBenchBlockEntity bench, ContainerData data,
                                   ContainerLevelAccess access) {
        super(ModMenus.CERTIFICATION_BENCH.get(), containerId);
        this.items = items;
        this.bench = bench;
        this.data = data;
        this.access = access;
        this.player = inventory.player;
        addSlot(new SlotItemHandler(items, 0, SLOT_X, SLOT_Y));
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                addSlot(new Slot(inventory, column + (row + 1) * COLUMNS, INVENTORY_X + column * SLOT_SPACING,
                        PLAYER_INVENTORY_Y + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < COLUMNS; column++) {
            addSlot(new Slot(inventory, column, INVENTORY_X + column * SLOT_SPACING,
                    PLAYER_INVENTORY_Y + HOTBAR_OFFSET_Y));
        }
        addDataSlots(data);
    }

    private static IItemHandlerModifiable clientItems() {
        return new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return CertificationBenchBlockEntity.accepts(stack);
            }

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }
        };
    }

    public BenchStatus status() {
        return BenchStatus.values()[data.get(DATA_STATUS)];
    }

    public int testsDone() {
        return data.get(DATA_TESTS_DONE);
    }

    public Optional<CertificationReport> verdict() {
        return verdict;
    }

    /** Côté client : verdict reçu du serveur. */
    public void showVerdict(Optional<CertificationReport> received) {
        verdict = received;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (bench != null && player instanceof ServerPlayer serverPlayer && !verdict.equals(bench.verdict())) {
            verdict = bench.verdict();
            PacketDistributor.sendToPlayer(serverPlayer, new CertificationVerdictPayload(containerId, verdict));
        }
    }

    /** Maj-clic : du banc vers le joueur, ou du joueur vers le banc. */
    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index == 0
                ? moveItemStackTo(stack, 1, slots.size(), true)
                : moveItemStackTo(stack, 0, 1, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    /** Le menu se ferme si le banc est cassé ou remplacé, ou si le joueur s'éloigne. */
    @Override
    public boolean stillValid(Player viewer) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof CertificationBenchBlockEntity found
                && found.items() == items && viewer.canInteractWithBlock(pos, REACH_MARGIN), true);
    }
}
