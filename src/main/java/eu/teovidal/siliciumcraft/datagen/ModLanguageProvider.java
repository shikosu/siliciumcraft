package eu.teovidal.siliciumcraft.datagen;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.ServerConfig;
import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ElectronicWorkbenchBlock;
import eu.teovidal.siliciumcraft.block.LogicWorkbenchBlock;
import eu.teovidal.siliciumcraft.item.LogicPlanItem;
import eu.teovidal.siliciumcraft.block.FeToGridConverterBlock;
import eu.teovidal.siliciumcraft.item.ChipItem;
import eu.teovidal.siliciumcraft.item.DesignedPlateItem;
import eu.teovidal.siliciumcraft.item.MaskSetItem;
import eu.teovidal.siliciumcraft.item.SiliconTooltips;
import eu.teovidal.siliciumcraft.item.WaferItem;
import eu.teovidal.siliciumcraft.block.TestBenchBlock;
import eu.teovidal.siliciumcraft.item.InventionSheetItem;
import eu.teovidal.siliciumcraft.item.MultimeterItem;
import eu.teovidal.siliciumcraft.item.PcbItem;
import eu.teovidal.siliciumcraft.item.SchematicPlanItem;
import eu.teovidal.siliciumcraft.progression.BenchService;
import eu.teovidal.siliciumcraft.registry.ModCreativeTabs;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentCatalog;
import eu.teovidal.siliciumcraft.sim.schematic.ComponentKind;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.ParamSpec;
import eu.teovidal.siliciumcraft.sim.silicon.ProcessStep;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

/**
 * Traductions. Une seule table donne les deux langues côte à côte, donc un texte ne peut pas
 * être ajouté dans l'une et oublié dans l'autre. Le générateur est lancé une fois par langue.
 */
class ModLanguageProvider extends LanguageProvider {

    static final String ENGLISH = "en_us";
    static final String FRENCH = "fr_fr";

    private final boolean french;

    ModLanguageProvider(PackOutput output, String language) {
        super(output, SiliciumCraft.MODID, language);
        this.french = FRENCH.equals(language);
    }

    @Override
    protected void addTranslations() {
        // L'item d'un bloc partage la clé de traduction de son bloc : une ligne suffit pour les deux.
        text(ModItems.HAND_CRANK_DYNAMO.get().getDescriptionId(), "Hand-Crank Dynamo", "Dynamo à manivelle");
        text(ModItems.COPPER_CABLE.get().getDescriptionId(), "Copper Cable", "Câble de cuivre");
        text(ModItems.LAMP.get().getDescriptionId(), "Lamp", "Lampe");
        text(ModItems.FE_TO_GRID_CONVERTER.get().getDescriptionId(),
                "FE to Grid Converter", "Convertisseur FE → réseau");
        text(ModItems.GRID_TO_FE_CONVERTER.get().getDescriptionId(),
                "Grid to FE Converter", "Convertisseur réseau → FE");

        text(ModItems.COPPER_WIRE.get().getDescriptionId(), "Copper Wire", "Fil de cuivre");
        text(ModItems.RESISTOR.get().getDescriptionId(), "Resistor", "Résistance");
        text(ModItems.CAPACITOR.get().getDescriptionId(), "Capacitor", "Condensateur");
        text(ModItems.INDUCTOR.get().getDescriptionId(), "Inductor", "Bobine");
        text(ModItems.SWITCH.get().getDescriptionId(), "Switch", "Interrupteur");
        text(ModItems.DIODE.get().getDescriptionId(), "Diode", "Diode");
        text(ModItems.NPN.get().getDescriptionId(), "NPN transistor", "Transistor NPN");
        text(ModItems.PNP.get().getDescriptionId(), "PNP transistor", "Transistor PNP");
        text(ModItems.NMOS.get().getDescriptionId(), "N-channel MOSFET", "MOSFET canal N");
        text(ModItems.PMOS.get().getDescriptionId(), "P-channel MOSFET", "MOSFET canal P");
        text(ModItems.BATTERY.get().getDescriptionId(), "Battery", "Pile");
        text(ModItems.MULTIMETER.get().getDescriptionId(), "Multimeter", "Multimètre");

        text(ModCreativeTabs.MAIN_TITLE_KEY, "SiliciumCraft", "SiliciumCraft");
        text(MultimeterItem.READING_KEY, "U = %s  |  I = %s  |  P = %s", "U = %s  |  I = %s  |  P = %s");
        text(FeToGridConverterBlock.SETPOINT_KEY, "Voltage setpoint: %s V", "Consigne de tension : %s V");
        text(ServerConfig.BOARD_EVENTS_KEY, "Board computing budget per tick (events)",
                "Calcul des cartes par tick (événements)");
        text(ServerConfig.COMPUTER_INSTRUCTIONS_KEY, "Computer budget per tick (instructions)",
                "Calcul des ordinateurs par tick (instructions)");
        text(ServerConfig.CABLE_OVERHEAT_KEY, "Cables melt when overloaded", "Les câbles fondent en surintensité");

        addInventionTexts();
        AudioTexts.addAll(entry -> text(entry.key(), entry.english(), entry.french()));
        ExampleTexts.addAll(entry -> text(entry.key(), entry.english(), entry.french()));
        RackTexts.addAll(entry -> text(entry.key(), entry.english(), entry.french()));
        DisplayTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        addFabricationTexts();
        addSiliconTexts();
        addCleanRoomTexts();
        ElectromechanicsTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        SensorTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        EnergyTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        IndustryTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        QuestTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        SoundTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        AssemblyTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        LotTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        addScreenTexts(ScreenTexts.MACHINE);
        addScreenTexts(ScreenTexts.EDITOR);
        addScreenTexts(ScreenTexts.SCOPE);
        addScreenTexts(CurveTexts.ALL);
        addScreenTexts(ScreenTexts.REPORT);
        addScreenTexts(ProgramTexts.all());
        addScreenTexts(ScreenTexts.LOGIC);
        addScreenTexts(ScreenTexts.BOARD);
        addScreenTexts(TerminalTexts.ALL);
        text(ModItems.TERMINAL.get().getDescriptionId(), "Serial Terminal", "Terminal série");
        ComputerTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        CertificationTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        ChallengeTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        RecipeBookTexts.ALL.forEach(entry -> text(entry.key(), entry.english(), entry.french()));
        TutorialTexts.addTo(french, this::add);
        ModAdvancements.steps().forEach(step -> {
            text(step.titleKey(), step.englishTitle(), step.frenchTitle());
            text(step.descriptionKey(), step.english(), step.french());
        });
    }

