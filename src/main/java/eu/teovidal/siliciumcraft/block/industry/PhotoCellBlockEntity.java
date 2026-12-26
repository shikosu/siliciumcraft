package eu.teovidal.siliciumcraft.block.industry;

import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.fabrication.LotProcesses;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.industry.ControlPins;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cellule de lithographie : elle étale la résine et insole un lot, wafer après wafer. Une machine de lithographie de
 * l'atelier, posée dedans, lui donne sa finesse.
 */
final class PhotoCellBlockEntity extends PodMachineBlockEntity {

    /** Mise en place des masques, puis insolation de chaque wafer, en ticks. */
    private static final double SETUP_TICKS = 100;
    private static final double WAFER_TICKS = 16;

    PhotoCellBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    private Optional<Lithography> tier() {
        return LotProcesses.opticsTier(stack(AssemblyKind.FIRST_SUPPLY_SLOT));
    }

    private Stream<MaskSet> library() {
        return kind().librarySlots().mapToObj(slot -> stack(slot).get(ModDataComponents.MASKS))
                .filter(masks -> masks != null);
    }

    /**
     * Les masques voulus. Un lot entamé garde les siens ; un lot neuf prend ceux de sa commande, puis ceux que désigne
     * {@code SEL}, puis les premiers de la bonne finesse.
     */
    private Optional<MaskSet> wantedMasks(ItemStack pod) {
        WaferState wafer = content(pod).wafer();
        if (wafer.masks().isPresent()) {
            return wafer.masks();
        }
        SupervisionStationBlockEntity station = supervisor().get(level);
        MaskSet ordered = station == null ? null : station.masks(order(pod));
        if (ordered != null) {
            return Optional.of(ordered);
        }
        ControlPins.Command wired = isRemote() ? command(Direction.UP).orElse(ControlPins.Command.NONE)
                : ControlPins.Command.NONE;
        if (wired.run() && wired.select() > 0) {
            return kind().librarySlots().skip(wired.select() - 1L).limit(1).boxed()
                    .flatMap(slot -> Stream.ofNullable(stack(slot).get(ModDataComponents.MASKS))).findFirst();
        }
        return library().filter(masks -> tier().filter(tier -> tier == masks.tier()).isPresent()).findFirst();
    }

    /** Le nom du plan ne compte pas : l'empreinte et la finesse identifient un dessin. */
    private static boolean isSameDrawing(MaskSet first, MaskSet second) {
        return first.tier() == second.tier() && first.design().fingerprint().equals(second.design().fingerprint());
    }

    /** @return {@link AssemblyStatus#READY} si la cellule a la bonne machine et les bons masques */
    private AssemblyStatus checkMasks(ItemStack pod) {
        if (tier().isEmpty()) {
            return AssemblyStatus.NO_OPTICS;
        }
        MaskSet wanted = wantedMasks(pod).orElse(null);
        return wanted == null ? AssemblyStatus.NO_MASKS
                : wanted.tier() != tier().get() ? AssemblyStatus.WRONG_OPTICS
                : library().noneMatch(masks -> isSameDrawing(masks, wanted)) ? AssemblyStatus.NO_MASKS
                : AssemblyStatus.READY;
    }

    @Override
    boolean suits(ItemStack pod) {
        return checkMasks(pod) == AssemblyStatus.READY;
    }

    @Override
    AssemblyStatus prepare(ItemStack pod) {
        AssemblyStatus masks = checkMasks(pod);
        return masks != AssemblyStatus.READY ? masks
                : count(PhotoCellBlockEntity::isResist) < LotProcesses.doses(content(pod).count())
                        ? AssemblyStatus.NO_RESIST
                : readyPod().isEmpty() ? AssemblyStatus.READY : AssemblyStatus.OUTPUT_FULL;
    }

    private static boolean isResist(ItemStack stack) {
        return stack.is(ModItems.PHOTORESIST.get());
    }

    /** Le lot retient dès maintenant ses masques : il n'en changera plus jusqu'au testeur. */
    @Override
    double start(ItemStack pod) {
        PodContent lot = content(pod);
        consume(PhotoCellBlockEntity::isResist, LotProcesses.doses(lot.count()));
        WaferState wafer = lot.wafer();
        pod.set(ModDataComponents.POD, lot.withWafer(
                new WaferState(wantedMasks(pod), wafer.stepsDone(), false, wafer.defects())));
        return SETUP_TICKS + WAFER_TICKS * lot.count();
    }

    /** L'optique et les masques servent jusqu'au bout : sans eux, l'insolation s'arrête où elle en est. */
    @Override
    AssemblyStatus process(ItemStack pod) {
        AssemblyStatus masks = checkMasks(pod);
        if (masks != AssemblyStatus.READY) {
            pause();
            return masks;
        }
        return super.process(pod);
    }

    @Override
    ItemStack finish(ItemStack pod) {
        WaferState wafer = content(pod).wafer();
        Lithography tier = wafer.masks().orElseThrow().tier(); // posés au départ
        return withWafer(pod, new WaferState(wafer.masks(), wafer.stepsDone(), true,
                wafer.defects() + addedDefects(tier)));
    }
}
