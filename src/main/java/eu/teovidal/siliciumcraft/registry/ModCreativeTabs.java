package eu.teovidal.siliciumcraft.registry;

import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.fabrication.MacroSamples;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.sim.board.Mounting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Onglet du mode créatif. */
public final class ModCreativeTabs {

    private static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SiliciumCraft.MODID);

    /** Clé de traduction du titre de l'onglet. */
    public static final String MAIN_TITLE_KEY = "itemGroup.siliciumcraft.main";

    public static final Supplier<CreativeModeTab> MAIN = CREATIVE_TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable(MAIN_TITLE_KEY))
                    .icon(() -> ModItems.HAND_CRANK_DYNAMO.toStack())
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.HAND_CRANK_DYNAMO);
                        output.accept(ModItems.COPPER_CABLE);
                        output.accept(ModItems.LAMP);
                        output.accept(ModItems.FE_TO_GRID_CONVERTER);
                        output.accept(ModItems.GRID_TO_FE_CONVERTER);
                        output.accept(ModItems.MULTIMETER);
                        output.accept(ModItems.COPPER_WIRE);
                        output.accept(ModItems.RESISTOR);
                        output.accept(ModItems.CAPACITOR);
                        output.accept(ModItems.CAPACITOR_POLARIZED);
                        output.accept(ModItems.INDUCTOR);
                        output.accept(ModItems.SWITCH);
                        output.accept(ModItems.DIODE);
                        output.accept(ModItems.NPN);
                        output.accept(ModItems.PNP);
                        output.accept(ModItems.NMOS);
                        output.accept(ModItems.PMOS);
                        output.accept(ModItems.JFET_N);
                        output.accept(ModItems.JFET_P);
                        output.accept(ModItems.LDR);
                        output.accept(ModItems.THERMISTOR);
                        output.accept(ModItems.BATTERY);
                        output.accept(ModItems.COIL_WINDER);
                        output.accept(ModItems.VACUUM_PUMP);
                        output.accept(ModItems.CONTACTOR);
                        output.accept(ModItems.WIRE_DRAWER);
                        output.accept(ModItems.POWER_CABLE);
                        output.accept(ModItems.CIRCUIT_BREAKER);
                        output.accept(ModItems.LEAD_BATTERY);
                        output.accept(ModItems.RELAY);
                        output.accept(ModItems.TRANSFORMER);
                        output.accept(ModItems.TUBE_GRID);
                        output.accept(ModItems.VACUUM_DIODE);
                        output.accept(ModItems.TRIODE);
                        output.accept(ModItems.ZENER);
                        output.accept(ModItems.LED);
                        output.accept(ModItems.POTENTIOMETER);
                        output.accept(ModItems.CAPACITOR_HV);
                        output.accept(ModItems.BUZZER);
                        output.accept(ModItems.SPEAKER);
                        output.accept(ModItems.JACK);
                        output.accept(ModItems.REGULATOR);
                        output.accept(ModItems.OP_AMP);
                        output.accept(ModItems.OP_AMP_AUDIO);
                        output.accept(ModItems.OTA);
                        output.accept(ModItems.AUDIO_RACK);
                        output.accept(ModItems.SEVEN_SEGMENT);
                        output.accept(ModItems.LED_MATRIX);
                        output.accept(ModItems.AUDIO_SPEAKER);
                        output.accept(ModItems.AUDIO_KEYBOARD);
                        output.accept(ModItems.AUDIO_CABLE);
                        output.accept(ModItems.ELECTRONIC_WORKBENCH);
                        output.accept(ModItems.TEST_BENCH);
                        output.accept(ModItems.SCHEMATIC_PLAN);
                        output.accept(ModItems.INVENTION_SHEET);
                        output.accept(ModItems.LOGIC_WORKBENCH);
                        output.accept(ModItems.LOGIC_PLAN);
                        output.accept(ModItems.LAMINATING_PRESS);
                        output.accept(ModItems.ETCHING_STATION);
                        output.accept(ModItems.CNC_DRILL);
                        output.accept(ModItems.SOLDERING_STATION);
                        output.accept(ModItems.LAMINATE);
                        output.accept(ModItems.COPPER_CLAD);
                        output.accept(ModItems.PCB);
                        output.accept(ModItems.DIFFUSION_FURNACE);
                        output.accept(ModItems.ARC_FURNACE);
                        output.accept(ModItems.CRYSTAL_PULLER);
                        output.accept(ModItems.WAFER_SAW);
                        output.accept(ModItems.WAFER);
                        output.accept(ModItems.CONTACT_ALIGNER);
                        output.accept(ModItems.WAFER_STEPPER);
                        output.accept(ModItems.EXCIMER_SCANNER);
                        output.accept(ModItems.PROCESS_STATION);
                        output.accept(ModItems.CHIP_TESTER);
                        output.accept(ModItems.RAW_SILICON);
                        output.accept(ModItems.ALUMINIUM_INGOT);
                        output.accept(ModItems.SILICON_INGOT);
                        output.accept(ModItems.REFINED_SILICON_INGOT);
                        output.accept(ModItems.PHOTORESIST);
                        output.accept(ModItems.PROCESS_GAS);
                        output.accept(ModItems.MASK_BLANK);
                        output.accept(ModItems.DIP_PACKAGE);
                        output.accept(ModItems.QFP_PACKAGE);
                        output.accept(ModItems.SILICON_SCRAP);
                        output.accept(ModItems.QUARTZ_CRYSTAL);
                        output.accept(ModItems.COMBUSTION_GENERATOR);
                        output.accept(ModItems.CLEAN_ROOM_FILTER);
                        output.accept(ModItems.CLEAN_SUIT_HELMET);
                        output.accept(ModItems.CLEAN_SUIT_CHESTPLATE);
                        output.accept(ModItems.CLEAN_SUIT_LEGGINGS);
                        output.accept(ModItems.CLEAN_SUIT_BOOTS);
                        output.accept(ModItems.SIGNAL_CABLE);
                        output.accept(ModItems.BUS_CABLE_8);
                        output.accept(ModItems.BUS_CABLE_16);
                        output.accept(ModItems.BUS_CABLE_32);
                        output.accept(ModItems.TERMINAL);
                        output.accept(ModItems.CONVEYOR);
                        output.accept(ModItems.CONVEYOR_MOTOR);
                        output.accept(ModItems.CONVEYOR_SORTER);
                        output.accept(ModItems.OPTICAL_SENSOR);
                        output.accept(ModItems.ROBOTIC_ARM);
                        output.accept(ModItems.TEACH_PENDANT);
                        output.accept(ModItems.REEL_WINDER);
                        output.accept(ModItems.PASSIVES_LINE);
                        output.accept(ModItems.DISCRETES_LINE);
                        output.accept(ModItems.ETCHING_LINE);
                        output.accept(ModItems.SPINDLE_DRILL);
                        output.accept(ModItems.SCREEN_PRINTER);
                        output.accept(ModItems.PICK_AND_PLACE);
                        output.accept(ModItems.REFLOW_OVEN);
                        output.accept(ModItems.INSERTER);
                        output.accept(ModItems.WAVE_SOLDERER);
                        output.accept(ModItems.DEPANELER);
                        output.accept(ModItems.WAFER_POD);
                        output.accept(ModItems.POD_LOADER);
                        output.accept(ModItems.PHOTO_CELL);
                        output.accept(ModItems.PROCESS_CELL);
                        output.accept(ModItems.WAFER_PROBER);
                        output.accept(ModItems.CEILING_RAIL);
                        output.accept(ModItems.HOIST_DOCK);
                        output.accept(ModItems.SUPERVISION_STATION);
                        output.accept(ModItems.NETWORK_CABLE);
                        output.accept(ModItems.LAMINATE_PANEL);
                        output.accept(ModItems.COPPER_CLAD_PANEL);
                        output.accept(ModItems.SOLDER_PASTE);
                        output.accept(ModItems.SOLDER_BAR);
                        output.accept(ModItems.EMPTY_REEL);
                        // Bobines pleines, pour le mode créatif : une par composant monté en surface.
                        ModItems.components().stream()
                                .filter(item -> !Mounting.isThroughHole(item.getId().getPath()))
                                .forEach(item -> output.accept(ComponentReelItem.of(
                                        new ReelContent(item.get(), ReelContent.CAPACITY))));
                        output.accept(ModItems.CHASSIS);
                        output.accept(ModItems.POWER_CARD);
                        output.accept(ModItems.CPU_CARD);
                        output.accept(ModItems.RAM_CARD);
                        output.accept(ModItems.ROM_CARD);
                        output.accept(ModItems.IO_CARD);
                        output.accept(ModItems.ROM_BURNER);
                        output.accept(ModItems.CERTIFICATION_BENCH);
                        output.accept(ModItems.CHALLENGE_BENCH);
                        output.accept(ModItems.PROGRAM_TAPE);
                        output.accept(ModItems.MACRO_PLAN);
                        // Plans déjà écrits, pour le mode créatif.
                        MacroSamples.all().forEach(spec -> output.accept(MacroSamples.plan(spec)));
                    })
                    .build());

    private ModCreativeTabs() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        CREATIVE_TABS.register(modEventBus);
    }
}