    /** Phase 4 : machines et plaques de la chaîne PCB. */
    private void addFabricationTexts() {
        text(ModItems.LAMINATING_PRESS.get().getDescriptionId(), "Laminating Press", "Presse à stratifier");
        text(ModItems.ETCHING_STATION.get().getDescriptionId(), "Etching Station", "Station de gravure");
        text(ModItems.CNC_DRILL.get().getDescriptionId(), "CNC Drill", "Perceuse CNC");
        text(ModItems.SOLDERING_STATION.get().getDescriptionId(), "Soldering Station", "Station de soudure");
        text(ModItems.LAMINATE.get().getDescriptionId(), "Laminate", "Stratifié");
        text(ModItems.COPPER_CLAD.get().getDescriptionId(), "Copper-Clad Board", "Plaque cuivrée");
        text(ModItems.ETCHED_BOARD.get().getDescriptionId(), "Etched Board", "Plaque gravée");
        text(ModItems.DRILLED_BOARD.get().getDescriptionId(), "Drilled Board", "Plaque percée");
        text(ModItems.PCB.get().getDescriptionId(), "Circuit Board", "Carte électronique");
        text(DesignedPlateItem.DESIGN_KEY, "Design: %s", "Plan : %s");
        text(DesignedPlateItem.UNNAMED_KEY, "unnamed", "sans nom");
    }

