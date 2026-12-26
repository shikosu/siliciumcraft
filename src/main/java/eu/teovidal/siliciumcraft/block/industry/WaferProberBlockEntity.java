package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.fabrication.Die;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import eu.teovidal.siliciumcraft.sim.silicon.DieReport;
import java.util.Random;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Testeur de lots : un wafer après l'autre, il teste les puces, les découpe et met les bonnes en boîtier. La boîte
 * vide ressort à la fin.
 */
final class WaferProberBlockEntity extends PodMachineBlockEntity {

    /** Chargement d'un wafer, puis test de chaque puce, en ticks. */
    private static final double WAFER_TICKS = 20;
    private static final double DIE_TICKS = 0.5;

    /** Plans lus, longs à relire. */
    private final Die[] dies = new Die[AssemblyKind.LIBRARY_SLOTS];

    /**
     * Ce qu'il faut pour tester un wafer du lot.
     *
     * @param count puces du wafer, bonnes ou mauvaises
     * @param box   boîtier choisi ; {@code null} s'il en manque
     */
    private record Job(Die die, DieReport report, MaskSet masks, int count, @Nullable ChipPackage box) {

        ItemStack chip() {
            return die.chip(report, masks.tier(), box);
        }

        Item boxItem() {
            return box == ChipPackage.DIP ? ModItems.DIP_PACKAGE.get() : ModItems.QFP_PACKAGE.get();
        }
    }

    WaferProberBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Nullable
    private Die die(int index) {
        ItemStack plan = stack(AssemblyKind.FIRST_SUPPLY_SLOT + index);
        if (dies[index] == null || !dies[index].isFrom(plan)) {
            dies[index] = Die.read(plan);
        }
        return dies[index];
    }

    /** @return de quoi tester ce lot ; {@code null} si aucun plan n'est le sien */
    @Nullable
    private Job job(ItemStack pod) {
        MaskSet masks = content(pod).wafer().masks().orElseThrow(); // un wafer fini a ses masques
        for (int i = 0; i < dies.length; i++) {
            DieReport report = die(i) == null ? null : die(i).report(masks.tier());
            if (report != null && report.fingerprint().equals(masks.design().fingerprint())) {
                int count = report.diesPerWafer(masks.tier());
                return new Job(dies[i], report, masks, count, choosePackage(report, count));
            }
        }
        return null;
    }

    /** Au joueur de choisir : le premier boîtier posé qui convient. */
    @Nullable
    private ChipPackage choosePackage(DieReport report, int count) {
        for (int slot : supplies().skip(AssemblyKind.LIBRARY_SLOTS).toArray()) {
            ItemStack boxes = stack(slot);
            ChipPackage box = boxes.is(ModItems.DIP_PACKAGE.get()) ? ChipPackage.DIP : ChipPackage.QFP;
            if (!boxes.isEmpty() && box.fits(report.pins()) && count(stack -> stack.is(boxes.getItem())) >= count) {
                return box;
            }
        }
        return null;
    }

    @Override
    boolean suits(ItemStack pod) {
        return job(pod) != null;
    }

    @Override
    AssemblyStatus prepare(ItemStack pod) {
        Job job = job(pod);
        if (job == null) {
            return AssemblyStatus.NO_DIE_PLAN;
        }
        if (job.box() == null) {
            return AssemblyStatus.NO_PACKAGES;
        }
        // La place est prévue pour les deux extrêmes : tout bon, ou tout raté.
        boolean room = room(job.chip()) >= job.count()
                && fits(scrapSlot(), ModItems.SILICON_SCRAP.toStack(ChipYield.SCRAP_PER_WAFER))
                && fits(kind().outputSlot(), WaferPodItem.empty());
        return room ? AssemblyStatus.READY : AssemblyStatus.OUTPUT_FULL;
    }

    private int scrapSlot() {
        return kind().slotCount() - 1;
    }

    private IntStream chipSlots() {
        return IntStream.range(kind().outputSlot() + 1, scrapSlot());
    }

    private int room(ItemStack chip) {
        return chipSlots().map(slot -> stack(slot).isEmpty() ? chip.getMaxStackSize()
                : ItemStack.isSameItemSameComponents(stack(slot), chip)
                        ? chip.getMaxStackSize() - stack(slot).getCount() : 0).sum();
    }

    @Override
    double start(ItemStack pod) {
        return WAFER_TICKS + DIE_TICKS * job(pod).count();
    }

    @Override
    AssemblyStatus work() {
        if (!isBusy()) {
            return super.work();
        }
        if (!isDone(AssemblyStatus.WORKING)) {
            AssemblyStatus result = advance(duration);
            if (!isDone(result)) {
                return result;
            }
        }
        // Un plan ou des boîtiers ont pu partir pendant le test : le wafer attend, déjà testé, sans consommer.
        AssemblyStatus ready = prepare(inside());
        if (ready != AssemblyStatus.READY) {
            pause();
            return ready;
        }
        unload();
        return AssemblyStatus.WORKING;
    }

    /** Range les puces d'un wafer, et passe au suivant. */
    private void unload() {
        ItemStack pod = inside();
        PodContent lot = content(pod);
        Job job = job(pod);
        int good = ChipYield.draw(job.count(), ChipYield.of(job.report().areaCm2(job.masks().tier()),
                lot.wafer().defects()), new Random(level.random.nextLong()));
        consume(stack -> stack.is(job.boxItem()), good);
        storeChips(job.chip(), good);
        store(scrapSlot(), ModItems.SILICON_SCRAP.toStack(ChipYield.scrap(job.count() - good, job.count())));
        SupervisionStationBlockEntity station = supervisor().get(level);
        if (station != null) {
            station.boardsFinished(order(pod), 1);
        }
        if (lot.count() == 1) {
            store(kind().outputSlot(), WaferPodItem.empty());
            end();
            return;
        }
        ItemStack rest = pod.copy();
        WaferPodItem.fill(rest, lot.withCount(lot.count() - 1));
        begin(rest, start(rest));
    }

    private void storeChips(ItemStack chip, int count) {
        int left = count;
        for (int slot : chipSlots().toArray()) {
            boolean usable = stack(slot).isEmpty() || ItemStack.isSameItemSameComponents(stack(slot), chip);
            int stored = usable ? Math.min(left, chip.getMaxStackSize() - stack(slot).getCount()) : 0;
            if (stored > 0) {
                store(slot, chip.copyWithCount(stored));
                left -= stored;
            }
        }
    }

    /** Jamais appelé : ce testeur finit lui-même chaque wafer. */
    @Override
    ItemStack finish(ItemStack pod) {
        throw new UnsupportedOperationException("Le testeur finit wafer par wafer");
    }
}
