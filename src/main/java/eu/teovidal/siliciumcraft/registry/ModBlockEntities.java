package eu.teovidal.siliciumcraft.registry;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.display.LedMatrixBlockEntity;
import eu.teovidal.siliciumcraft.block.display.SevenSegmentBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioKeyboardBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioRackBlockEntity;
import eu.teovidal.siliciumcraft.block.AudioSpeakerBlockEntity;
import eu.teovidal.siliciumcraft.block.BusCableBlockEntity;
import eu.teovidal.siliciumcraft.block.CableBlockEntity;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlockEntity;
import eu.teovidal.siliciumcraft.block.ChassisBlockEntity;
import eu.teovidal.siliciumcraft.block.CircuitBreakerBlockEntity;
import eu.teovidal.siliciumcraft.block.CleanRoomFilterBlockEntity;
import eu.teovidal.siliciumcraft.block.CombustionGeneratorBlockEntity;
import eu.teovidal.siliciumcraft.block.ContactorBlockEntity;
import eu.teovidal.siliciumcraft.block.FeToGridConverterBlockEntity;
import eu.teovidal.siliciumcraft.block.GridToFeConverterBlockEntity;
import eu.teovidal.siliciumcraft.block.HandCrankDynamoBlockEntity;
import eu.teovidal.siliciumcraft.block.LampBlockEntity;
import eu.teovidal.siliciumcraft.block.LeadAccumulatorBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineBlockEntity;
import eu.teovidal.siliciumcraft.block.PcbBlockEntity;
import eu.teovidal.siliciumcraft.block.TerminalBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlock;
import eu.teovidal.siliciumcraft.block.industry.AssemblyMachineBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorMotorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.ConveyorSorterBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.OpticalSensorBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Types de BlockEntity du mod. Un {@link BlockEntityType} dit comment créer la BlockEntity
 * (référence de constructeur) et pour quels blocs elle est valide ; son identifiant est
 * écrit dans la sauvegarde pour savoir quelle classe recréer au chargement.
 */