    /** Phase 5 : chaîne du silicium. */
    private void addSiliconTexts() {
        text(ModItems.DIFFUSION_FURNACE.get().getDescriptionId(), "Diffusion Furnace", "Four à diffusion");
        text(ModItems.ARC_FURNACE.get().getDescriptionId(), "Arc Furnace", "Four à arc");
        text(ModItems.CRYSTAL_PULLER.get().getDescriptionId(), "Crystal Puller", "Tireuse Czochralski");
        text(ModItems.WAFER_SAW.get().getDescriptionId(), "Wafer Saw", "Scie et polisseuse");
        text(ModItems.CONTACT_ALIGNER.get().getDescriptionId(), "Contact Aligner", "Aligneur par contact");
        text(ModItems.WAFER_STEPPER.get().getDescriptionId(), "Wafer Stepper", "Photorépéteur");
        text(ModItems.EXCIMER_SCANNER.get().getDescriptionId(), "Excimer Scanner", "Scanner à excimère");
        text(ModItems.PROCESS_STATION.get().getDescriptionId(), "Process Station", "Station de procédé");
        text(ModItems.CHIP_TESTER.get().getDescriptionId(), "Chip Tester", "Testeur de puces");
        text(ModItems.RAW_SILICON.get().getDescriptionId(), "Polycrystalline Silicon", "Silicium polycristallin");
        text(ModItems.ALUMINIUM_INGOT.get().getDescriptionId(), "Aluminium Ingot", "Lingot d'aluminium");
        text(ModItems.SILICON_INGOT.get().getDescriptionId(), "Silicon Ingot", "Lingot de silicium");
        text(ModItems.REFINED_SILICON_INGOT.get().getDescriptionId(), "Refined Silicon Ingot", "Lingot de silicium raffiné");
        text(ModItems.WAFER.get().getDescriptionId(), "Wafer", "Wafer");
        text(ModItems.PHOTORESIST.get().getDescriptionId(), "Photoresist", "Résine photosensible");
        text(ModItems.PROCESS_GAS.get().getDescriptionId(), "Process Gas", "Gaz de procédé");
        text(ModItems.MASK_BLANK.get().getDescriptionId(), "Mask Blank", "Masque vierge");
        text(ModItems.MASK_SET.get().getDescriptionId(), "Mask Set", "Jeu de masques");
        text(ModItems.DIP_PACKAGE.get().getDescriptionId(), "DIP Package", "Boîtier DIP");
        text(ModItems.QFP_PACKAGE.get().getDescriptionId(), "QFP Package", "Boîtier QFP");
        text(ModItems.CHIP.get().getDescriptionId(), "Chip", "Puce");
        text(ModItems.SILICON_SCRAP.get().getDescriptionId(), "Silicon Scrap", "Rebuts de silicium");
        text(ModItems.QUARTZ_CRYSTAL.get().getDescriptionId(), "Quartz Oscillator", "Oscillateur à quartz");

        text(SiliconTooltips.TIER_KEY, "Lithography: %s", "Gravure : %s");
        text(WaferItem.LAYER_KEY, "Layers: %s/%s", "Couches : %s/%s");
        text(WaferItem.NEXT_KEY, "Next step: %s (%s)", "Prochaine étape : %s (%s)");
        text(WaferItem.EXPOSED_KEY, "Exposed: ready to be processed", "Insolé : prêt pour un procédé");
        text(WaferItem.FINISHED_KEY, "Finished: ready for the chip tester", "Terminé : prêt pour le testeur");
        text(WaferItem.DEFECTS_KEY, "Defects: %s per cm²", "Défauts : %s par cm²");
        text(MaskSetItem.COUNT_KEY, "Masks: %s", "Masques : %s");
        text(ChipItem.TRANSISTORS_KEY, "Transistors: %s", "Transistors : %s");
        text(ChipItem.PINS_KEY, "Pins: %s", "Broches : %s");
        for (ProcessStep step : ProcessStep.values()) {
            addStep(step);
        }
        for (ProcessStep.Material material : ProcessStep.Material.values()) {
            addMaterial(material);
        }
    }

    private void addStep(ProcessStep step) {
        String key = WaferItem.stepKey(step);
        switch (step) {
            case ISOLATION -> text(key, "Isolation oxide", "Oxyde d'isolement");
            case WELL -> text(key, "N well", "Caisson N");
            case GATE -> text(key, "Gates", "Grilles");
            case N_IMPLANT -> text(key, "N implant", "Implantation N");
            case P_IMPLANT -> text(key, "P implant", "Implantation P");
            case CONTACT -> text(key, "Contacts", "Contacts");
            case METAL -> text(key, "Metal", "Métal");
            case VIA -> text(key, "Vias", "Vias");
        }
    }

    private void addMaterial(ProcessStep.Material material) {
        String key = WaferItem.materialKey(material);
        switch (material) {
            case GAS -> text(key, "process gas", "gaz de procédé");
            case N_DOPANT -> text(key, "N dopant", "dopant N");
            case P_DOPANT -> text(key, "P dopant", "dopant P");
            case METAL -> text(key, "copper wire", "fil de cuivre");
        }
    }

