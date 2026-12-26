package eu.teovidal.siliciumcraft.block;

import java.util.Optional;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.fabrication.BoardProcesses;
import eu.teovidal.siliciumcraft.fabrication.ChipProcesses;
import eu.teovidal.siliciumcraft.fabrication.MachineProcess;
import eu.teovidal.siliciumcraft.fabrication.RomProcesses;
import eu.teovidal.siliciumcraft.fabrication.SiliconProcesses;
import eu.teovidal.siliciumcraft.fabrication.TubeProcesses;
import eu.teovidal.siliciumcraft.fabrication.WireProcesses;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.registry.ModTags;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;

/**
 * Tout ce qui distingue les machines de fabrication ({@code docs/07-FABRICATION.md}) : emplacements,
 * durée, puissance et procédé. Le bloc, le menu et l'écran sont communs.
 *
 * <p>Les emplacements sont numérotés dans cet ordre : entrées (en haut), matières (la grille du bas),
 * sorties.
 */
public enum MachineKind implements StringRepresentable {

    // ---- Chaîne PCB ----

    /** Stratifié + lingot de cuivre → plaque cuivrée. */
    LAMINATING_PRESS("laminating_press", 24.0, 240.0, 200, 2, 0, 1, BoardProcesses::press),
    /** Plaque cuivrée + plan (non consommé) → plaque gravée. */
    ETCHING_STATION("etching_station", 24.0, 48.0, 400, 2, 0, 1, BoardProcesses::etch),
    /** Plaque gravée → plaque percée. */
    CNC_DRILL("cnc_drill", 24.0, 96.0, 200, 1, 0, 1, BoardProcesses::drill),
    /** Plaque percée + plan + composants → carte. Sa durée minimale est de 2 s. */
    SOLDERING_STATION("soldering_station", 24.0, 48.0, 40, 2, 18, 1, null),

    // ---- Semi-conducteurs discrets ----

    /** Trois couches de dopants, du silicium et du fil → transistors et diodes. */
    DIFFUSION_FURNACE("diffusion_furnace", 24.0, 240.0, 200, 3, 9, 1, SiliconProcesses::diffuse),

    // ---- Chaîne silicium ----

    /** Quartz + charbon → silicium polycristallin ; argile + charbon → aluminium. */
    ARC_FURNACE("arc_furnace", 24.0, 360.0, 600, 2, 0, 1, SiliconProcesses::melt),
    /** Silicium + dopant P → lingot monocristallin (Czochralski). */
    CRYSTAL_PULLER("crystal_puller", 48.0, 720.0, 3_600, 2, 0, 1, SiliconProcesses::pull),
    /** Lingot → wafers polis. */
    WAFER_SAW("wafer_saw", 24.0, 240.0, 400, 1, 0, 1, SiliconProcesses::saw),
    /** Lithographie de tier 1 : fait aussi les masques. */
    CONTACT_ALIGNER("contact_aligner", 24.0, 360.0, 200, 3, 0, 1, ChipProcesses::expose),
    /** Lithographie de tier 2. */
    WAFER_STEPPER("wafer_stepper", 24.0, 360.0, 200, 3, 0, 1, ChipProcesses::expose),
    /** Lithographie de tier 3. */
    EXCIMER_SCANNER("excimer_scanner", 48.0, 720.0, 200, 3, 0, 1, ChipProcesses::expose),
    /** Wafer insolé + matière → wafer avec une couche de plus. */
    PROCESS_STATION("process_station", 24.0, 360.0, 200, 1, 9, 1, ChipProcesses::process),
    /** Wafer fini + plan (non consommé) + boîtiers → puces et rebuts. */
    CHIP_TESTER("chip_tester", 24.0, 96.0, 100, 3, 0, 2, ChipProcesses::test),

    // ---- Ordinateur ----

    /** Carte ROM + bande (non consommée) → carte ROM gravée. */
    ROM_BURNER("rom_burner", 24.0, 48.0, 200, 2, 0, 1, RomProcesses::burn),

    // ---- Relais et tubes à vide ----

    /** Noyau en fer + fil de cuivre (+ or pour les contacts) → bobines, relais ou transformateur. */
    COIL_WINDER("coil_winder", 12.0, 36.0, 200, 1, 3, 1, TubeProcesses::wind),
    /** Fiole (+ grille) + électrodes et filament → tube à vide, diode ou triode. */
    VACUUM_PUMP("vacuum_pump", 12.0, 36.0, 200, 2, 3, 1, TubeProcesses::seal),

