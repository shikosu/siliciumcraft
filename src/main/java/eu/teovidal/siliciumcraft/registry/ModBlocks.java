package eu.teovidal.siliciumcraft.registry;

import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.display.LedMatrixBlock;
import eu.teovidal.siliciumcraft.block.display.SevenSegmentBlock;
import eu.teovidal.siliciumcraft.block.AudioKeyboardBlock;
import eu.teovidal.siliciumcraft.block.AudioRackBlock;
import eu.teovidal.siliciumcraft.block.AudioSpeakerBlock;
import eu.teovidal.siliciumcraft.block.ChallengeBenchBlock;
import eu.teovidal.siliciumcraft.block.ChassisBlock;
import eu.teovidal.siliciumcraft.block.BusCableBlock;
import eu.teovidal.siliciumcraft.block.CableBlock;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlock;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlock;
import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlock;
import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlock;
import eu.teovidal.siliciumcraft.block.ContactorBlock;
import eu.teovidal.siliciumcraft.block.ElectronicWorkbenchBlock;
import eu.teovidal.siliciumcraft.block.FeToGridConverterBlock;
import eu.teovidal.siliciumcraft.block.GridToFeConverterBlock;
import eu.teovidal.siliciumcraft.block.HandCrankDynamoBlock;
import eu.teovidal.siliciumcraft.block.LampBlock;
import eu.teovidal.siliciumcraft.block.LeadAccumulatorBlock;
import eu.teovidal.siliciumcraft.block.LogicWorkbenchBlock;
import eu.teovidal.siliciumcraft.block.MachineBlock;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.PcbBlock;
import eu.teovidal.siliciumcraft.block.PowerCableBlock;
import eu.teovidal.siliciumcraft.block.TerminalBlock;
import eu.teovidal.siliciumcraft.block.TestBenchBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.CeilingRailBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorMotorBlock;
import eu.teovidal.siliciumcraft.block.industry.ConveyorSorterBlock;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlock;
import eu.teovidal.siliciumcraft.block.industry.NetworkCableBlock;
import eu.teovidal.siliciumcraft.block.industry.OpticalSensorBlock;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlock;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Blocs du mod.
 *
 * <p>Notion NeoForge, <b>registre</b> et {@link DeferredRegister} : Minecraft tient un
 * registre (dictionnaire identifiant → objet) pour chaque type de contenu, ouvert seulement
 * pendant une phase précise du démarrage. Un {@code DeferredRegister} note ici ce qu'il
 * faudra enregistrer, puis le fait au bon moment. Chaque champ est donc une référence
 * différée ({@link DeferredBlock}, l'équivalent d'un {@code Lazy<T>} de C#), à lire avec
 * {@code get()} une fois le jeu démarré.
 */
public final class ModBlocks {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SiliciumCraft.MODID);

    // strength(dureté, résistance aux explosions). noOcclusion() : le modèle ne remplit pas le
    // bloc, le jeu doit donc quand même dessiner les faces des blocs voisins.

    public static final DeferredBlock<HandCrankDynamoBlock> HAND_CRANK_DYNAMO =
            BLOCKS.registerBlock("hand_crank_dynamo", HandCrankDynamoBlock::new, machine());

    /** forceSolidOn() : sans cela, l'eau emporterait le câble comme une torche. */
    public static final DeferredBlock<CableBlock> COPPER_CABLE =
            BLOCKS.registerBlock("copper_cable", CableBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE).strength(0.3F).sound(SoundType.COPPER)
                    .forceSolidOn().noOcclusion());

    public static final DeferredBlock<PowerCableBlock> POWER_CABLE =
            BLOCKS.registerBlock("power_cable", PowerCableBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK).strength(0.3F).sound(SoundType.COPPER)
                    .forceSolidOn().noOcclusion());

    public static final DeferredBlock<LeadAccumulatorBlock> LEAD_BATTERY =
            BLOCKS.registerBlock("lead_battery", LeadAccumulatorBlock::new, machine());

    public static final DeferredBlock<CircuitBreakerBlock> CIRCUIT_BREAKER =
            BLOCKS.registerBlock("circuit_breaker", CircuitBreakerBlock::new, machine());

    public static final DeferredBlock<LampBlock> LAMP =
            BLOCKS.registerBlock("lamp", LampBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(0.3F).sound(SoundType.GLASS)
                    .lightLevel(LampBlock::lightLevel).noOcclusion());

    public static final DeferredBlock<FeToGridConverterBlock> FE_TO_GRID_CONVERTER =
            BLOCKS.registerBlock("fe_to_grid_converter", FeToGridConverterBlock::new, machine());

    public static final DeferredBlock<GridToFeConverterBlock> GRID_TO_FE_CONVERTER =
            BLOCKS.registerBlock("grid_to_fe_converter", GridToFeConverterBlock::new, machine());

    public static final DeferredBlock<ElectronicWorkbenchBlock> ELECTRONIC_WORKBENCH =
            BLOCKS.registerBlock("electronic_workbench", ElectronicWorkbenchBlock::new, machine());

    public static final DeferredBlock<TestBenchBlock> TEST_BENCH =
            BLOCKS.registerBlock("test_bench", TestBenchBlock::new, machine());

    public static final DeferredBlock<LogicWorkbenchBlock> LOGIC_WORKBENCH =
            BLOCKS.registerBlock("logic_workbench", LogicWorkbenchBlock::new, machine());

    /** Bloc plein : il fait partie de la paroi de la salle. noOcclusion() : sa grille est en retrait. */
    public static final DeferredBlock<CleanRoomFilterBlock> CLEAN_ROOM_FILTER =
            BLOCKS.registerBlock("clean_room_filter", CleanRoomFilterBlock::new, machine());

    public static final DeferredBlock<CombustionGeneratorBlock> COMBUSTION_GENERATOR =
            BLOCKS.registerBlock("combustion_generator", CombustionGeneratorBlock::new,
                    machine().lightLevel(CombustionGeneratorBlock::lightLevel));

    /** Carte électronique : se casse à la main, comme un répéteur. */
    public static final DeferredBlock<PcbBlock> PCB =
            BLOCKS.registerBlock("pcb", PcbBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GREEN).strength(0.3F).sound(SoundType.METAL).noOcclusion());

    public static final DeferredBlock<TerminalBlock> TERMINAL =
            BLOCKS.registerBlock("terminal", TerminalBlock::new, machine().lightLevel(TerminalBlock::lightLevel));

    // Machines de fabrication : des blocs d'une même classe.
    public static final DeferredBlock<MachineBlock> LAMINATING_PRESS = fabricationMachine(MachineKind.LAMINATING_PRESS);
    public static final DeferredBlock<MachineBlock> ETCHING_STATION = fabricationMachine(MachineKind.ETCHING_STATION);
    public static final DeferredBlock<MachineBlock> CNC_DRILL = fabricationMachine(MachineKind.CNC_DRILL);
    public static final DeferredBlock<MachineBlock> SOLDERING_STATION = fabricationMachine(MachineKind.SOLDERING_STATION);

    public static final DeferredBlock<MachineBlock> DIFFUSION_FURNACE = fabricationMachine(MachineKind.DIFFUSION_FURNACE);
    public static final DeferredBlock<MachineBlock> ARC_FURNACE = fabricationMachine(MachineKind.ARC_FURNACE);
    public static final DeferredBlock<MachineBlock> CRYSTAL_PULLER = fabricationMachine(MachineKind.CRYSTAL_PULLER);
    public static final DeferredBlock<MachineBlock> WAFER_SAW = fabricationMachine(MachineKind.WAFER_SAW);
    public static final DeferredBlock<MachineBlock> CONTACT_ALIGNER = fabricationMachine(MachineKind.CONTACT_ALIGNER);
    public static final DeferredBlock<MachineBlock> WAFER_STEPPER = fabricationMachine(MachineKind.WAFER_STEPPER);
    public static final DeferredBlock<MachineBlock> EXCIMER_SCANNER = fabricationMachine(MachineKind.EXCIMER_SCANNER);
    public static final DeferredBlock<MachineBlock> PROCESS_STATION = fabricationMachine(MachineKind.PROCESS_STATION);
    public static final DeferredBlock<MachineBlock> CHIP_TESTER = fabricationMachine(MachineKind.CHIP_TESTER);

    // Ordinateur.
    public static final DeferredBlock<ChassisBlock> CHASSIS =
            BLOCKS.registerBlock("chassis", ChassisBlock::new, machine());
    public static final DeferredBlock<MachineBlock> ROM_BURNER = fabricationMachine(MachineKind.ROM_BURNER);

    public static final DeferredBlock<CertificationBenchBlock> CERTIFICATION_BENCH =
            BLOCKS.registerBlock("certification_bench", CertificationBenchBlock::new, machine());

    public static final DeferredBlock<ChallengeBenchBlock> CHALLENGE_BENCH =
            BLOCKS.registerBlock("challenge_bench", ChallengeBenchBlock::new, machine());

    // Relais et tubes à vide.
    public static final DeferredBlock<MachineBlock> COIL_WINDER = fabricationMachine(MachineKind.COIL_WINDER);
    public static final DeferredBlock<MachineBlock> VACUUM_PUMP = fabricationMachine(MachineKind.VACUUM_PUMP);
    public static final DeferredBlock<ContactorBlock> CONTACTOR =
            BLOCKS.registerBlock("contactor", ContactorBlock::new, machine());

    public static final DeferredBlock<AudioRackBlock> AUDIO_RACK =
            BLOCKS.registerBlock("audio_rack", AudioRackBlock::new, machine());

    public static final DeferredBlock<AudioSpeakerBlock> AUDIO_SPEAKER =
            BLOCKS.registerBlock("audio_speaker", AudioSpeakerBlock::new, machine().sound(SoundType.WOOD));

    public static final DeferredBlock<AudioKeyboardBlock> AUDIO_KEYBOARD =
            BLOCKS.registerBlock("audio_keyboard", AudioKeyboardBlock::new, machine().sound(SoundType.WOOD));

    // Afficheurs.
    public static final DeferredBlock<SevenSegmentBlock> SEVEN_SEGMENT =
            BLOCKS.registerBlock("seven_segment", SevenSegmentBlock::new, machine());
    public static final DeferredBlock<LedMatrixBlock> LED_MATRIX =
            BLOCKS.registerBlock("led_matrix", LedMatrixBlock::new, machine());

    public static final DeferredBlock<MachineBlock> WIRE_DRAWER = fabricationMachine(MachineKind.WIRE_DRAWER);

    // Câbles de signaux : 1, 8, 16 ou 32 conducteurs.
    public static final DeferredBlock<BusCableBlock> SIGNAL_CABLE = busCable("signal_cable", 1);
    public static final DeferredBlock<BusCableBlock> BUS_CABLE_8 = busCable("bus_cable_8", 8);
    public static final DeferredBlock<BusCableBlock> BUS_CABLE_16 = busCable("bus_cable_16", 16);
    public static final DeferredBlock<BusCableBlock> BUS_CABLE_32 = busCable("bus_cable_32", 32);

    // Industrie.
    public static final DeferredBlock<ConveyorBlock> CONVEYOR =
            BLOCKS.registerBlock("conveyor", ConveyorBlock::new, conveyor());
    public static final DeferredBlock<ConveyorSorterBlock> CONVEYOR_SORTER =
            BLOCKS.registerBlock("conveyor_sorter", ConveyorSorterBlock::new, conveyor());
    public static final DeferredBlock<ConveyorMotorBlock> CONVEYOR_MOTOR =
            BLOCKS.registerBlock("conveyor_motor", ConveyorMotorBlock::new, machine());
    public static final DeferredBlock<OpticalSensorBlock> OPTICAL_SENSOR =
            BLOCKS.registerBlock("optical_sensor", OpticalSensorBlock::new, conveyor());
    public static final DeferredBlock<RoboticArmBlock> ROBOTIC_ARM =
            BLOCKS.registerBlock("robotic_arm", RoboticArmBlock::new, machine());

    // Ligne de montage.
    public static final DeferredBlock<MachineBlock> REEL_WINDER = fabricationMachine(MachineKind.REEL_WINDER);
    public static final DeferredBlock<AssemblyMachineBlock> PASSIVES_LINE = assembly(AssemblyKind.PASSIVES_LINE);
    public static final DeferredBlock<AssemblyMachineBlock> DISCRETES_LINE = assembly(AssemblyKind.DISCRETES_LINE);
    public static final DeferredBlock<AssemblyMachineBlock> ETCHING_LINE = assembly(AssemblyKind.ETCHING_LINE);
    public static final DeferredBlock<AssemblyMachineBlock> SPINDLE_DRILL = assembly(AssemblyKind.SPINDLE_DRILL);
    public static final DeferredBlock<AssemblyMachineBlock> SCREEN_PRINTER = assembly(AssemblyKind.SCREEN_PRINTER);
    public static final DeferredBlock<AssemblyMachineBlock> PICK_AND_PLACE = assembly(AssemblyKind.PICK_AND_PLACE);
    public static final DeferredBlock<AssemblyMachineBlock> REFLOW_OVEN = assembly(AssemblyKind.REFLOW_OVEN);
    public static final DeferredBlock<AssemblyMachineBlock> INSERTER = assembly(AssemblyKind.INSERTER);
    public static final DeferredBlock<AssemblyMachineBlock> WAVE_SOLDERER = assembly(AssemblyKind.WAVE_SOLDERER);
    public static final DeferredBlock<AssemblyMachineBlock> DEPANELER = assembly(AssemblyKind.DEPANELER);
    // Semi-conducteurs par lots.
    public static final DeferredBlock<AssemblyMachineBlock> POD_LOADER = assembly(AssemblyKind.POD_LOADER);
    public static final DeferredBlock<AssemblyMachineBlock> PHOTO_CELL = assembly(AssemblyKind.PHOTO_CELL);
    public static final DeferredBlock<AssemblyMachineBlock> PROCESS_CELL = assembly(AssemblyKind.PROCESS_CELL);
    public static final DeferredBlock<AssemblyMachineBlock> WAFER_PROBER = assembly(AssemblyKind.WAFER_PROBER);
    public static final DeferredBlock<CeilingRailBlock> CEILING_RAIL =
            BLOCKS.registerBlock("ceiling_rail", CeilingRailBlock::new, conveyor());
    public static final DeferredBlock<HoistDockBlock> HOIST_DOCK =
            BLOCKS.registerBlock("hoist_dock", HoistDockBlock::new, machine());

    public static final DeferredBlock<SupervisionStationBlock> SUPERVISION_STATION =
            BLOCKS.registerBlock("supervision_station", SupervisionStationBlock::new, machine());
    public static final DeferredBlock<NetworkCableBlock> NETWORK_CABLE =
            BLOCKS.registerBlock("network_cable", NetworkCableBlock::new, signalCable());

    private ModBlocks() {
        // Classe utilitaire : pas d'instance.
    }

    private static DeferredBlock<BusCableBlock> busCable(String name, int width) {
        return BLOCKS.registerBlock(name, properties -> new BusCableBlock(width, properties), signalCable());
    }

    private static BlockBehaviour.Properties signalCable() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.3F)
                .sound(SoundType.WOOL).forceSolidOn().noOcclusion();
    }

    private static DeferredBlock<AssemblyMachineBlock> assembly(AssemblyKind kind) {
        return BLOCKS.registerBlock(kind.getSerializedName(), properties -> new AssemblyMachineBlock(kind, properties),
                machine());
    }

    private static DeferredBlock<MachineBlock> fabricationMachine(MachineKind kind) {
        return BLOCKS.registerBlock(kind.getSerializedName(), properties -> new MachineBlock(kind, properties),
                machine());
    }

    /** Éléments légers d'une ligne : ils se démontent à la main. */
    private static BlockBehaviour.Properties conveyor() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL).strength(1.0F, 6.0F).sound(SoundType.METAL).noOcclusion();
    }

    /** Propriétés communes des machines : métal, à récolter à la pioche. */
    private static BlockBehaviour.Properties machine() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL)
                .requiresCorrectToolForDrops().noOcclusion();
    }

    /** @return les machines de fabrication */
    public static MachineBlock[] fabricationMachines() {
        return BLOCKS.getEntries().stream().map(DeferredHolder::get).filter(MachineBlock.class::isInstance)
                .toArray(MachineBlock[]::new);
    }

    /** @return le bloc d'une machine de fabrication */
    public static MachineBlock machineOf(MachineKind kind) {
        for (MachineBlock machine : fabricationMachines()) {
            if (machine.kind() == kind) {
                return machine;
            }
        }
        throw new IllegalArgumentException("Machine sans bloc : " + kind);
    }

    /** @return le bloc de cette machine de ligne */
    public static AssemblyMachineBlock assemblyOf(AssemblyKind kind) {
        return switch (kind) {
            case PASSIVES_LINE -> PASSIVES_LINE.get();
            case DISCRETES_LINE -> DISCRETES_LINE.get();
            case ETCHING_LINE -> ETCHING_LINE.get();
            case SPINDLE_DRILL -> SPINDLE_DRILL.get();
            case SCREEN_PRINTER -> SCREEN_PRINTER.get();
            case PICK_AND_PLACE -> PICK_AND_PLACE.get();
            case REFLOW_OVEN -> REFLOW_OVEN.get();
            case INSERTER -> INSERTER.get();
            case WAVE_SOLDERER -> WAVE_SOLDERER.get();
            case DEPANELER -> DEPANELER.get();
            case POD_LOADER -> POD_LOADER.get();
            case PHOTO_CELL -> PHOTO_CELL.get();
            case PROCESS_CELL -> PROCESS_CELL.get();
            case WAFER_PROBER -> WAFER_PROBER.get();
        };
    }

    /** @return les machines de la ligne de montage */
    public static AssemblyMachineBlock[] assemblyMachines() {
        return BLOCKS.getEntries().stream().map(DeferredHolder::get).filter(AssemblyMachineBlock.class::isInstance)
                .toArray(AssemblyMachineBlock[]::new);
    }

    /** @return tous les blocs du mod (utilisé par la génération de données) */
    public static List<Block> all() {
        return BLOCKS.getEntries().stream().<Block>map(DeferredHolder::get).toList();
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