    /** Phase 5 : générateur et salle blanche. */
    private void addCleanRoomTexts() {
        text(ModItems.COMBUSTION_GENERATOR.get().getDescriptionId(), "Combustion Generator",
                "Générateur à combustion");
        text("screen.siliciumcraft.generator.output", "%s V  |  %s W", "%s V  |  %s W");
        text(ModItems.CLEAN_ROOM_FILTER.get().getDescriptionId(), "Filtration Unit", "Unité de filtration");
        text(ModItems.CLEAN_SUIT_HELMET.get().getDescriptionId(), "Cleanroom Hood", "Cagoule de salle blanche");
        text(ModItems.CLEAN_SUIT_CHESTPLATE.get().getDescriptionId(), "Cleanroom Jacket", "Veste de salle blanche");
        text(ModItems.CLEAN_SUIT_LEGGINGS.get().getDescriptionId(), "Cleanroom Trousers",
                "Pantalon de salle blanche");
        text(ModItems.CLEAN_SUIT_BOOTS.get().getDescriptionId(), "Cleanroom Boots", "Bottes de salle blanche");
        String room = "message.siliciumcraft.clean_room.";
        text(room + "enclosed", "ISO %s  |  %s particles/m³  |  %s m³  |  leaks: %s",
                "ISO %s  |  %s particules/m³  |  %s m³  |  fuites : %s");
        text(room + "scanning", "Detecting the room...", "Détection en cours…");
        text(room + "open", "The room is open to the outside", "Pièce ouverte sur l'extérieur");
        text(room + "too_large", "The room is too large", "Pièce trop grande");
        text(room + "unloaded", "Part of the room is not loaded", "Une partie de la pièce n'est pas chargée");
        text(room + "blocked", "The air outlet is blocked", "La sortie d'air est bouchée");
    }

    private void addScreenTexts(List<ScreenTexts.Text> texts) {
        texts.forEach(entry -> text(ScreenTexts.PREFIX + entry.key(), entry.english(), entry.french()));
    }

    /** Phase 2 : plan, établi, banc et fiche d'invention. */
    private void addInventionTexts() {
        text(ModItems.ELECTRONIC_WORKBENCH.get().getDescriptionId(), "Electronics Workbench", "Établi électronique");
        text(ModItems.TEST_BENCH.get().getDescriptionId(), "Test Bench", "Banc de test");
        text(ModItems.SCHEMATIC_PLAN.get().getDescriptionId(), "Schematic", "Plan électronique");
        text(ModItems.INVENTION_SHEET.get().getDescriptionId(), "Invention Sheet", "Fiche d'invention");

        text(ModItems.LOGIC_WORKBENCH.get().getDescriptionId(), "Logic Workbench", "Établi logique");
        text(ModItems.LOGIC_PLAN.get().getDescriptionId(), "Logic Design", "Plan logique");
        text(LogicWorkbenchBlock.HELP_KEY, "Hold a logic design to open the editor",
                "Tenez un plan logique pour ouvrir l'éditeur");
        text(ModItems.SIGNAL_CABLE.get().getDescriptionId(), "Signal Cable", "Câble de signal");
        text(ModItems.BUS_CABLE_8.get().getDescriptionId(), "8-Bit Bus Cable", "Câble de bus 8 bits");
        text(ModItems.BUS_CABLE_16.get().getDescriptionId(), "16-Bit Bus Cable", "Câble de bus 16 bits");
        text(ModItems.BUS_CABLE_32.get().getDescriptionId(), "32-Bit Bus Cable", "Câble de bus 32 bits");
        text(MultimeterItem.BUS_KEY, "Bus = %s", "Bus = %s");
        text(PcbItem.BLANK_KEY, "Blank board", "Carte sans circuit");
        text(PcbItem.INPUTS_KEY, "Inputs: %s", "Entrées : %s");
        text(PcbItem.OUTPUTS_KEY, "Outputs: %s", "Sorties : %s");
        text(PcbItem.RELAY_KEY, "Relay board, supplied at 12 V", "Carte à relais, alimentée en 12 V");
        text(PcbItem.TUBE_KEY, "Tube board, 250 V inside: warms up for a few seconds",
                "Carte à tubes, 250 V à l'intérieur : chauffe quelques secondes");
        text(PcbItem.BURNT_KEY, "Burnt out: %s", "Grillé : %s");
        text(PcbItem.AUDIO_KEY, "Audio board, supplied at ±12 V", "Carte audio, alimentée en ±12 V");
        text(LogicPlanItem.PARTS_KEY, "Elements: %s", "Éléments : %s");
        text(LogicPlanItem.CHIPS_KEY, "Subcircuits: %s", "Sous-circuits : %s");

        text(ElectronicWorkbenchBlock.HELP_KEY, "Hold a schematic to open the editor",
                "Tenez un plan électronique en main pour ouvrir l'éditeur");
        text(TestBenchBlock.HELP_KEY, "Hold a schematic to test it",
                "Tenez un plan électronique en main pour le tester");
        text(BenchService.STARTED_KEY, "Test running...", "Essai en cours…");
        text(BenchService.BUSY_KEY, "Your previous test is still running", "Votre essai précédent n'est pas fini");
        text(BenchService.QUEUE_FULL_KEY, "Too many tests are waiting, try again later",
                "Trop d'essais en attente, réessayez plus tard");
        text(BenchService.FAILED_KEY, "The test bench failed (see the server log)",
                "Le banc a échoué (voir le journal du serveur)");
        text(BenchService.INVENTED_KEY, "New invention!", "Nouvelle invention !");
        text(BenchService.INVENTORY_FULL_KEY, "You cannot remember more inventions",
                "Vous ne pouvez pas retenir d'inventions supplémentaires");
        text(InventionSheetItem.LEARNED_KEY, "Invention learned", "Invention apprise");
        text(InventionSheetItem.KNOWN_KEY, "You already know this invention", "Vous connaissez déjà cette invention");

        text(SchematicPlanItem.PARTS_KEY, "Components: %s", "Composants : %s");
        text(InventionSheetItem.GATE_KEY, "Gate: %s, %s input(s)", "Porte : %s, %s entrée(s)");
        text(InventionSheetItem.FAMILY_KEY, "Family: %s, %s", "Famille : %s, %s");
        text(InventionSheetItem.DELAY_KEY, "Propagation delay t_pd: %s", "Temps de propagation t_pd : %s");
        text(InventionSheetItem.POWER_KEY, "Static power: %s", "Puissance statique : %s");
        text(InventionSheetItem.FAN_OUT_KEY, "Fan-out: %s", "Sortance : %s");
        text(InventionSheetItem.MARGINS_KEY, "Noise margins: NM_H %s, NM_L %s",
                "Marges de bruit : NM_H %s, NM_L %s");
        text(InventionSheetItem.INVENTOR_KEY, "Inventor: %s", "Inventeur : %s");
        text(InventionSheetItem.NUMBER_LOCALE_KEY, "en-US", "fr-FR");

        for (GateType type : GateType.values()) {
            addGate(type);
        }
        text("erc.siliciumcraft.in_path", "in %s", "dans %s");
        for (ErcIssue.Code code : ErcIssue.Code.values()) {
            addIssue(code);
        }
        for (InventionReport.Reason reason : InventionReport.Reason.values()) {
            addReason(reason);
        }
        ComponentCatalog.all().forEach(this::addPart);
        ComponentCatalog.all().stream().flatMap(kind -> kind.params().stream())
                .map(ParamSpec::key).distinct().forEach(this::addParam);
    }

