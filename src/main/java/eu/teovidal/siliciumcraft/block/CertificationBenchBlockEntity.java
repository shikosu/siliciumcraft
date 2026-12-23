package eu.teovidal.siliciumcraft.block;

import java.util.Optional;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.certification.CertificateRegistry;
import eu.teovidal.siliciumcraft.certification.CertificationCodecs;
import eu.teovidal.siliciumcraft.certification.CertificationService;
import eu.teovidal.siliciumcraft.certification.CpuTrial;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.energy.GridDeviceBlockEntity;
import eu.teovidal.siliciumcraft.energy.GridTerminal;
import eu.teovidal.siliciumcraft.menu.CertificationBenchMenu;
import eu.teovidal.siliciumcraft.progression.Milestone;
import eu.teovidal.siliciumcraft.registry.ModBlockEntities;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.Fingerprint;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationRun;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuCertificate;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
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
 * Banc de certification posé : il essaie la puce ou le plan qu'il porte, sur le fil du
 * {@link CertificationService}, tant qu'il est alimenté. Le verdict reste affiché jusqu'au retrait.
 *
 * <p>Seul l'objet et le verdict sont sauvegardés : un essai interrompu par un déchargement recommence.
 */
public class CertificationBenchBlockEntity extends GridDeviceBlockEntity implements MenuProvider {

    private static final double NOMINAL_V = 24.0;
    private static final double NOMINAL_W = 96.0;
    /** En dessous, l'instrument s'arrête : trois quarts de la tension nominale, en volts. */
    private static final double MIN_V = 0.75 * NOMINAL_V;
    /** Tier d'un plan essayé avant d'être gravé : de quoi le déboguer. */
    private static final Lithography PLAN_TIER = Lithography.T1;
    /** Détail d'un refus : de quoi nommer tous les ports imposés et quelques intrus, en caractères. */
    private static final int MAX_DETAIL_LENGTH = 320;
    private static final String VERDICT_KEY = "verdict";
    /** Version de la suite qui a rendu le verdict : après une mise à jour, l'essai est refait. */
    private static final String SUITE_KEY = "suite";

