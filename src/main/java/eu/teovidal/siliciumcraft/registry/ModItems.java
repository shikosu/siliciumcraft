package eu.teovidal.siliciumcraft.registry;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.item.AudioCableItem;
import eu.teovidal.siliciumcraft.item.RackModuleItem;
import eu.teovidal.siliciumcraft.item.CardItem;
import eu.teovidal.siliciumcraft.item.ChipItem;
import eu.teovidal.siliciumcraft.item.ComponentItem;
import eu.teovidal.siliciumcraft.item.ComponentReelItem;
import eu.teovidal.siliciumcraft.item.MacroPlanItem;
import eu.teovidal.siliciumcraft.item.ProgramTapeItem;
import eu.teovidal.siliciumcraft.item.DesignedPlateItem;
import eu.teovidal.siliciumcraft.item.MaskSetItem;
import eu.teovidal.siliciumcraft.item.WaferItem;
import eu.teovidal.siliciumcraft.item.InventionSheetItem;
import eu.teovidal.siliciumcraft.item.LogicPlanItem;
import eu.teovidal.siliciumcraft.item.MultimeterItem;
import eu.teovidal.siliciumcraft.item.PanelItem;
import eu.teovidal.siliciumcraft.item.PcbItem;
import eu.teovidal.siliciumcraft.item.SchematicPlanItem;
import eu.teovidal.siliciumcraft.item.TeachPendantItem;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.computer.CardKind;
import eu.teovidal.siliciumcraft.sim.silicon.ChipYield;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Items du mod. Un bloc et l'item qui permet de le poser sont deux objets distincts, dans
 * deux registres : chaque bloc a donc ici son {@link BlockItem}, avec le même identifiant.
 */