    private void addGate(GateType type) {
        String key = InventionSheetItem.gateKey(type);
        switch (type) {
            case BUFFER -> text(key, "Buffer", "Buffer");
            case NOT -> text(key, "NOT", "NON");
            case NAND -> text(key, "NAND", "NON-ET");
            case NOR -> text(key, "NOR", "NON-OU");
            case AND -> text(key, "AND", "ET");
            case OR -> text(key, "OR", "OU");
            case XOR -> text(key, "XOR", "OU exclusif");
            case XNOR -> text(key, "XNOR", "NON-OU exclusif");
            case TRI_STATE -> text(key, "Tri-state buffer", "Tampon 3 états");
            case SR_LATCH -> text(key, "SR latch", "Verrou SR");
            case D_LATCH -> text(key, "D latch", "Verrou D");
            case D_FLIP_FLOP -> text(key, "D flip-flop", "Bascule D");
        }
    }

    /** Un {@code switch} sans défaut : un nouveau code sans phrase est une erreur de compilation. */
    private void addIssue(ErcIssue.Code code) {
        String key = "erc.siliciumcraft." + code.name().toLowerCase(Locale.ROOT);
        switch (code) {
            case TOO_LARGE -> text(key, "The schematic is too large", "Le schéma est trop grand");
            case BAD_NAME -> text(key, "Invalid name", "Nom invalide");
            case UNKNOWN_FAMILY -> text(key, "Unknown logic family", "Famille logique inconnue");
            case OUT_OF_SHEET -> text(key, "Outside of the sheet", "En dehors de la feuille");
            case UNKNOWN_KIND -> text(key, "Unknown component type", "Type de composant inconnu");
            case BAD_REF -> text(key, "Invalid reference designator", "Repère invalide");
            case DUPLICATE_REF -> text(key, "Reference used twice", "Repère utilisé deux fois");
            case BAD_VALUE -> text(key, "Invalid component value", "Valeur de composant invalide");
            case UNCONNECTED_PIN -> text(key, "Unconnected pin", "Broche non connectée");
            case NO_GROUND -> text(key, "No ground symbol", "Aucune masse");
            case FLOATING_NODE -> text(key, "Floating node", "Nœud flottant");
            case SOURCE_LOOP -> text(key, "Loop of voltage sources (short circuit)",
                    "Boucle de sources de tension (court-circuit)");
            case SHORTED_PORTS -> text(key, "Two ports are wired together, or a port is grounded",
                    "Deux broches sont reliées entre elles, ou une broche est à la masse");
            case NOT_CONVERGED -> text(key,
                    "The simulation does not converge: is a series resistor missing?",
                    "La simulation ne converge pas : manque-t-il une résistance en série ?");
            case NUMERICAL -> text(key, "Component values are too far apart to be computed",
                    "Les valeurs des composants sont trop éloignées pour être calculées");
            case BENCH_PINS -> text(key, "The bench needs VCC, ground, 1 to 4 inputs and exactly one output",
                    "Le banc exige VCC, la masse, 1 à 4 entrées et exactement une sortie");
            case MISSING_PARTS -> text(key, "Missing components in your inventory",
                    "Composants absents de votre inventaire");
            case WIDTH_MISMATCH -> text(key, "Bus widths do not match", "Largeurs de bus différentes");
            case BAD_CIRCUIT -> text(key, "The circuit cannot be compiled", "Le circuit ne peut pas être compilé");
            case FAN_OUT -> text(key, "An output drives too many inputs", "Une sortie pilote trop d'entrées");
            case NO_BOM -> text(key, "Old gate: test it again on the bench to list its components",
                    "Porte ancienne : repassez-la au banc pour connaître ses composants");
            case GATE_NOT_OWNED -> text(key, "You have not invented this gate", "Vous n'avez pas inventé cette porte");
            case NOT_CMOS -> text(key, "Only CMOS gates (NMOS and PMOS, nothing else) fit on silicon",
                    "Seules les portes CMOS (des NMOS et des PMOS, rien d'autre) se gravent dans le silicium");
            case DIE_TOO_LARGE -> text(key, "Too many pins, or larger than the wafer",
                    "Trop de broches, ou plus grande que le wafer");
            case CPU_PORTS -> text(key, "These are not the ports of a processor",
                    "Ces ports ne sont pas ceux d'un processeur");
            case CPU_CLOCK -> text(key, "clk must drive the flip-flop clocks directly, and nothing else",
                    "clk doit aller directement aux horloges des bascules, et nulle part ailleurs");
            case CPU_LATCH -> text(key, "A processor may only store data in D flip-flops",
                    "Un processeur ne peut mémoriser que dans des bascules D");
            case UNDRIVEN -> text(key, "An input reads a wire that nothing drives",
                    "Une entrée lit un fil que rien ne pilote");
            case CPU_LOOP -> text(key, "A path through a memory has no flip-flop",
                    "Une boucle passant par une mémoire ne traverse aucune bascule");
            case SENSOR_ON_BENCH -> text(key, "The bench only tests gates: no light or temperature sensor",
                    "Le banc ne teste que des portes : pas de capteur de lumière ni de température");
            case TRANSISTORS_REQUIRED -> text(key,
                    "The bench only tests gates made of transistors: no relay, tube or finished chip."
                            + " This circuit can still be soldered onto a board",
                    "Le banc ne teste que des portes à transistors\u00a0: ni relais, ni tube, ni puce toute faite."
                            + " Ce circuit reste soudable sur une carte");
            case NO_HEATER -> text(key,
                    "A tube needs the \"Tubes\" technology: nothing else heats its filament",
                    "Un tube exige la technologie « Tubes » : rien d'autre ne chauffe son filament");
            case NO_NEGATIVE_RAIL -> text(key,
                    "The negative supply needs the \"Audio\" technology: no other board makes it",
                    "Le rail négatif demande la technologie « Audio » : aucune autre carte ne le fabrique");
        }
    }

