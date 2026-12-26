package eu.teovidal.siliciumcraft.sound;

import java.util.Optional;

import eu.teovidal.siliciumcraft.block.ChassisBlock;
import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlock;
import eu.teovidal.siliciumcraft.block.MachineBlock;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlock;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Boucles sonores des machines, synthétisées par {@code art/make_sounds.py}. Plusieurs machines partagent un
 * son quand elles font le même geste : une ligne de gravure et un bac de gravure bouillonnent pareil.
 */
public enum MachineSound {
    /** Souffle d'un ventilateur : filtre de salle blanche, châssis d'ordinateur. */
    FAN("fan", 0.22F, 10),
    /** Rouleaux d'un convoyeur : le plus discret, il y en a partout. */
    CONVEYOR("conveyor", 0.16F, 8),
    /** Broche de perçage ou de fraisage. */
    SPINDLE("spindle", 0.30F, 14),
    /** Scie à fil. */
    SAW("saw", 0.35F, 14),
    /** Arc électrique. */
    ARC("arc", 0.55F, 16),
    /** Four et résistances. */
    HEATER("heater", 0.35F, 10),
    /** Bain de gravure. */
    BUBBLES("bubbles", 0.32F, 10),
    /** Fer à souder. */
    SOLDER("solder", 0.25F, 10),
    /** Tête qui pose ou teste des composants. */
    PLACER("placer", 0.32F, 12),
    /** Lithographie : table, obturateur et lampe. */
    EXPOSURE("exposure", 0.30F, 12),
    /** Machine à bobiner ou à tréfiler. */
    WINDER("winder", 0.28F, 12),
    /** Pompe à vide. */
    PUMP("pump", 0.40F, 12),
    /** Servomoteurs d'un bras robotisé. */
    ARM("arm", 0.26F, 12),
    /** Chariot de plafond ; le son suit le chariot, pas sa station. */
    HOIST("hoist", 0.30F, 14);

    private final String id;
    private final float volume;
    private final int rangeBlocks;

    MachineSound(String id, float volume, int rangeBlocks) {
        this.id = id;
        this.volume = volume;
        this.rangeBlocks = rangeBlocks;
    }

    /** @return nom du son, sans l'identifiant du mod */
    public String id() {
        return "machine." + id;
    }

    /** @return chemin du fichier, sans dossier {@code sounds/} ni extension */
    public String file() {
        return "machine/" + id;
    }

    /** @return volume contre la machine, de 0 à 1 */
    public float volume() {
        return volume;
    }

    /** @return distance à laquelle on ne l'entend plus, en blocs */
    public int rangeBlocks() {
        return rangeBlocks;
    }

    /** @return le son que fait ce bloc en ce moment ; vide s'il est à l'arrêt ou muet */
    public static Optional<MachineSound> of(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof ConveyorBlock) {
            return state.getValue(ConveyorBlock.RUNNING) ? Optional.of(CONVEYOR) : Optional.empty();
        }
        if (!state.getOptionalValue(BlockStateProperties.LIT).orElse(false)) {
            return Optional.empty();
        }
        return Optional.ofNullable(switch (block) {
            case MachineBlock machine -> of(machine.kind());
            case AssemblyMachineBlock machine -> of(machine.kind());
            case RoboticArmBlock arm -> ARM;
            case HoistDockBlock dock -> HOIST;
            case CleanRoomFilterBlock filter -> FAN;
            case ChassisBlock chassis -> FAN;
            default -> null;
        });
    }

    public static MachineSound of(MachineKind kind) {
        return switch (kind) {
            case LAMINATING_PRESS, DIFFUSION_FURNACE, CRYSTAL_PULLER -> HEATER;
            case ETCHING_STATION -> BUBBLES;
            case CNC_DRILL -> SPINDLE;
            case SOLDERING_STATION -> SOLDER;
            case ARC_FURNACE -> ARC;
            case WAFER_SAW -> SAW;
            case CONTACT_ALIGNER, WAFER_STEPPER, EXCIMER_SCANNER -> EXPOSURE;
            case PROCESS_STATION, VACUUM_PUMP -> PUMP;
            case CHIP_TESTER, ROM_BURNER -> PLACER;
            case COIL_WINDER, WIRE_DRAWER, REEL_WINDER -> WINDER;
        };
    }

    public static MachineSound of(AssemblyKind kind) {
        return switch (kind) {
            case ETCHING_LINE -> BUBBLES;
            case SPINDLE_DRILL, DEPANELER -> SPINDLE;
            case PASSIVES_LINE, DISCRETES_LINE, SCREEN_PRINTER, PICK_AND_PLACE, INSERTER, WAFER_PROBER -> PLACER;
            case REFLOW_OVEN, WAVE_SOLDERER -> HEATER;
            case POD_LOADER -> ARM;
            case PHOTO_CELL -> EXPOSURE;
            case PROCESS_CELL -> PUMP;
        };
    }
}