public final class ModItems {

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SiliciumCraft.MODID);

    /** Fil de cuivre fin (0,5 mm²) : matière première du câble et des bobines. */
    public static final DeferredItem<Item> COPPER_WIRE = ITEMS.registerSimpleItem("copper_wire");

    public static final DeferredItem<Item> RESISTOR = component("resistor");

    public static final DeferredItem<Item> CAPACITOR = component("capacitor");
    public static final DeferredItem<Item> INDUCTOR = component("inductor");
    public static final DeferredItem<Item> SWITCH = component("switch");
    public static final DeferredItem<Item> DIODE = component("diode");
    public static final DeferredItem<Item> NPN = component("npn");
    public static final DeferredItem<Item> PNP = component("pnp");
    public static final DeferredItem<Item> NMOS = component("nmos");
    public static final DeferredItem<Item> PMOS = component("pmos");

    /** Oscillateur à quartz des cartes logiques ; l'éditeur électronique ne le connaît pas. */
    public static final DeferredItem<Item> QUARTZ_CRYSTAL = component(PartsList.QUARTZ_KIND);

    // Relais, tubes et passifs de la phase 7 : comme les précédents, leur identifiant est celui de leur
    // type dans l'éditeur électronique.
    public static final DeferredItem<Item> RELAY = component("relay");
    public static final DeferredItem<Item> TRANSFORMER = component("transformer");
    public static final DeferredItem<Item> VACUUM_DIODE = component("vacuum_diode");
    public static final DeferredItem<Item> TRIODE = component("triode");
    public static final DeferredItem<Item> ZENER = component("zener");
    public static final DeferredItem<Item> LED = component("led");
    public static final DeferredItem<Item> POTENTIOMETER = component("potentiometer");
    public static final DeferredItem<Item> CAPACITOR_HV = component("capacitor_hv");
    public static final DeferredItem<Item> BUZZER = component("buzzer");

    // Circuits intégrés analogiques : ils sortent de la chaîne du silicium, comme une RAM.
    public static final DeferredItem<Item> REGULATOR = component("regulator");
    public static final DeferredItem<Item> OP_AMP = component("op_amp");
    public static final DeferredItem<Item> CAPACITOR_POLARIZED = component("capacitor_polarized");
    public static final DeferredItem<Item> OP_AMP_AUDIO = component("op_amp_audio");
    public static final DeferredItem<Item> SPEAKER = component("speaker");
    public static final DeferredItem<Item> JACK = component("jack");
    public static final DeferredItem<Item> OTA = component("ota");
    public static final DeferredItem<Item> JFET_N = component("jfet_n");
    public static final DeferredItem<Item> JFET_P = component("jfet_p");
    public static final DeferredItem<Item> LDR = component("ldr");
    public static final DeferredItem<Item> THERMISTOR = component("thermistor");

    /** Grille enroulée d'une triode : une pièce pour la pompe à vide, pas un composant d'éditeur. */
    public static final DeferredItem<Item> TUBE_GRID = ITEMS.registerSimpleItem("tube_grid");

    private static DeferredItem<Item> component(String name) {
        return ITEMS.registerItem(name, ComponentItem::new);
    }

    /** Les nouveaux types vont à la fin : le menu des machines désigne un composant par son rang. */
    private static final List<DeferredItem<Item>> COMPONENT_ITEMS =
            List.of(RESISTOR, CAPACITOR, INDUCTOR, SWITCH, DIODE, NPN, PNP, NMOS, PMOS, QUARTZ_CRYSTAL,
                    RELAY, TRANSFORMER, VACUUM_DIODE, TRIODE, ZENER, LED, POTENTIOMETER, CAPACITOR_HV, BUZZER,
                    REGULATOR, OP_AMP, CAPACITOR_POLARIZED, OP_AMP_AUDIO, SPEAKER, JACK, OTA, JFET_N, JFET_P,
                    LDR, THERMISTOR);

    /** Item de chaque composant : son identifiant est celui de son type dans une nomenclature. */
    private static final Map<String, DeferredItem<Item>> COMPONENTS =
            COMPONENT_ITEMS.stream()
                    .collect(Collectors.toUnmodifiableMap(item -> item.getId().getPath(), Function.identity()));

    /** Pile. Pour l'instant un composant de fabrication ; elle servira dans l'éditeur électronique (phase 2). */
    public static final DeferredItem<Item> BATTERY = ITEMS.registerSimpleItem("battery");

    public static final DeferredItem<MultimeterItem> MULTIMETER =
            ITEMS.registerItem("multimeter", MultimeterItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> HAND_CRANK_DYNAMO =
            ITEMS.registerSimpleBlockItem(ModBlocks.HAND_CRANK_DYNAMO);
    public static final DeferredItem<BlockItem> COPPER_CABLE =
            ITEMS.registerSimpleBlockItem(ModBlocks.COPPER_CABLE);
    public static final DeferredItem<BlockItem> LAMP =
            ITEMS.registerSimpleBlockItem(ModBlocks.LAMP);
    public static final DeferredItem<BlockItem> FE_TO_GRID_CONVERTER =
            ITEMS.registerSimpleBlockItem(ModBlocks.FE_TO_GRID_CONVERTER);
    public static final DeferredItem<BlockItem> GRID_TO_FE_CONVERTER =
            ITEMS.registerSimpleBlockItem(ModBlocks.GRID_TO_FE_CONVERTER);

    /** Plan électronique : un schéma par plan, d'où l'empilage à 1. */
    public static final DeferredItem<SchematicPlanItem> SCHEMATIC_PLAN =
            ITEMS.registerItem("schematic_plan", SchematicPlanItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<InventionSheetItem> INVENTION_SHEET =
            ITEMS.registerItem("invention_sheet", InventionSheetItem::new, new Item.Properties());

    public static final DeferredItem<BlockItem> ELECTRONIC_WORKBENCH =
            ITEMS.registerSimpleBlockItem(ModBlocks.ELECTRONIC_WORKBENCH);
    public static final DeferredItem<BlockItem> TEST_BENCH =
            ITEMS.registerSimpleBlockItem(ModBlocks.TEST_BENCH);

    /** Plan logique : un circuit par plan, d'où l'empilage à 1. */
    public static final DeferredItem<LogicPlanItem> LOGIC_PLAN =
            ITEMS.registerItem("logic_plan", LogicPlanItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> LOGIC_WORKBENCH =
            ITEMS.registerSimpleBlockItem(ModBlocks.LOGIC_WORKBENCH);

    public static final DeferredItem<PcbItem> PCB = ITEMS.registerItem("pcb",
            properties -> new PcbItem(ModBlocks.PCB.get(), properties), new Item.Properties().stacksTo(16));

    // Chaîne PCB : les plaques gravées et percées portent la référence de leur plan.
    public static final DeferredItem<Item> LAMINATE = ITEMS.registerSimpleItem("laminate");
    public static final DeferredItem<Item> COPPER_CLAD = ITEMS.registerSimpleItem("copper_clad");
    public static final DeferredItem<DesignedPlateItem> ETCHED_BOARD =
            ITEMS.registerItem("etched_board", DesignedPlateItem::new, new Item.Properties());
    public static final DeferredItem<DesignedPlateItem> DRILLED_BOARD =
            ITEMS.registerItem("drilled_board", DesignedPlateItem::new, new Item.Properties());

    public static final DeferredItem<BlockItem> LAMINATING_PRESS =
            ITEMS.registerSimpleBlockItem(ModBlocks.LAMINATING_PRESS);
    public static final DeferredItem<BlockItem> ETCHING_STATION =
            ITEMS.registerSimpleBlockItem(ModBlocks.ETCHING_STATION);
    public static final DeferredItem<BlockItem> CNC_DRILL =
            ITEMS.registerSimpleBlockItem(ModBlocks.CNC_DRILL);
    public static final DeferredItem<BlockItem> SOLDERING_STATION =
            ITEMS.registerSimpleBlockItem(ModBlocks.SOLDERING_STATION);

    // Chaîne du silicium : le wafer, les masques et la puce portent des données.
    public static final DeferredItem<Item> RAW_SILICON = ITEMS.registerSimpleItem("raw_silicon");
    /** Sorti du four à arc, comme le silicium : armatures des condensateurs polarisés et façades de rack. */
    public static final DeferredItem<Item> ALUMINIUM_INGOT = ITEMS.registerSimpleItem("aluminium_ingot");
    public static final DeferredItem<Item> SILICON_INGOT = ITEMS.registerSimpleItem("silicon_ingot");
    public static final DeferredItem<Item> REFINED_SILICON_INGOT = ITEMS.registerSimpleItem("refined_silicon_ingot");
    /** Un wafer obtenu sans passer par la scie (mode créatif, commande) est un wafer neuf ordinaire. */
    public static final DeferredItem<WaferItem> WAFER = ITEMS.register("wafer", () -> new WaferItem(
            new Item.Properties().stacksTo(16).component(ModDataComponents.WAFER.get(),
                    WaferState.blank(ChipYield.NEW_WAFER_DEFECTS))));
    public static final DeferredItem<Item> PHOTORESIST = ITEMS.registerSimpleItem("photoresist");
    public static final DeferredItem<Item> PROCESS_GAS = ITEMS.registerSimpleItem("process_gas");
    public static final DeferredItem<Item> MASK_BLANK = ITEMS.registerSimpleItem("mask_blank");
    public static final DeferredItem<MaskSetItem> MASK_SET =
            ITEMS.registerItem("mask_set", MaskSetItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> DIP_PACKAGE = ITEMS.registerSimpleItem("dip_package");
    public static final DeferredItem<Item> QFP_PACKAGE = ITEMS.registerSimpleItem("qfp_package");
    public static final DeferredItem<ChipItem> CHIP =
            ITEMS.registerItem("chip", ChipItem::new, new Item.Properties());
    public static final DeferredItem<Item> SILICON_SCRAP = ITEMS.registerSimpleItem("silicon_scrap");

    public static final DeferredItem<BlockItem> DIFFUSION_FURNACE =
            ITEMS.registerSimpleBlockItem(ModBlocks.DIFFUSION_FURNACE);
    public static final DeferredItem<BlockItem> ARC_FURNACE =
            ITEMS.registerSimpleBlockItem(ModBlocks.ARC_FURNACE);
    public static final DeferredItem<BlockItem> CRYSTAL_PULLER =
            ITEMS.registerSimpleBlockItem(ModBlocks.CRYSTAL_PULLER);
    public static final DeferredItem<BlockItem> WAFER_SAW =
            ITEMS.registerSimpleBlockItem(ModBlocks.WAFER_SAW);
    public static final DeferredItem<BlockItem> CONTACT_ALIGNER =
            ITEMS.registerSimpleBlockItem(ModBlocks.CONTACT_ALIGNER);
    public static final DeferredItem<BlockItem> WAFER_STEPPER =
            ITEMS.registerSimpleBlockItem(ModBlocks.WAFER_STEPPER);
    public static final DeferredItem<BlockItem> EXCIMER_SCANNER =
            ITEMS.registerSimpleBlockItem(ModBlocks.EXCIMER_SCANNER);
    public static final DeferredItem<BlockItem> PROCESS_STATION =
            ITEMS.registerSimpleBlockItem(ModBlocks.PROCESS_STATION);
    public static final DeferredItem<BlockItem> CHIP_TESTER =
            ITEMS.registerSimpleBlockItem(ModBlocks.CHIP_TESTER);

    public static final DeferredItem<BlockItem> CLEAN_ROOM_FILTER =
            ITEMS.registerSimpleBlockItem(ModBlocks.CLEAN_ROOM_FILTER);
    public static final DeferredItem<BlockItem> COMBUSTION_GENERATOR =
            ITEMS.registerSimpleBlockItem(ModBlocks.COMBUSTION_GENERATOR);

    // Combinaison de salle blanche.
    public static final DeferredItem<ArmorItem> CLEAN_SUIT_HELMET = cleanSuit("clean_suit_helmet", ArmorItem.Type.HELMET);
    public static final DeferredItem<ArmorItem> CLEAN_SUIT_CHESTPLATE =
            cleanSuit("clean_suit_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<ArmorItem> CLEAN_SUIT_LEGGINGS =
            cleanSuit("clean_suit_leggings", ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<ArmorItem> CLEAN_SUIT_BOOTS =
            cleanSuit("clean_suit_boots", ArmorItem.Type.BOOTS);

    /** Multiplicateur d'usure : celui du cuir. */
    private static DeferredItem<ArmorItem> cleanSuit(String name, ArmorItem.Type type) {
        return ITEMS.registerItem(name,
                properties -> new ArmorItem(ModArmorMaterials.CLEAN_SUIT, type, properties),
                new Item.Properties().durability(type.getDurability(5)));
    }

    public static final DeferredItem<BlockItem> SIGNAL_CABLE =
            ITEMS.registerSimpleBlockItem(ModBlocks.SIGNAL_CABLE);
    public static final DeferredItem<BlockItem> BUS_CABLE_8 =
            ITEMS.registerSimpleBlockItem(ModBlocks.BUS_CABLE_8);
    public static final DeferredItem<BlockItem> BUS_CABLE_16 =
            ITEMS.registerSimpleBlockItem(ModBlocks.BUS_CABLE_16);
    public static final DeferredItem<BlockItem> BUS_CABLE_32 =
            ITEMS.registerSimpleBlockItem(ModBlocks.BUS_CABLE_32);

    // Ordinateur : châssis, cartes, plan de puce, bande et graveur.
    public static final DeferredItem<BlockItem> CHASSIS = ITEMS.registerSimpleBlockItem(ModBlocks.CHASSIS);
    public static final DeferredItem<BlockItem> ROM_BURNER = ITEMS.registerSimpleBlockItem(ModBlocks.ROM_BURNER);
    public static final DeferredItem<BlockItem> CERTIFICATION_BENCH =
            ITEMS.registerSimpleBlockItem(ModBlocks.CERTIFICATION_BENCH);
    public static final DeferredItem<BlockItem> CHALLENGE_BENCH =
            ITEMS.registerSimpleBlockItem(ModBlocks.CHALLENGE_BENCH);
    public static final DeferredItem<CardItem> POWER_CARD = card("power_card", CardKind.POWER);
    public static final DeferredItem<CardItem> CPU_CARD = card("cpu_card", CardKind.CPU);
    public static final DeferredItem<CardItem> RAM_CARD = card("ram_card", CardKind.RAM);
    public static final DeferredItem<CardItem> ROM_CARD = card("rom_card", CardKind.ROM);
    public static final DeferredItem<CardItem> IO_CARD = card("io_card", CardKind.IO);
    public static final DeferredItem<MacroPlanItem> MACRO_PLAN =
            ITEMS.registerItem("macro_plan", MacroPlanItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<ProgramTapeItem> PROGRAM_TAPE =
            ITEMS.registerItem("program_tape", ProgramTapeItem::new, new Item.Properties().stacksTo(1));

    private static DeferredItem<CardItem> card(String name, CardKind kind) {
        return ITEMS.registerItem(name, properties -> new CardItem(kind, properties),
                new Item.Properties().stacksTo(1));
    }

    /** @return les items de composants, dans un ordre fixe */
    public static List<DeferredItem<Item>> components() {
        return COMPONENT_ITEMS;
    }

    /** @return l'item du type de composant {@code kindId}, s'il en a un */
    public static Optional<Item> forComponent(String kindId) {
        return Optional.ofNullable(COMPONENTS.get(kindId)).map(DeferredItem::get);
    }

    public static final DeferredItem<BlockItem> TERMINAL =
            ITEMS.registerSimpleBlockItem(ModBlocks.TERMINAL);

    public static final DeferredItem<BlockItem> COIL_WINDER =
            ITEMS.registerSimpleBlockItem(ModBlocks.COIL_WINDER);
    public static final DeferredItem<BlockItem> VACUUM_PUMP =
            ITEMS.registerSimpleBlockItem(ModBlocks.VACUUM_PUMP);
    public static final DeferredItem<BlockItem> CONTACTOR =
            ITEMS.registerSimpleBlockItem(ModBlocks.CONTACTOR);
    public static final DeferredItem<BlockItem> AUDIO_RACK =
            ITEMS.registerSimpleBlockItem(ModBlocks.AUDIO_RACK);
    public static final DeferredItem<BlockItem> SEVEN_SEGMENT =
            ITEMS.registerSimpleBlockItem(ModBlocks.SEVEN_SEGMENT);
    public static final DeferredItem<BlockItem> LED_MATRIX =
            ITEMS.registerSimpleBlockItem(ModBlocks.LED_MATRIX);
    public static final DeferredItem<BlockItem> AUDIO_SPEAKER =
            ITEMS.registerSimpleBlockItem(ModBlocks.AUDIO_SPEAKER);
    public static final DeferredItem<BlockItem> AUDIO_KEYBOARD =
            ITEMS.registerSimpleBlockItem(ModBlocks.AUDIO_KEYBOARD);
    public static final DeferredItem<RackModuleItem> RACK_MODULE =
            ITEMS.registerItem("rack_module", RackModuleItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<AudioCableItem> AUDIO_CABLE =
            ITEMS.registerItem("audio_cable", AudioCableItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> POWER_CABLE =
            ITEMS.registerSimpleBlockItem(ModBlocks.POWER_CABLE);
    /** Non empilable : chaque accumulateur porte sa charge. */
    public static final DeferredItem<BlockItem> LEAD_BATTERY =
            ITEMS.registerSimpleBlockItem(ModBlocks.LEAD_BATTERY, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> CIRCUIT_BREAKER =
            ITEMS.registerSimpleBlockItem(ModBlocks.CIRCUIT_BREAKER);
    public static final DeferredItem<BlockItem> WIRE_DRAWER =
            ITEMS.registerSimpleBlockItem(ModBlocks.WIRE_DRAWER);

    // Industrie.
    public static final DeferredItem<BlockItem> CONVEYOR = ITEMS.registerSimpleBlockItem(ModBlocks.CONVEYOR);
    public static final DeferredItem<BlockItem> CONVEYOR_MOTOR =
            ITEMS.registerSimpleBlockItem(ModBlocks.CONVEYOR_MOTOR);
    public static final DeferredItem<BlockItem> CONVEYOR_SORTER =
            ITEMS.registerSimpleBlockItem(ModBlocks.CONVEYOR_SORTER);
    public static final DeferredItem<BlockItem> OPTICAL_SENSOR =
            ITEMS.registerSimpleBlockItem(ModBlocks.OPTICAL_SENSOR);
    public static final DeferredItem<BlockItem> ROBOTIC_ARM = ITEMS.registerSimpleBlockItem(ModBlocks.ROBOTIC_ARM);
    public static final DeferredItem<TeachPendantItem> TEACH_PENDANT =
            ITEMS.registerItem("teach_pendant", TeachPendantItem::new, new Item.Properties().stacksTo(1));

    // Ligne de montage : le panneau change d'item à chaque étape, un tri ou un bras peut donc le reconnaître.
    public static final DeferredItem<Item> LAMINATE_PANEL = panel("laminate_panel", Item::new);
    public static final DeferredItem<Item> COPPER_CLAD_PANEL = panel("copper_clad_panel", Item::new);
    public static final DeferredItem<PanelItem> ETCHED_PANEL = panel("etched_panel", PanelItem::new);
    public static final DeferredItem<PanelItem> DRILLED_PANEL = panel("drilled_panel", PanelItem::new);
    public static final DeferredItem<PanelItem> PASTED_PANEL = panel("pasted_panel", PanelItem::new);
    public static final DeferredItem<PanelItem> POPULATED_PANEL = panel("populated_panel", PanelItem::new);
    public static final DeferredItem<PanelItem> ASSEMBLED_PANEL = panel("assembled_panel", PanelItem::new);
    public static final DeferredItem<PanelItem> INSERTED_PANEL = panel("inserted_panel", PanelItem::new);
    public static final DeferredItem<PanelItem> WAVE_SOLDERED_PANEL = panel("wave_soldered_panel", PanelItem::new);
    public static final DeferredItem<DesignedPlateItem> STENCIL =
            ITEMS.registerItem("stencil", DesignedPlateItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> SOLDER_PASTE = ITEMS.registerSimpleItem("solder_paste");
    public static final DeferredItem<Item> SOLDER_BAR = ITEMS.registerSimpleItem("solder_bar");
    public static final DeferredItem<Item> EMPTY_REEL = ITEMS.registerSimpleItem("empty_reel");
    public static final DeferredItem<ComponentReelItem> COMPONENT_REEL =
            ITEMS.registerItem("component_reel", ComponentReelItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<BlockItem> REEL_WINDER = ITEMS.registerSimpleBlockItem(ModBlocks.REEL_WINDER);
    public static final DeferredItem<BlockItem> PASSIVES_LINE =
            ITEMS.registerSimpleBlockItem(ModBlocks.PASSIVES_LINE);
    public static final DeferredItem<BlockItem> DISCRETES_LINE =
            ITEMS.registerSimpleBlockItem(ModBlocks.DISCRETES_LINE);
    public static final DeferredItem<BlockItem> ETCHING_LINE = ITEMS.registerSimpleBlockItem(ModBlocks.ETCHING_LINE);
    public static final DeferredItem<BlockItem> SPINDLE_DRILL =
            ITEMS.registerSimpleBlockItem(ModBlocks.SPINDLE_DRILL);
    public static final DeferredItem<BlockItem> SCREEN_PRINTER =
            ITEMS.registerSimpleBlockItem(ModBlocks.SCREEN_PRINTER);
    public static final DeferredItem<BlockItem> PICK_AND_PLACE =
            ITEMS.registerSimpleBlockItem(ModBlocks.PICK_AND_PLACE);
    public static final DeferredItem<BlockItem> REFLOW_OVEN = ITEMS.registerSimpleBlockItem(ModBlocks.REFLOW_OVEN);
    public static final DeferredItem<BlockItem> INSERTER = ITEMS.registerSimpleBlockItem(ModBlocks.INSERTER);
    public static final DeferredItem<BlockItem> WAVE_SOLDERER =
            ITEMS.registerSimpleBlockItem(ModBlocks.WAVE_SOLDERER);
    public static final DeferredItem<BlockItem> DEPANELER = ITEMS.registerSimpleBlockItem(ModBlocks.DEPANELER);
    // Semi-conducteurs par lots.
    public static final DeferredItem<WaferPodItem> WAFER_POD =
            ITEMS.registerItem("wafer_pod", WaferPodItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<BlockItem> POD_LOADER = ITEMS.registerSimpleBlockItem(ModBlocks.POD_LOADER);
    public static final DeferredItem<BlockItem> PHOTO_CELL = ITEMS.registerSimpleBlockItem(ModBlocks.PHOTO_CELL);
    public static final DeferredItem<BlockItem> PROCESS_CELL = ITEMS.registerSimpleBlockItem(ModBlocks.PROCESS_CELL);
    public static final DeferredItem<BlockItem> WAFER_PROBER = ITEMS.registerSimpleBlockItem(ModBlocks.WAFER_PROBER);
    public static final DeferredItem<BlockItem> CEILING_RAIL = ITEMS.registerSimpleBlockItem(ModBlocks.CEILING_RAIL);
    public static final DeferredItem<BlockItem> HOIST_DOCK = ITEMS.registerSimpleBlockItem(ModBlocks.HOIST_DOCK);

    public static final DeferredItem<BlockItem> SUPERVISION_STATION =
            ITEMS.registerSimpleBlockItem(ModBlocks.SUPERVISION_STATION);
    public static final DeferredItem<BlockItem> NETWORK_CABLE =
            ITEMS.registerSimpleBlockItem(ModBlocks.NETWORK_CABLE);

    private static <T extends Item> DeferredItem<T> panel(String name, Function<Item.Properties, T> factory) {
        return ITEMS.registerItem(name, factory, new Item.Properties().stacksTo(16));
    }

    private ModItems() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