public final class ModBlockEntities {

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SiliciumCraft.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HandCrankDynamoBlockEntity>>
            HAND_CRANK_DYNAMO = register(ModBlocks.HAND_CRANK_DYNAMO, HandCrankDynamoBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableBlockEntity>>
            COPPER_CABLE = BLOCK_ENTITIES.register("copper_cable", () -> BlockEntityType.Builder.of(
                    CableBlockEntity::new, ModBlocks.COPPER_CABLE.get(), ModBlocks.POWER_CABLE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LeadAccumulatorBlockEntity>>
            LEAD_ACCUMULATOR = register(ModBlocks.LEAD_BATTERY, LeadAccumulatorBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CircuitBreakerBlockEntity>>
            CIRCUIT_BREAKER = register(ModBlocks.CIRCUIT_BREAKER, CircuitBreakerBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LampBlockEntity>>
            LAMP = register(ModBlocks.LAMP, LampBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FeToGridConverterBlockEntity>>
            FE_TO_GRID_CONVERTER = register(ModBlocks.FE_TO_GRID_CONVERTER, FeToGridConverterBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GridToFeConverterBlockEntity>>
            GRID_TO_FE_CONVERTER = register(ModBlocks.GRID_TO_FE_CONVERTER, GridToFeConverterBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CleanRoomFilterBlockEntity>>
            CLEAN_ROOM_FILTER = register(ModBlocks.CLEAN_ROOM_FILTER, CleanRoomFilterBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CombustionGeneratorBlockEntity>>
            COMBUSTION_GENERATOR = register(ModBlocks.COMBUSTION_GENERATOR, CombustionGeneratorBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PcbBlockEntity>>
            PCB = register(ModBlocks.PCB, PcbBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TerminalBlockEntity>>
            TERMINAL = register(ModBlocks.TERMINAL, TerminalBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ChassisBlockEntity>>
            CHASSIS = register(ModBlocks.CHASSIS, ChassisBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CertificationBenchBlockEntity>>
            CERTIFICATION_BENCH = register(ModBlocks.CERTIFICATION_BENCH, CertificationBenchBlockEntity::new);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ContactorBlockEntity>>
            CONTACTOR = register(ModBlocks.CONTACTOR, ContactorBlockEntity::new);

    /** Un seul type pour toutes les machines de fabrication. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MachineBlockEntity>>
            MACHINE = BLOCK_ENTITIES.register("machine", () -> BlockEntityType.Builder.of(
                    MachineBlockEntity::create, ModBlocks.fabricationMachines()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConveyorBlockEntity>>
            CONVEYOR = register(ModBlocks.CONVEYOR, ConveyorBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConveyorSorterBlockEntity>>
            CONVEYOR_SORTER = register(ModBlocks.CONVEYOR_SORTER, ConveyorSorterBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConveyorMotorBlockEntity>>
            CONVEYOR_MOTOR = register(ModBlocks.CONVEYOR_MOTOR, ConveyorMotorBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OpticalSensorBlockEntity>>
            OPTICAL_SENSOR = register(ModBlocks.OPTICAL_SENSOR, OpticalSensorBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RoboticArmBlockEntity>>
            ROBOTIC_ARM = register(ModBlocks.ROBOTIC_ARM, RoboticArmBlockEntity::new);

    /** Un seul type pour toutes les machines de la ligne de montage. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AssemblyMachineBlockEntity>>
            ASSEMBLY_MACHINE = BLOCK_ENTITIES.register("assembly_machine", () -> BlockEntityType.Builder.of(
                    AssemblyMachineBlockEntity::create, ModBlocks.assemblyMachines()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SupervisionStationBlockEntity>>
            SUPERVISION_STATION = register(ModBlocks.SUPERVISION_STATION, SupervisionStationBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HoistDockBlockEntity>>
            HOIST_DOCK = register(ModBlocks.HOIST_DOCK, HoistDockBlockEntity::new);

    /** Un seul type pour les quatre largeurs de bus. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BusCableBlockEntity>>
            BUS_CABLE = BLOCK_ENTITIES.register("bus_cable", () -> BlockEntityType.Builder.of(
                    BusCableBlockEntity::new, ModBlocks.SIGNAL_CABLE.get(), ModBlocks.BUS_CABLE_8.get(),
                    ModBlocks.BUS_CABLE_16.get(), ModBlocks.BUS_CABLE_32.get()).build(null));

    private ModBlockEntities() {
        // Classe utilitaire : pas d'instance.
    }

    /** Enregistre un type de BlockEntity sous le même identifiant que son bloc. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AudioRackBlockEntity>>
            AUDIO_RACK = register(ModBlocks.AUDIO_RACK, AudioRackBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AudioSpeakerBlockEntity>>
            AUDIO_SPEAKER = register(ModBlocks.AUDIO_SPEAKER, AudioSpeakerBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AudioKeyboardBlockEntity>>
            AUDIO_KEYBOARD = register(ModBlocks.AUDIO_KEYBOARD, AudioKeyboardBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SevenSegmentBlockEntity>>
            SEVEN_SEGMENT = register(ModBlocks.SEVEN_SEGMENT, SevenSegmentBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LedMatrixBlockEntity>>
            LED_MATRIX = register(ModBlocks.LED_MATRIX, LedMatrixBlockEntity::new);

    private static <T extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<T>> register(
            DeferredBlock<? extends Block> block, BlockEntityType.BlockEntitySupplier<T> factory) {
        // build(null) : le paramètre sert aux conversions de sauvegardes de Mojang, inutiles à un mod.
        return BLOCK_ENTITIES.register(block.getId().getPath(),
                () -> BlockEntityType.Builder.of(factory, block.get()).build(null));
    }

    /** Branche le registre et les capabilities sur le bus du mod. */
    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
        modEventBus.addListener(ModBlockEntities::registerCapabilities);
    }

    /**
     * Déclare aux autres mods que nos convertisseurs offrent la capability « énergie FE ».
     * La fonction reçoit la face demandée et renvoie {@code null} si elle n'a pas de prise FE.
     */
    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, FE_TO_GRID_CONVERTER.get(),
                FeToGridConverterBlockEntity::energyStorage);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, GRID_TO_FE_CONVERTER.get(),
                GridToFeConverterBlockEntity::energyStorage);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CHASSIS.get(),
                (chassis, side) -> chassis.items());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CERTIFICATION_BENCH.get(),
                CertificationBenchBlockEntity::automation);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MACHINE.get(),
                (machine, side) -> machine.automation());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CONVEYOR.get(),
                (conveyor, side) -> conveyor.automation());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CONVEYOR_SORTER.get(),
                (sorter, side) -> sorter.automation());
        // Par bloc et non par BlockEntity : seule la première case d'une machine longue en a une.
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, blockEntity, side) ->
                AssemblyMachineBlock.itemsAt(level, pos, state, side), ModBlocks.assemblyMachines());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, COMBUSTION_GENERATOR.get(),
                (generator, side) -> generator.automation());
    }
}