    private final GridTerminal load = GridTerminal.Load.fromRating(NOMINAL_V, NOMINAL_W);
    private final NonNullList<ItemStack> stacks = NonNullList.withSize(1, ItemStack.EMPTY);
    private final ItemStackHandler items = new ItemStackHandler(stacks) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return accepts(stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            contentsChanged();
        }
    };
    /** Vue des entonnoirs par le haut et les côtés : on pose, on ne reprend rien. */
    private final IItemHandler input = new Automation(true);
    /** Vue par le bas : on reprend l'objet une fois jugé. */
    private final IItemHandler output = new Automation(false);

    /** Copie de l'objet que concernent l'essai et le verdict. */
    private ItemStack installed = ItemStack.EMPTY;
    @Nullable
    private CertificationService.Job job;
    @Nullable
    private CertificationReport verdict;
    /** Faux après un chargement : le verdict relu est à confronter au registre. */
    private boolean verdictChecked = true;
    private int testsDone;
    private BenchStatus status = BenchStatus.EMPTY;
    private boolean drawing;

    public CertificationBenchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CERTIFICATION_BENCH.get(), pos, state);
    }

    /** @return vrai pour une puce logique du joueur, ou un plan logique */
    public static boolean accepts(ItemStack stack) {
        if (!stack.has(ModDataComponents.LOGIC) || stack.has(ModDataComponents.MACRO)) {
            return false;
        }
        return stack.has(ModDataComponents.SILICON_CHIP) || stack.is(ModItems.LOGIC_PLAN.get());
    }

    /** @return la finesse à laquelle cet objet est essayé */
    public static Lithography tierOf(ItemStack stack) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        return chip == null ? PLAN_TIER : chip.key().tier();
    }

    public ItemStackHandler items() {
        return items;
    }

    /** @return ce que voient les entonnoirs et les autres mods par cette face */
    public IItemHandler automation(@Nullable Direction side) {
        return side == Direction.DOWN ? output : input;
    }

    /** Vue d'un entonnoir : pose seule, ou reprise seule. */
    private final class Automation implements IItemHandler {
        private final boolean inserts;

        private Automation(boolean inserts) {
            this.inserts = inserts;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return inserts ? items.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return !inserts && verdict != null && verdictChecked
                    ? items.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return inserts && accepts(stack);
        }
    }

    // ---- Essai ------------------------------------------------------------------------

    private void contentsChanged() {
        if (!ItemStack.matches(installed, stacks.getFirst())) {
            reset();
        }
        setChanged(); // prévient aussi les comparateurs
    }

    /** Un autre objet : l'essai en cours et le verdict ne le concernent pas. */
    private void reset() {
        abort();
        installed = stacks.getFirst().copy();
        verdict = null;
        verdictChecked = true;
        testsDone = 0;
        status = installed.isEmpty() ? BenchStatus.EMPTY : BenchStatus.NO_POWER;
    }

    private void abort() {
        if (job != null) {
            CertificationService.SERVER.cancel(job);
            job = null;
        }
    }

    void serverTick() {
        ItemStack stack = stacks.getFirst();
        if (!ItemStack.matches(installed, stack)) {
            reset(); // modifié sur place par un autre mod
            setChanged();
        }
        BenchStatus before = status;
        if (stack.isEmpty()) {
            status = BenchStatus.EMPTY;
        } else {
            ServerLevel serverLevel = (ServerLevel) level;
            CertificateRegistry registry = CertificateRegistry.get(serverLevel.getServer());
            if (!verdictChecked) {
                checkVerdict(registry);
            }
            if (verdict == null && job == null) {
                start(serverLevel, registry, stack);
            }
            if (verdict == null) {
                follow(registry);
            }
            if (verdict != null) {
                status = statusOf(verdict);
            }
        }
        boolean testing = status == BenchStatus.TESTING || status == BenchStatus.NO_POWER;
        if (testing != drawing) {
            drawing = testing;
            terminalChanged();
        }
        setLit(status == BenchStatus.TESTING || status == BenchStatus.CERTIFIED);
        if (status != before) {
            setChanged();
        }
    }

    /** Une puce déjà certifiée a son certificat aussitôt ; sinon un essai est demandé. */
    private void start(ServerLevel serverLevel, CertificateRegistry registry, ItemStack stack) {
        Optional<CpuCertificate> known = keyOf(stack).flatMap(registry::certificate);
        if (known.isPresent()) {
            verdict = new CertificationReport.Certified(known.get());
            testsDone = CertificationRun.TEST_COUNT;
            Milestone.CPU_CERTIFIED.reachedAt(level, worldPosition); // il était peut-être loin la première fois
            setChanged();
            return;
        }
        LogicDesign design = stack.getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY);
        Lithography tier = tierOf(stack);
        long worldSeed = serverLevel.getServer().overworld().getSeed();
        job = CertificationService.SERVER.submit(() -> CpuTrial.start(design, tier, worldSeed));
    }

    private static Optional<ChipKey> keyOf(ItemStack stack) {
        SiliconChip chip = stack.get(ModDataComponents.SILICON_CHIP);
        if (chip != null) {
            return Optional.of(chip.key());
        }
        try {
            return Optional.of(new ChipKey(Fingerprint.silicon(
                    stack.getOrDefault(ModDataComponents.LOGIC, LogicDesign.EMPTY)), PLAN_TIER));
        } catch (IllegalArgumentException broken) { // sous-circuit absent ou récursif : le banc dira pourquoi
            return Optional.empty();
        }
    }

    /** Suspend ou reprend l'essai selon l'alimentation, et relève ce qu'il a publié. */
    private void follow(CertificateRegistry registry) {
        boolean powered = drawing && voltageV() >= MIN_V;
        CertificationService.SERVER.setRunning(job, powered);
        testsDone = job.testsDone();
        Optional<CertificationReport> found = job.report();
        if (found.isEmpty()) {
            status = powered ? BenchStatus.TESTING : BenchStatus.NO_POWER;
            return;
        }
        verdict = trimmed(found.get());
        job = null;
        if (verdict instanceof CertificationReport.Certified certified) {
            registry.add(certified.certificate());
            Milestone.CPU_CERTIFIED.reachedAt(level, worldPosition);
        }
        setChanged();
    }

    /** Un détail de refus peut lister des centaines de ports : trop long pour le NBT et le réseau. */
    private static CertificationReport trimmed(CertificationReport report) {
        if (report instanceof CertificationReport.Refused(ErcIssue issue)
                && issue.detail().length() > MAX_DETAIL_LENGTH) {
            return new CertificationReport.Refused(new ErcIssue(issue.code(), issue.at(),
                    issue.detail().substring(0, MAX_DETAIL_LENGTH) + "…"));
        }
        return report;
    }

    /** Un « certifié » relu ne vaut que si le registre le confirme. */
    private void checkVerdict(CertificateRegistry registry) {
        verdictChecked = true;
        if (verdict instanceof CertificationReport.Certified certified
                && registry.certificate(certified.certificate().chip()).isEmpty()) {
            verdict = null;
            testsDone = 0;
        }
    }

    private static BenchStatus statusOf(CertificationReport report) {
        return switch (report) {
            case CertificationReport.Certified certified -> BenchStatus.CERTIFIED;
            case CertificationReport.Refused refused -> BenchStatus.REFUSED;
            case CertificationReport.Failed failed -> BenchStatus.FAILED;
            case CertificationReport.Crashed crashed -> BenchStatus.CRASHED;
        };
    }

    private void setLit(boolean lit) {
        if (getBlockState().getValue(CertificationBenchBlock.LIT) != lit) {
            // UPDATE_KNOWN_SHAPE : ne consulte pas les voisins, donc ne charge aucun chunk.
            level.setBlock(worldPosition, getBlockState().setValue(CertificationBenchBlock.LIT, lit),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    @Override
    public GridTerminal terminal() {
        return drawing ? load : GridTerminal.OPEN;
    }

    /** Casse du bloc ou déchargement du chunk : l'essai en cours est abandonné. */
    @Override
    public void setRemoved() {
        abort();
        super.setRemoved();
    }

    public BenchStatus status() {
        return status;
    }

    public Optional<CertificationReport> verdict() {
        return Optional.ofNullable(verdict);
    }

    /** @return vrai tant qu'un essai est demandé sans verdict */
    public boolean hasPendingTrial() {
        return job != null;
    }

    /** @return ce que lit un comparateur : 0 vide ou en cours, 1 échec, 15 certifié */
    public int comparatorSignal() {
        return switch (status) {
            case EMPTY, NO_POWER, TESTING -> 0;
            case REFUSED, FAILED, CRASHED -> 1;
            case CERTIFIED -> 15;
        };
    }

    // ---- Écran --------------------------------------------------------------------------

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        ContainerData data = new ContainerData() {
            @Override
            public int get(int index) {
                return index == CertificationBenchMenu.DATA_STATUS ? status.ordinal() : testsDone;
            }

            @Override
            public void set(int index, int value) {
                // Lecture seule côté serveur.
            }

            @Override
            public int getCount() {
                return CertificationBenchMenu.DATA_COUNT;
            }
        };
        return new CertificationBenchMenu(containerId, inventory, this, data,
                ContainerLevelAccess.create(level, worldPosition));
    }

    // ---- Contenu et sauvegarde ------------------------------------------------------------

    void dropContents() {
        ItemStack stack = stacks.getFirst().copy();
        items.setStackInSlot(0, ItemStack.EMPTY);
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, stacks, registries);
        if (verdict != null && !(verdict instanceof CertificationReport.Crashed)) {
            CertificationCodecs.REPORT.encodeStart(NbtOps.INSTANCE, verdict)
                    .resultOrPartial(error -> SiliciumCraft.LOGGER.error("Verdict non écrit : {}", error))
                    .ifPresent(written -> {
                        tag.put(VERDICT_KEY, written);
                        tag.putInt(SUITE_KEY, CertificationRun.SUITE_VERSION);
                    });
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        stacks.clear(); // NonNullList : remet chaque case à vide, sans changer la taille
        ContainerHelper.loadAllItems(tag, stacks, registries);
        reset();
        if (!installed.isEmpty() && tag.contains(VERDICT_KEY)
                && tag.getInt(SUITE_KEY) == CertificationRun.SUITE_VERSION) {
            CertificationCodecs.REPORT.parse(NbtOps.INSTANCE, tag.get(VERDICT_KEY))
                    .resultOrPartial(error -> SiliciumCraft.LOGGER.warn(
                            "Verdict du banc en {} illisible, l'essai recommence : {}",
                            worldPosition.toShortString(), error))
                    .ifPresent(read -> {
                        verdict = read;
                        verdictChecked = false;
                        status = statusOf(read);
                        testsDone = CertificationRun.TEST_COUNT;
                    });
        }
        super.loadAdditional(tag, registries);
    }
}