    private void addReason(InventionReport.Reason reason) {
        String key = "bench.siliciumcraft." + reason.name().toLowerCase(Locale.ROOT);
        switch (reason) {
            case UNSUPPORTED_COMPONENT -> text(key,
                    "%1$s: the bench already provides power and signals. It only tests resistors, capacitors,"
                            + " diodes and transistors",
                    "%1$s : le banc fournit déjà l'alimentation et les signaux. Il ne teste que résistances,"
                            + " condensateurs, diodes et transistors");
            case TRANSISTORS_REQUIRED -> text(key,
                    "%1$s: the bench only tests gates made of bipolar transistors or MOSFETs, no JFET, relay,"
                            + " tube or finished chip. This circuit can still be soldered onto a board",
                    "%1$s : le banc ne teste que des portes à transistors bipolaires ou MOSFET, ni JFET, ni"
                            + " relais, ni tube, ni puce toute faite. Ce circuit reste soudable sur une carte");
            case FLOATING_PART -> text(key, "Part of the circuit is not connected to anything: look for a"
                    + " floating pin", "Une partie du circuit n'est reliée à rien : cherchez une broche en l'air");
            case SHORT_CIRCUIT -> text(key, "Short circuit: a pin is wired directly to another one, or to ground",
                    "Court-circuit : une broche est reliée directement à une autre ou à la masse");
            case BAD_SCALE -> text(key, "The component values are too far apart to be computed",
                    "Les valeurs des composants sont trop éloignées les unes des autres pour être calculées");
            case NOT_CONVERGED -> text(key, "The simulation does not converge: the circuit may be unstable",
                    "La simulation ne converge pas : le circuit est peut-être instable");
            case INVALID_LEVEL -> text(key,
                    "Inputs %1$s: the output is at %2$s V. In %3$s, it must be below %4$s V or above %5$s V",
                    "Entrées %1$s : la sortie vaut %2$s V. En %3$s, il faut moins de %4$s V ou plus de %5$s V");
            case INVALID_LEVEL_IN_SEQUENCE -> text(key,
                    "During the sequence, the output is at %1$s V. In %2$s, it must be below %3$s V or above %4$s V",
                    "Pendant la séquence, la sortie vaut %1$s V. En %2$s, il faut moins de %3$s V ou plus de"
                            + " %4$s V");
            case UNKNOWN_FUNCTION -> text(key, "No known gate has this truth table: %1$s",
                    "Aucune porte connue n'a cette table de vérité : %1$s");
            case UNKNOWN_MEMORY -> text(key, "This circuit has a memory, but it is neither an active-high SR"
                            + " latch, nor a D latch, nor a rising-edge D flip-flop",
                    "Ce circuit a une mémoire, mais ce n'est ni un verrou SR actif à 1, ni un verrou D, ni une"
                            + " bascule D sur front montant");
            case FORGETFUL_MEMORY -> text(key, "The memory fades: its state is only the charge of a capacitor."
                            + " Feed the output back so that it sustains itself",
                    "La mémoire s'efface toute seule : son état n'est qu'une charge dans un condensateur."
                            + " Rebouclez la sortie pour qu'il s'entretienne");
            case NO_NOISE_MARGIN -> text(key, "Not enough noise margin: NM_L = %1$s V, NM_H = %2$s V. A gate must"
                            + " restore its levels: for example, add two inverters at the output",
                    "Marge de bruit insuffisante : NM_L = %1$s V, NM_H = %2$s V. Une porte doit régénérer ses"
                            + " niveaux : ajoutez par exemple deux inverseurs en sortie");
            case NO_FAN_OUT -> text(key, "The output cannot even drive one input of the same gate",
                    "La sortie ne peut pas piloter une seule entrée de la même porte");
            case OSCILLATES -> text(key, "The circuit oscillates: its voltages never settle",
                    "Le circuit oscille : ses tensions ne se stabilisent jamais");
            case TOO_SLOW -> text(key, "The output is still moving one second after an input change",
                    "La sortie n'est pas stable une seconde après un changement d'entrée");
            case SETUP_TOO_LONG -> text(key, "D must be stable for more than one second before the clock",
                    "D doit rester stable plus d'une seconde avant l'horloge");
            case TRIAL_TOO_LONG -> text(key, "The trial takes too long: the circuit is too slow to settle",
                    "L'essai est trop long : le circuit met trop de temps à se stabiliser");
            case COMPONENT_BURNT -> text(key, "%3$s burns: %1$s, for %2$s at most",
                    "%3$s grille : %1$s, pour %2$s au plus");
        }
    }

