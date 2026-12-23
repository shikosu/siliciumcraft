package eu.teovidal.siliciumcraft.block;

import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridManager;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.menu.CombustionGeneratorMenu;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.sim.grid.PowerLimiter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Générateur posé : source de Thévenin (E réglable, R_int en série) tant qu'il brûle.
 *
 * <p>R_int est tenue par un {@link PowerLimiter} : 5 % de chute à pleine puissance, puis elle augmente en
 * surcharge pour que E·I reste égal à P_max, à toutes les consignes.
 *
 * <p>Combustible : la source fournit E·I, pertes internes comprises, et un tick de combustion de four
 * paie 40 J. Sans charge, il consomme le ralenti (5 % de la puissance maximale, soit 40 W).
 */
public class CombustionGeneratorBlockEntity extends GridDeviceBlockEntity implements MenuProvider {

    private static final int[] VOLTAGES_V = {12, 24, 48};
    /** Puissance maximale fournie au réseau, en watts. */
    private static final double MAX_POWER_W = 800.0;
    /** Puissance consommée au ralenti, en watts. */
    private static final double IDLE_W = 0.05 * MAX_POWER_W;
    /** Énergie électrique d'un tick de combustion de four, en joules. */
    public static final double JOULES_PER_BURN_TICK = 40.0;

    private static final String FUEL_KEY = "fuel";
    private static final String VOLTAGE_KEY = "voltage_v";
    private static final String STORED_KEY = "stored_j";
    private static final String LAST_FUEL_KEY = "last_fuel_j";
    private static final String RUNNING_KEY = "running";

    private final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isFuel(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final IItemHandler automation = new Automation(fuel);

    private final PowerLimiter limiter = new PowerLimiter(MAX_POWER_W);
    private int voltageIndex;
    /** Énergie restant dans le foyer, en joules ; négative si le dernier tick a fourni à crédit. */
    private double storedJ;
    /** Énergie du dernier combustible allumé, pour la jauge. */
    private double lastFuelJ;
    private boolean running;

    public CombustionGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COMBUSTION_GENERATOR.get(), pos, state);
    }

    /** Vue des entonnoirs : on insère du combustible, on ne retire que ce qui n'en est plus (seau vide). */
    private record Automation(ItemStackHandler fuel) implements IItemHandler {
        @Override
        public int getSlots() {
            return fuel.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return fuel.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return fuel.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return isFuel(fuel.getStackInSlot(slot)) ? ItemStack.EMPTY : fuel.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return fuel.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return fuel.isItemValid(slot, stack);
        }
    }

    public static boolean isFuel(ItemStack stack) {
        return stack.getBurnTime(RecipeType.SMELTING) > 0;
    }

    public ItemStackHandler fuel() {
        return fuel;
    }

    public IItemHandler automation() {
        return automation;
    }

    /** @return énergie restant dans le foyer, en joules */
    public double storedJ() {
        return storedJ;
    }

    /** @return consigne en volts */
    public int setpointV() {
        return VOLTAGES_V[voltageIndex];
    }

    @Override
    public GridTerminal terminal() {
        if (!running) {
            return GridTerminal.OPEN;
        }
        double emfV = setpointV();
        return new GridTerminal.Source(emfV, limiter.internalOhm(emfV));
    }

    /** Le combustible n'est décompté que par le ticker. */
    @Override
    protected boolean needsTickingToSupply() {
        return true;
    }

    /** Passe à la tension suivante. @return la nouvelle consigne en volts */
    public int selectNextVoltage() {
        voltageIndex = (voltageIndex + 1) % VOLTAGES_V.length;
        setChanged();
        terminalChanged();
        return setpointV();
    }

    void serverTick() {
        if (running) {
            // Un courant inverse, imposé par une source plus forte, ne rend pas de combustible.
            double drawnW = Math.max(IDLE_W, setpointV() * currentA());
            storedJ -= drawnW * GridManager.TICK_S;
            if (limiter.update(setpointV(), currentA())) {
                terminalChanged();
            }
            markChunkUnsaved();
        }
        if (storedJ <= 0) {
            light();
        }
        boolean nowRunning = storedJ > 0;
        if (nowRunning != running) {
            running = nowRunning;
            setChanged();
            terminalChanged();
            level.setBlock(worldPosition, getBlockState().setValue(CombustionGeneratorBlock.LIT, running),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** Met un combustible au foyer, s'il y en a un. */
    private void light() {
        ItemStack stack = fuel.getStackInSlot(0);
        int burnTicks = stack.getBurnTime(RecipeType.SMELTING);
        if (burnTicks <= 0) {
            return;
        }
        lastFuelJ = burnTicks * JOULES_PER_BURN_TICK;
        storedJ += lastFuelJ;
        ItemStack remainder = stack.getCraftingRemainingItem(); // le seau d'un seau de lave
        ItemStack left = stack.copyWithCount(stack.getCount() - 1);
        fuel.setStackInSlot(0, left.isEmpty() ? remainder : left);
    }

    public void dropContents() {
        ItemStack stack = fuel.getStackInSlot(0);
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    stack.copy());
            fuel.setStackInSlot(0, ItemStack.EMPTY);
        }
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case CombustionGeneratorMenu.DATA_FUEL -> lastFuelJ <= 0 ? 0
                            : (int) Math.clamp(CombustionGeneratorMenu.FUEL_SCALE * storedJ / lastFuelJ,
                                    0.0, CombustionGeneratorMenu.FUEL_SCALE);
                    case CombustionGeneratorMenu.DATA_VOLTAGE -> setpointV();
                    default -> (int) Math.round(Math.max(0.0, voltageV() * currentA()));
                };
            }

            @Override
            public void set(int index, int value) {
                // Lecture seule côté serveur.
            }

            @Override
            public int getCount() {
                return CombustionGeneratorMenu.DATA_COUNT;
            }
        };
        return new CombustionGeneratorMenu(containerId, inventory, fuel, data,
                ContainerLevelAccess.create(level, worldPosition));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put(FUEL_KEY, fuel.serializeNBT(registries));
        tag.putInt(VOLTAGE_KEY, setpointV());
        tag.putDouble(STORED_KEY, storedJ);
        tag.putDouble(LAST_FUEL_KEY, lastFuelJ);
        tag.putBoolean(RUNNING_KEY, running);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuel.deserializeNBT(registries, tag.getCompound(FUEL_KEY));
        storedJ = tag.getDouble(STORED_KEY);
        lastFuelJ = tag.getDouble(LAST_FUEL_KEY);
        running = tag.getBoolean(RUNNING_KEY);
        voltageIndex = 0; // valeur par défaut si la consigne sauvegardée n'existe pas
        for (int i = 0; i < VOLTAGES_V.length; i++) {
            if (VOLTAGES_V[i] == tag.getInt(VOLTAGE_KEY)) {
                voltageIndex = i;
            }
        }
    }
}
