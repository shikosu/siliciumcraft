package eu.teovidal.siliciumcraft.block;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.random.RandomGenerator;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.cleanroom.CleanRooms;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.fabrication.Attempt;
import eu.teovidal.siliciumcraft.fabrication.Die;
import eu.teovidal.siliciumcraft.fabrication.MachineView;
import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.menu.MachineMenu;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.BlobStore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Machine de fabrication posée. Elle ne tire du courant que pendant qu'elle travaille, et avance
 * d'autant plus lentement qu'elle reçoit moins que sa puissance nominale ({@code docs/03-ENERGIE.md}).
 *
 * <p>Sans rien à faire, elle s'endort : son ticker sort immédiatement jusqu'à ce que son contenu
 * change. Ce qu'elle fait est décrit par son {@link eu.teovidal.siliciumcraft.fabrication.MachineProcess}.
 */
public class MachineBlockEntity extends GridDeviceBlockEntity implements MenuProvider, MachineView {

    /** Accélération maximale en surtension (sans unité). */
    private static final double MAX_SPEED = 1.5;

    /** Tolérance d'arrondi sur l'avancement, en ticks. */
    static final double EPSILON_TICKS = 1.0e-6;

    private static final String PROGRESS_KEY = "progress_ticks";
    private static final String JOB_KEY = "job";

    private final MachineKind kind;
    private final NonNullList<ItemStack> stacks;
    private final ItemStackHandler items;
    private final IItemHandler automation;
    private final GridTerminal load;

    // Sans « private » : la soudure, dans ce paquetage, gère elle-même son avancement.

    /** Avancement de l'opération en cours, en ticks à puissance nominale. */
    double progress;
    /** Durée de l'opération en cours, pour la barre de progression. */
    double duration = 1;
    /** Empreinte du plan de l'opération en cours ; vide sans plan. */
    String job = "";

    private MachineStatus status = MachineStatus.IDLE;
    ErcIssue.Code refusal = ErcIssue.Code.BAD_CIRCUIT;
    private boolean drawing;
    /** Faux : rien à faire tant que le contenu ne change pas. */
    private boolean awake = true;
    @Nullable
    private Plan plan;
    @Nullable
    private Die die;