    private void addPart(ComponentKind kind) {
        String key = "part.siliciumcraft." + kind.id();
        switch (kind.id()) {
            case "ground" -> text(key, "Ground", "Masse");
            case "supply" -> text(key, "Supply (VCC)", "Alimentation (VCC)");
            case "supply_negative" -> text(key, "Negative supply (VEE)", "Alimentation négative (VEE)");
            case "input" -> text(key, "Input", "Entrée");
            case "output" -> text(key, "Output", "Sortie");
            case "resistor" -> text(key, "Resistor", "Résistance");
            case "capacitor" -> text(key, "Capacitor", "Condensateur");
            case "capacitor_polarized" -> text(key, "Polarized capacitor", "Condensateur polarisé");
            case "inductor" -> text(key, "Inductor", "Bobine");
            case "switch" -> text(key, "Switch", "Interrupteur");
            case "diode" -> text(key, "Diode", "Diode");
            case "zener" -> text(key, "Zener diode", "Diode zener");
            case "led" -> text(key, "Red LED", "LED rouge");
            case "potentiometer" -> text(key, "Potentiometer", "Potentiomètre");
            case "ldr" -> text(key, "Photoresistor, LDR (GL5528)", "Photorésistance, LDR (GL5528)");
            case "thermistor" -> text(key, "NTC thermistor (MF52)", "Thermistance CTN (MF52)");
            case "capacitor_hv" -> text(key, "High-voltage capacitor", "Condensateur haute tension");
            case "transformer" -> text(key, "Transformer", "Transformateur");
            case "relay" -> text(key, "Relay", "Relais");
            case "buzzer" -> text(key, "Buzzer", "Buzzer");
            case "speaker" -> text(key, "8 Ω speaker", "Haut-parleur 8 Ω");
            case "jack" -> text(key, "Jack", "Jack");
            case "vacuum_diode" -> text(key, "Vacuum diode", "Diode à vide");
            case "triode" -> text(key, "Triode", "Triode");
            case "regulator" -> text(key, "5 V regulator (7805)", "Régulateur 5 V (7805)");
            case "op_amp" -> text(key, "Operational amplifier (LM321)", "Amplificateur opérationnel (LM321)");
            case "op_amp_audio" -> text(key, "Audio op-amp (TL072 type)", "AOP audio (type TL072)");
            case "ota" -> text(key, "Transconductance amplifier, OTA (LM13700 type)",
                    "Amplificateur à transconductance, OTA (type LM13700)");
            case "nmos" -> text(key, "N-channel MOSFET", "MOSFET canal N");
            case "pmos" -> text(key, "P-channel MOSFET", "MOSFET canal P");
            case "jfet_n" -> text(key, "N-channel JFET (2N5457)", "JFET canal N (2N5457)");
            case "jfet_p" -> text(key, "P-channel JFET (2N5460)", "JFET canal P (2N5460)");
            case "npn" -> text(key, "NPN transistor", "Transistor NPN");
            case "pnp" -> text(key, "PNP transistor", "Transistor PNP");
            case "dc_source" -> text(key, "DC source", "Source continue");
            case "sine_source" -> text(key, "Sine source", "Source sinusoïdale");
            case "pulse_source" -> text(key, "Pulse source", "Source impulsionnelle");
            case "current_source" -> text(key, "Current source", "Source de courant");
            case "ammeter" -> text(key, "Ammeter", "Ampèremètre");
            default -> throw new IllegalStateException("Composant sans traduction : " + kind.id());
        }
    }

