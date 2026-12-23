package eu.teovidal.siliciumcraft.menu;

import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.MachineStatus;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModMenus;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import net.minecraft.network.RegistryFriendlyByteBuf;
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

/**
 * Menu commun à toutes les machines de fabrication.
 *
 * <p>Notion Minecraft, <b>Menu</b> : l'objet qui relie un écran à un inventaire. Il existe en double,
 * sur le serveur (qui fait autorité) et sur le client (une copie synchronisée) : les emplacements
 * sont recopiés automatiquement, les autres valeurs passent par {@link ContainerData}.
 */
public class MachineMenu extends AbstractContainerMenu {

    public static final int DATA_STATUS = 0;
    public static final int DATA_PROGRESS = 1;
    public static final int DATA_REFUSAL = 2;
    /** Première valeur des composants. */
    public static final int DATA_COMPONENTS = 3;
    /** Besoin et quantité détenue, chacun sur deux valeurs : le réseau n'en transmet que 16 bits. */
    public static final int VALUES_PER_COMPONENT = 4;
    /** Puces différentes affichées, au plus ; les suivantes sont soudées quand même. */
    public static final int MAX_CHIP_LINES = 12;
    /** Valeur de {@link #DATA_PROGRESS} pour une opération terminée. */
    public static final int PROGRESS_SCALE = 1000;

    public static final int WIDTH = 176;
    public static final int TOP_SLOTS_Y = 22;
    public static final int OUTPUT_X = 134;
    /** Fin des entrées, alignées à droite contre la barre de progression ; il y a la place pour trois. */
    private static final int INPUTS_END_X = 62;
    private static final int COMPONENTS_Y = 70;
    private static final int PLAYER_INVENTORY_Y = 80;
    private static final int PLAYER_INVENTORY_Y_WITH_COMPONENTS = 118;
    private static final int GRID_X = 8;
    private static final int SLOT_SPACING = 18;
    private static final int COLUMNS = 9;
    private static final int INVENTORY_ROWS = 3;
    private static final int HOTBAR_OFFSET_Y = 58;
    /** Hauteur sous le haut de l'inventaire du joueur. */
    private static final int BOTTOM_HEIGHT = 82;

    /** Marge ajoutée à la portée du joueur, en blocs, comme pour les coffres. */
    private static final double REACH_MARGIN = 4.0;

    private final MachineKind kind;
    private final IItemHandlerModifiable items;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Côté client : inventaire vide, rempli par la synchronisation. */
    public MachineMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readEnum(MachineKind.class));
    }

    private MachineMenu(int containerId, Inventory inventory, MachineKind kind) {
        this(containerId, inventory, kind, clientItems(kind), new SimpleContainerData(dataCount()),
                ContainerLevelAccess.NULL, () -> { });
    }

    /** @param changed appelé quand un clic modifie directement une pile de la machine */
    public MachineMenu(int containerId, Inventory inventory, MachineKind kind, IItemHandlerModifiable items,
                       ContainerData data, ContainerLevelAccess access, Runnable changed) {
        super(ModMenus.MACHINE.get(), containerId);
        this.kind = kind;
        this.items = items;
        this.data = data;
        this.access = access;
        for (int slot = 0; slot < kind.slotCount(); slot++) {
            addSlot(new SlotItemHandler(items, slot, slotX(slot), slotY(slot)) {
                @Override
                public void setChanged() {
                    changed.run(); // un maj-clic agrandit la pile sur place, sans passer par l'inventaire
                }
            });
        }
        int top = playerInventoryY();
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                addSlot(new Slot(inventory, column + (row + 1) * COLUMNS, GRID_X + column * SLOT_SPACING,
                        top + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < COLUMNS; column++) {
            addSlot(new Slot(inventory, column, GRID_X + column * SLOT_SPACING, top + HOTBAR_OFFSET_Y));
        }
        addDataSlots(data);
    }

    private static IItemHandlerModifiable clientItems(MachineKind kind) {
        return new ItemStackHandler(kind.slotCount()) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return kind.accepts(slot, stack);
            }
        };
    }

    public static int dataCount() {
        return DATA_COMPONENTS + (ModItems.components().size() + MAX_CHIP_LINES) * VALUES_PER_COMPONENT;
    }

    private int slotX(int slot) {
        if (slot >= kind.outputSlot()) {
            return OUTPUT_X + (slot - kind.outputSlot()) * SLOT_SPACING;
        }
        return slot < kind.inputSlots() ? INPUTS_END_X + (slot - kind.inputSlots()) * SLOT_SPACING
                : GRID_X + (slot - kind.inputSlots()) % COLUMNS * SLOT_SPACING;
    }

    private int slotY(int slot) {
        return slot < kind.inputSlots() || slot >= kind.outputSlot() ? TOP_SLOTS_Y
                : COMPONENTS_Y + (slot - kind.inputSlots()) / COLUMNS * SLOT_SPACING;
    }

    public MachineKind kind() {
        return kind;
    }

    public int playerInventoryY() {
        return kind.materialSlots() > 0 ? PLAYER_INVENTORY_Y_WITH_COMPONENTS : PLAYER_INVENTORY_Y;
    }

    public int height() {
        return playerInventoryY() + BOTTOM_HEIGHT;
    }

    public MachineStatus status() {
        return MachineStatus.values()[data.get(DATA_STATUS)];
    }

    /** @return le défaut du plan, quand l'état est {@link MachineStatus#REFUSED} */
    public ErcIssue.Code refusal() {
        return ErcIssue.Code.values()[data.get(DATA_REFUSAL)];
    }

    /** @return avancement entre 0 et 1 */
    public float progress() {
        return data.get(DATA_PROGRESS) / (float) PROGRESS_SCALE;
    }

    /** @param index rang du composant dans {@link ModItems#components()} ; les puces viennent ensuite */
    public int required(int index) {
        return componentValue(index, 0);
    }

    /** @return composants déjà soudés ou présents dans la machine */
    public int owned(int index) {
        return componentValue(index, 2);
    }

    private int componentValue(int index, int offset) {
        int low = DATA_COMPONENTS + index * VALUES_PER_COMPONENT + offset;
        return (data.get(low) & 0xFFFF) | (data.get(low + 1) & 0xFFFF) << 16;
    }

    /** Maj-clic : de la machine vers le joueur, ou du joueur vers les entrées. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < kind.slotCount()
                ? moveItemStackTo(stack, kind.slotCount(), slots.size(), true)
                : moveItemStackTo(stack, 0, kind.outputSlot(), false);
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

    /** Le menu se ferme si la machine est cassée ou remplacée, ou si le joueur s'éloigne. */
    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockEntity(pos) instanceof MachineBlockEntity machine
                && machine.items() == items && player.canInteractWithBlock(pos, REACH_MARGIN), true);
    }
}