    protected MachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE.get(), pos, state);
        this.kind = ((MachineBlock) state.getBlock()).kind();
        this.load = GridTerminal.Load.fromRating(kind.nominalV(), kind.nominalW());
        this.stacks = NonNullList.withSize(kind.slotCount(), ItemStack.EMPTY);
        this.items = new ItemStackHandler(stacks) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return kind.accepts(slot, stack);
            }

            @Override
            protected void onContentsChanged(int slot) {
                contentsChanged();
            }
        };
        this.automation = new Automation(items, kind.inputSlots(), kind.outputSlot());
    }

    /** Crée la BlockEntity d'une machine : appelée par le jeu à la pose et au chargement. */
    public static MachineBlockEntity create(BlockPos pos, BlockState state) {
        return ((MachineBlock) state.getBlock()).kind() == MachineKind.SOLDERING_STATION
                ? new SolderingStationBlockEntity(pos, state) : new MachineBlockEntity(pos, state);
    }

    /**
     * Vue offerte aux entonnoirs et autres mods : on insère les entrées, on ne retire que la sortie.
     *
     * <p>Une même matière n'occupe qu'un emplacement : un entonnoir plein de fil prendrait sinon toutes les
     * places, et la machine attendrait pour toujours la matière qui ne peut plus entrer.
     */
    private record Automation(ItemStackHandler items, int materialSlot, int outputSlot) implements IItemHandler {
        @Override
        public int getSlots() {
            return items.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isElsewhere(slot, stack) ? stack : items.insertItem(slot, stack, simulate);
        }

        private boolean isElsewhere(int slot, ItemStack stack) {
            if (slot < materialSlot || !stack.isStackable()) {
                return false;
            }
            for (int other = materialSlot; other < outputSlot; other++) {
                if (other != slot && ItemStack.isSameItemSameComponents(items.getStackInSlot(other), stack)) {
                    return items.getStackInSlot(slot).isEmpty(); // compléter une pile posée à la main reste permis
                }
            }
            return false;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot >= outputSlot ? items.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return items.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return items.isItemValid(slot, stack);
        }
    }

    @Override
    public MachineKind kind() {
        return kind;
    }

    /** @return les emplacements tels que la machine les gère (écran, tests) */
    public ItemStackHandler items() {
        return items;
    }

    /** @return les emplacements vus par les entonnoirs et les autres mods */
    public IItemHandler automation() {
        return automation;
    }

    public MachineStatus status() {
        return status;
    }

    public double progressTicks() {
        return progress;
    }

    /** À appeler après tout changement du contenu, même fait directement sur une pile. */
    public void contentsChanged() {
        awake = true;
        setChanged();
    }

    @Override
    public GridTerminal terminal() {
        return drawing ? load : GridTerminal.OPEN;
    }

    void serverTick() {
        if (!awake) {
            return;
        }
        awake = false; // contentsChanged() pendant le travail le remet à vrai
        status = work();
        setLit(status == MachineStatus.WORKING);
        boolean nowDrawing = status == MachineStatus.WORKING || status == MachineStatus.NO_POWER;
        if (nowDrawing != drawing) {
            drawing = nowDrawing;
            terminalChanged();
        }
        if (drawing || status == MachineStatus.CHECKING) {
            awake = true;
        }
    }

    private void setLit(boolean lit) {
        if (getBlockState().getValue(MachineBlock.LIT) != lit) {
            // UPDATE_KNOWN_SHAPE : ne consulte pas les voisins, donc ne charge aucun chunk.
            level.setBlock(worldPosition, getBlockState().setValue(MachineBlock.LIT, lit),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** @return ce que la machine a fait pendant ce tick */
    MachineStatus work() {
        return switch (kind.process().attempt(this)) {
            case Attempt.Stopped stopped -> {
                refusal = stopped.refusal() == null ? refusal : stopped.refusal();
                if (stopped.job().isEmpty()) {
                    resetJob();
                } else {
                    keepJob(stopped.job());
                }
                yield stopped.status();
            }
            case Attempt.Run run -> advance(run);
        };
    }

    /** Avance ; à la fin, consomme les entrées et dépose les résultats. */
    private MachineStatus advance(Attempt.Run run) {
        keepJob(run.job());
        if (!fitsOutput(run.largest())) {
            return MachineStatus.OUTPUT_FULL;
        }
        duration = run.ticks();
        double speed = speed();
        progress += speed;
        setChanged();
        if (progress + EPSILON_TICKS >= duration) {
            Attempt.Outcome outcome = run.outcome().get(); // avant de consommer : il peut lire les entrées
            outcome.uses().forEach((slot, count) -> items.extractItem(slot, count, false));
            output(outcome.results());
            progress = 0;
        }
        return speed > 0 ? MachineStatus.WORKING : MachineStatus.NO_POWER;
    }

    /** @return les composants à souder d'après le plan posé ; vide pour une machine qui n'en soude pas */
    public Map<String, Integer> requiredComponents() {
        return Map.of();
    }

    /** @return composants de ce type déjà soudés ou en attente dans les emplacements */
    public int ownedComponents(String kindId) {
        return 0;
    }

    /** @return les puces à souder d'après le plan posé */
    public List<PartsList.Chips> requiredChips() {
        return List.of();
    }

    /** @return ces puces, déjà soudées ou en attente dans les emplacements */
    public int ownedChips(ChipKey key) {
        return 0;
    }

    @Override
    @Nullable
    public Plan plan() {
        ItemStack stack = stack(MachineKind.SECOND_SLOT);
        if (plan == null || !plan.isFrom(stack)) {
            plan = Plan.read(stack);
        }
        return plan;
    }

    @Override
    @Nullable
    public Die die() {
        ItemStack stack = stack(MachineKind.SECOND_SLOT);
        if (die == null || !die.isFrom(stack)) {
            die = Die.read(stack);
        }
        return die;
    }

    @Override
    public boolean isStored(BlobRef file) {
        return BlobStore.get(((ServerLevel) level).getServer()).contains(file);
    }

    @Override
    public int isoClass() {
        return CleanRooms.isoClass((ServerLevel) level, worldPosition);
    }

    @Override
    public RandomGenerator random() {
        return new Random(level.random.nextLong());
    }

    /** @return part de la puissance nominale reçue, plafonnée à {@link #MAX_SPEED} */
    final double speed() {
        return Math.clamp(voltageV() * currentA() / kind.nominalW(), 0.0, MAX_SPEED);
    }

    @Override
    public ItemStack stack(int slot) {
        return items.getStackInSlot(slot);
    }

    /** @return vrai si chaque pile tient dans son emplacement de sortie */
    final boolean fitsOutput(List<ItemStack> results) {
        for (int i = 0; i < results.size(); i++) {
            ItemStack present = stack(kind.outputSlot() + i);
            ItemStack result = results.get(i);
            if (!present.isEmpty() && !result.isEmpty() && !(ItemStack.isSameItemSameComponents(present, result)
                    && present.getCount() + result.getCount() <= present.getMaxStackSize())) {
                return false;
            }
        }
        return true;
    }

    final void output(List<ItemStack> results) {
        for (int i = 0; i < results.size(); i++) {
            int slot = kind.outputSlot() + i;
            ItemStack result = results.get(i);
            if (!result.isEmpty()) {
                items.setStackInSlot(slot, result.copyWithCount(stack(slot).getCount() + result.getCount()));
            }
        }
    }

    /** L'avancement ne vaut que pour un même plan. */
    final void keepJob(String fingerprint) {
        if (!job.equals(fingerprint)) {
            job = fingerprint;
            progress = 0;
            setChanged();
        }
    }

    final void resetJob() {
        if (progress != 0 || !job.isEmpty()) {
            progress = 0;
            job = "";
            setChanged();
        }
    }

    final void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    /** Lâche le contenu : rien ne se perd quand on casse la machine. */
    void dropContents() {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            drop(stack(slot).copy());
            items.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    /**
     * Ce que le client doit savoir pour construire le même menu. Écrit ici et non dans le bloc : un
     * spectateur ouvre le menu sans passer par {@code useWithoutItem}.
     */
    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeEnum(kind);
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MachineMenu(containerId, inventory, kind, items, menuData(),
                ContainerLevelAccess.create(level, worldPosition), this::contentsChanged);
    }

    /** Valeurs que le Menu recopie vers le client à chaque changement. */
    private ContainerData menuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case MachineMenu.DATA_STATUS -> status.ordinal();
                    case MachineMenu.DATA_PROGRESS -> (int) Math.min(MachineMenu.PROGRESS_SCALE,
                            MachineMenu.PROGRESS_SCALE * progress / duration);
                    case MachineMenu.DATA_REFUSAL -> refusal.ordinal();
                    default -> componentData(index - MachineMenu.DATA_COMPONENTS);
                };
            }

            /** Quatre valeurs de 16 bits par ligne : besoin puis quantité détenue, poids faible d'abord. */
            private int componentData(int offset) {
                int line = offset / MachineMenu.VALUES_PER_COMPONENT;
                int part = offset % MachineMenu.VALUES_PER_COMPONENT;
                int value = lineValue(line, part < 2);
                return part % 2 == 0 ? value & 0xFFFF : value >>> 16;
            }

            /** Les types de composants d'abord, puis les puces du plan. */
            private int lineValue(int line, boolean required) {
                int kinds = ModItems.components().size();
                if (line < kinds) {
                    String id = ModItems.components().get(line).getId().getPath();
                    return required ? requiredComponents().getOrDefault(id, 0) : ownedComponents(id);
                }
                List<PartsList.Chips> chips = requiredChips();
                if (line - kinds >= chips.size()) {
                    return 0;
                }
                PartsList.Chips chip = chips.get(line - kinds);
                return required ? chip.count() : ownedChips(chip.key());
            }

            @Override
            public void set(int index, int value) {
                // Lecture seule côté serveur.
            }

            @Override
            public int getCount() {
                return MachineMenu.dataCount();
            }
        };
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, stacks, registries);
        tag.putDouble(PROGRESS_KEY, progress);
        tag.putString(JOB_KEY, job);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stacks.clear(); // NonNullList : remet chaque case à vide, sans changer la taille
        ContainerHelper.loadAllItems(tag, stacks, registries);
        progress = Math.max(0.0, tag.getDouble(PROGRESS_KEY));
        job = tag.getString(JOB_KEY);
        awake = true;
    }
}