    // ---- Électricité ----

    /** Lingot de cuivre → fils ; lingots et papier → câble de puissance. */
    WIRE_DRAWER("wire_drawer", 12.0, 36.0, 100, 2, 0, 1, WireProcesses::draw),

    // ---- Industrie ----

    /** Composants en vrac + bobine vide → bobine pleine, en 6,4 s (40 composants par seconde). */
    REEL_WINDER("reel_winder", 24.0, 48.0, 128, 1, 9, 2, null);

    /** Emplacement de la pièce travaillée (plaque, wafer…), commun à toutes les machines. */
    public static final int BOARD_SLOT = 0;
    /** Emplacement du lingot (presse) ou du plan. */
    public static final int SECOND_SLOT = 1;
    public static final int THIRD_SLOT = 2;

    public static final Codec<MachineKind> CODEC = StringRepresentable.fromEnum(MachineKind::values);

    private final String id;
    private final double nominalV;
    private final double nominalW;
    private final int durationTicks;
    private final int inputSlots;
    private final int materialSlots;
    private final int outputSlots;
    private final MachineProcess process;

    /** @param process {@code null} pour la soudure et l'embobineuse, qui prennent leurs composants un par un */
    MachineKind(String id, double nominalV, double nominalW, int durationTicks, int inputSlots,
                int materialSlots, int outputSlots, MachineProcess process) {
        this.id = id;
        this.nominalV = nominalV;
        this.nominalW = nominalW;
        this.durationTicks = durationTicks;
        this.inputSlots = inputSlots;
        this.materialSlots = materialSlots;
        this.outputSlots = outputSlots;
        this.process = process;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    /** @return tension nominale en volts */
    public double nominalV() {
        return nominalV;
    }

    /** @return puissance nominale en watts */
    public double nominalW() {
        return nominalW;
    }

    /** @return durée d'une opération à puissance nominale, en ticks (pour la soudure : durée minimale) */
    public int durationTicks() {
        return durationTicks;
    }

    public int inputSlots() {
        return inputSlots;
    }

    public int materialSlots() {
        return materialSlots;
    }

    public int outputSlots() {
        return outputSlots;
    }

    /** @return le premier emplacement de sortie ; tous les suivants en sont aussi */
    public int outputSlot() {
        return inputSlots + materialSlots;
    }

    public int slotCount() {
        return outputSlot() + outputSlots;
    }

    public MachineProcess process() {
        return process;
    }

    /** @return la finesse de gravure, pour les machines de lithographie */
    public Optional<Lithography> tier() {
        return switch (this) {
            case CONTACT_ALIGNER -> Optional.of(Lithography.T1);
            case WAFER_STEPPER -> Optional.of(Lithography.T2);
            case EXCIMER_SCANNER -> Optional.of(Lithography.T3);
            default -> Optional.empty();
        };
    }

    /** @return vrai si l'item peut être déposé dans cet emplacement ; une sortie n'accepte rien */
    public boolean accepts(int slot, ItemStack stack) {
        if (slot >= outputSlot()) {
            return false;
        }
        boolean first = slot == BOARD_SLOT;
        return switch (this) {
            case LAMINATING_PRESS -> first
                    ? stack.is(ModItems.LAMINATE.get()) || stack.is(ModItems.LAMINATE_PANEL.get())
                    : stack.is(Tags.Items.INGOTS_COPPER);
            case ETCHING_STATION -> first
                    ? stack.is(ModItems.COPPER_CLAD.get()) || stack.is(ModItems.COPPER_CLAD_PANEL.get())
                            || stack.is(Tags.Items.INGOTS_IRON) // pochoir
                    : isPlan(stack);
            case CNC_DRILL -> stack.is(ModItems.ETCHED_BOARD.get()) || stack.is(ModItems.ETCHED_PANEL.get());
            case SOLDERING_STATION -> slot >= inputSlots
                    ? stack.is(ModItems.CHIP.get())
                            || ModItems.components().stream().anyMatch(item -> stack.is(item.get()))
                    : first ? stack.is(ModItems.DRILLED_BOARD.get()) : isPlan(stack);
            case DIFFUSION_FURNACE -> slot < inputSlots
                    ? isDopant(stack) || stack.is(Tags.Items.GLASS_PANES) || stack.is(Tags.Items.DUSTS_GLOWSTONE)
                    : stack.is(ModItems.RAW_SILICON.get()) || stack.is(ModItems.COPPER_WIRE.get());
            case ARC_FURNACE -> first ? stack.is(Tags.Items.GEMS_QUARTZ) || stack.is(Items.CLAY_BALL)
                    : stack.is(ItemTags.COALS);
            case CRYSTAL_PULLER -> first
                    ? stack.is(ModItems.RAW_SILICON.get()) || stack.is(ModItems.SILICON_INGOT.get())
                    : stack.is(ModTags.P_DOPANTS);
            case WAFER_SAW -> stack.is(ModItems.SILICON_INGOT.get()) || stack.is(ModItems.REFINED_SILICON_INGOT.get());
            case CONTACT_ALIGNER, WAFER_STEPPER, EXCIMER_SCANNER -> switch (slot) {
                case BOARD_SLOT -> stack.is(ModItems.MASK_BLANK.get()) || stack.is(ModItems.WAFER.get());
                case SECOND_SLOT -> isDie(stack) || stack.is(ModItems.MASK_SET.get());
                default -> stack.is(ModItems.PHOTORESIST.get());
            };
            case PROCESS_STATION -> slot < inputSlots ? stack.is(ModItems.WAFER.get())
                    : stack.is(ModItems.PROCESS_GAS.get()) || isDopant(stack) || stack.is(ModItems.COPPER_WIRE.get());
            case CHIP_TESTER -> switch (slot) {
                case BOARD_SLOT -> stack.is(ModItems.WAFER.get());
                case SECOND_SLOT -> isDie(stack);
                default -> stack.is(ModItems.DIP_PACKAGE.get()) || stack.is(ModItems.QFP_PACKAGE.get());
            };
            case ROM_BURNER -> first ? stack.is(ModItems.ROM_CARD.get()) : stack.is(ModItems.PROGRAM_TAPE.get());
            case COIL_WINDER -> slot < inputSlots
                    ? stack.is(Tags.Items.NUGGETS_IRON) || stack.is(Tags.Items.INGOTS_IRON)
                    : stack.is(ModItems.COPPER_WIRE.get()) || stack.is(Tags.Items.NUGGETS_GOLD);
            case VACUUM_PUMP -> switch (slot) {
                case BOARD_SLOT -> stack.is(Items.GLASS_BOTTLE);
                case SECOND_SLOT -> stack.is(ModItems.TUBE_GRID.get());
                default -> stack.is(Tags.Items.NUGGETS_IRON) || stack.is(ItemTags.COALS)
                        || stack.is(ModItems.COPPER_WIRE.get());
            };
            case WIRE_DRAWER -> first ? stack.is(Tags.Items.INGOTS_COPPER) : stack.is(Items.PAPER);
            case REEL_WINDER -> first ? stack.is(ModItems.EMPTY_REEL.get()) || isOpenReel(stack)
                    : isTapeable(stack);
        };
    }

    /** Un dessin de puce : circuit du joueur, ou plan de mémoire ou de processeur. */
    private static boolean isDie(ItemStack stack) {
        return stack.is(ModItems.LOGIC_PLAN.get()) || stack.is(ModItems.MACRO_PLAN.get());
    }

    private static boolean isOpenReel(ItemStack stack) {
        ReelContent content = stack.get(ModDataComponents.REEL);
        return content != null && !content.isFull();
    }

    /** Un composant traversant ne se met pas en bobine : la placeuse n'en ferait rien. */
    private static boolean isTapeable(ItemStack stack) {
        return ModItems.components().stream()
                .anyMatch(item -> stack.is(item.get()) && !Mounting.isThroughHole(item.getId().getPath()));
    }

    private static boolean isDopant(ItemStack stack) {
        return stack.is(ModTags.N_DOPANTS) || stack.is(ModTags.P_DOPANTS);
    }

    /** Une carte peut être logique ou analogique. */
    private static boolean isPlan(ItemStack stack) {
        return stack.is(ModItems.LOGIC_PLAN.get()) || stack.is(ModItems.SCHEMATIC_PLAN.get());
    }
}