    private void addParam(String param) {
        String key = "param.siliciumcraft." + param;
        switch (param) {
            case "closed" -> text(key, "Closed", "Fermé");
            case "adc8" -> text(key, "Width", "Largeur");
            case "r10" -> text(key, "R at 10 lx", "R à 10 lx");
            case "r25" -> text(key, "R at 25 °C", "R à 25 °C");
            case "lux" -> text(key, "Light", "Lumière");
            case "celsius" -> text(key, "Temp.", "Temp.");
            case "level" -> text(key, "Level", "Niveau");
            case "period" -> text(key, "Period", "Période");
            case "ohms" -> text(key, "Resistance", "Résistance");
            case "farads" -> text(key, "Capacitance", "Capacité");
            case "henrys" -> text(key, "Inductance", "Inductance");
            case "volts" -> text(key, "Voltage", "Tension");
            case "amps" -> text(key, "Current", "Courant");
            case "coil_volts" -> text(key, "Coil voltage", "Tension bobine");
            case "primary_volts" -> text(key, "Primary (rms)", "Primaire (eff.)");
            case "secondary_volts" -> text(key, "Secondary (rms)", "Secondaire (eff.)");
            case "zener_volts" -> text(key, "Zener voltage", "Tension zener");
            case "position" -> text(key, "Wiper position", "Curseur");
            case "rated_volts" -> text(key, "Rated voltage", "Tension nominale");
            case "jack_input" -> text(key, "Direction", "Sens");
            case "jack_signal" -> text(key, "Signal", "Signal");
            case "offset" -> text(key, "Offset", "Tension continue");
            case "amplitude" -> text(key, "Amplitude", "Amplitude");
            case "frequency" -> text(key, "Frequency", "Fréquence");
            case "low" -> text(key, "Low level", "Niveau bas");
            case "high" -> text(key, "High level", "Niveau haut");
            case "delay" -> text(key, "Delay", "Retard");
            case "rise" -> text(key, "Rise time", "Temps de montée");
            case "fall" -> text(key, "Fall time", "Temps de descente");
            case "width" -> text(key, "Pulse width", "Largeur d'impulsion");
            default -> throw new IllegalStateException("Paramètre sans traduction : " + param);
        }
    }

    private void text(String key, String englishText, String frenchText) {
        add(key, french ? frenchText : englishText);
    }
}
