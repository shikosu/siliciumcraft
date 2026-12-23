package eu.teovidal.siliciumcraft.datagen;

import eu.teovidal.siliciumcraft.datagen.IndustryTexts.Text;
import eu.teovidal.siliciumcraft.item.ComponentItem;
import eu.teovidal.siliciumcraft.item.PanelItem;
import java.util.List;

/** Textes de la ligne de montage et du poste de supervision. */
final class AssemblyTexts {

    private static final String BLOCK = "block.siliciumcraft.";
    private static final String ITEM = "item.siliciumcraft.";
    private static final String SCREEN = "screen.siliciumcraft.assembly.";
    private static final String STATUS = SCREEN + "status.";
    private static final String STATION = "screen.siliciumcraft.supervision_station.";
    private static final String RECIPE = "recipe.siliciumcraft.assembly.";

    static final List<Text> ALL = List.of(
            new Text(BLOCK + "reel_winder", "Reel Winder", "Embobineuse"),
            new Text(BLOCK + "etching_line", "Etching Line", "Ligne de gravure"),
            new Text(BLOCK + "spindle_drill", "Multi-Spindle Drill", "Perceuse multibroche"),
            new Text(BLOCK + "screen_printer", "Solder Paste Printer", "Sérigraphe"),
            new Text(BLOCK + "pick_and_place", "Pick-and-Place Machine", "Placeuse"),
            new Text(BLOCK + "reflow_oven", "Reflow Oven", "Four à refusion"),
            new Text(BLOCK + "inserter", "Through-Hole Inserter", "Inséreuse"),
            new Text(BLOCK + "wave_solderer", "Wave Soldering Machine", "Machine à vague"),
            new Text(BLOCK + "depaneler", "Depaneler", "Dépaneleuse"),
            new Text(BLOCK + "supervision_station", "Supervision Station", "Poste de supervision"),
            new Text(BLOCK + "network_cable", "Network Cable", "Câble réseau"),

            new Text(ITEM + "laminate_panel", "Laminate Panel", "Panneau stratifié"),
            new Text(ITEM + "copper_clad_panel", "Copper-Clad Panel", "Panneau cuivré"),
            new Text(ITEM + "etched_panel", "Etched Panel", "Panneau gravé"),
            new Text(ITEM + "drilled_panel", "Drilled Panel", "Panneau percé"),
            new Text(ITEM + "pasted_panel", "Panel with Solder Paste", "Panneau sérigraphié"),
            new Text(ITEM + "populated_panel", "Populated Panel", "Panneau garni"),
            new Text(ITEM + "assembled_panel", "Soldered Panel", "Panneau soudé"),
            new Text(ITEM + "inserted_panel", "Panel with Through-Hole Parts", "Panneau à souder à la vague"),
            new Text(ITEM + "wave_soldered_panel", "Wave-Soldered Panel", "Panneau soudé à la vague"),
            new Text(ITEM + "stencil", "Solder Paste Stencil", "Pochoir"),
            new Text(ITEM + "solder_paste", "Solder Paste", "Pâte à braser"),
            new Text(ITEM + "solder_bar", "Solder Bar", "Barre de soudure"),
            new Text(ITEM + "empty_reel", "Empty Reel", "Bobine vide"),
            new Text(ITEM + "component_reel", "Component Reel", "Bobine de composants"),
            new Text(ITEM + "component_reel.of", "Reel: %s", "Bobine : %s"),
            new Text("tooltip.siliciumcraft.component_reel.count", "%s of %s parts", "%s composants sur %s"),
            new Text("tooltip.siliciumcraft.panel.boards", "Boards on the panel: %s", "Cartes sur le panneau : %s"),
            new Text(PanelItem.ORDER_KEY, "Counted in an order", "Compté dans une commande"),
            new Text(ComponentItem.THROUGH_HOLE_KEY, "Through-hole: goes loose into an inserter",
                    "Traversant : en vrac dans une inséreuse"),
            new Text(ComponentItem.SURFACE_KEY, "Surface mount: on a reel, for a pick-and-place machine",
                    "Monté en surface : en bobine, pour une placeuse"),
            new Text("tooltip.siliciumcraft.chip.package.dip", "DIP package: through-hole",
                    "Boîtier DIP : traversant"),
            new Text("tooltip.siliciumcraft.chip.package.qfp", "QFP package: surface mount",
                    "Boîtier QFP : monté en surface"),

            new Text(SCREEN + "switch_on", "Turn on", "Allumer"),
            new Text(SCREEN + "switch_off", "Turn off", "Éteindre"),
            new Text(SCREEN + "chips_in", "%s chips:", "Puces %s :"),
            new Text(SCREEN + "small_chips.qfp",
                    "Chips of 40 pins or fewer: in QFP packages, placed here. Click to leave them to the inserter.",
                    "Puces de 40 broches au plus : en QFP, posées ici. Cliquez pour les laisser à l'inséreuse."),
            new Text(SCREEN + "small_chips.dip",
                    "Chips of 40 pins or fewer: in DIP packages, left to the inserter. Click to place them here.",
                    "Puces de 40 broches au plus : en DIP, laissées à l'inséreuse. Cliquez pour les poser ici."),
            new Text(SCREEN + "missing", "Missing: %s", "Manque : %s"),
            new Text(STATUS + "idle", "No panel", "Pas de panneau"),
            new Text(STATUS + "ready", "Ready", "Prêt"),
            new Text(STATUS + "working", "Working", "En marche"),
            new Text(STATUS + "no_power", "Not enough power: needs %s V, %s W",
                    "Pas assez de courant : il faut %s V, %s W"),
            new Text(STATUS + "output_full", "No room for the output", "Plus de place en sortie"),
            new Text(STATUS + "blank_panel", "This panel carries no design: etch it first",
                    "Ce panneau ne porte pas de plan : gravez-le d'abord"),
            new Text(STATUS + "no_stencil", "No stencil for this design", "Pas de pochoir pour ce plan"),
            new Text(STATUS + "no_paste", "No solder paste", "Plus de pâte à braser"),
            new Text(STATUS + "no_plan", "No design matches this panel", "Aucun plan ne correspond à ce panneau"),
            new Text(STATUS + "refused", "Design refused: %s", "Plan refusé : %s"),
            new Text(STATUS + "through_hole", "Through-hole parts missing: send it through an inserter, then the wave",
                    "Pièces traversantes à poser : passez par l'inséreuse, puis la vague"),
            new Text(STATUS + "surface_parts", "Surface-mount parts first: paste, placement, oven",
                    "Composants de surface d'abord : pâte, placeuse, four"),
            new Text(STATUS + "no_solder", "No solder bar", "Plus de barre de soudure"),
            new Text(STATUS + "checking", "Checking the design", "Vérification du plan"),
            new Text(STATUS + "plan_needed", "Put in a plan, or use a supervision station",
                    "Posez un plan, ou passez par un poste de supervision"),
            new Text(STATUS + "plan_needed.short", "No plan", "Pas de plan"),
            new Text(STATUS + "awaiting_order", "Ready: no order asks for this panel",
                    "Prête : aucune commande ne demande ce panneau"),
            new Text(STATUS + "awaiting_order.short", "Waiting for an order", "Attend une commande"),
            new Text(STATUS + "missing_parts", "Parts missing", "Composants manquants"),
            new Text(STATUS + "off", "Turned off", "Éteint"),
            new Text(STATUS + "heating", "Heating up", "En chauffe"),
            // Sur l'écran du poste, sans les valeurs : la place y est comptée.
            new Text(STATUS + "no_power.short", "Not enough power", "Pas assez de courant"),
            new Text(STATUS + "refused.short", "Design refused", "Plan refusé"),
            new Text(STATUS + "through_hole.short", "Through-hole parts", "Pièces traversantes"),
            new Text(STATUS + "surface_parts.short", "Surface parts first", "Surface d'abord"),

            new Text(STATION + "taken", "Run by another station", "Suivie par un autre poste"),
            new Text(STATION + "count", "Ordered: %s · started: %s · done: %s",
                    "Demandées : %s · lancées : %s · finies : %s"),
            new Text(STATION + "steps", "Step of 1; Shift: 10, Ctrl: 100",
                    "Pas de 1 ; Maj : 10, Ctrl : 100"),
            new Text(STATION + "interrupted", "Stopped before the end. Starting it again makes a new count.",
                    "Arrêtée avant la fin. La relancer recommence le compte."),
            new Text(STATION + "no_machine", "No machine found on the network cable.",
                    "Aucune machine au bout du câble réseau."),
            new Text(STATION + "no_power", "No power: needs 24 V, 12 W.", "Pas de courant : il faut 24 V, 12 W."),

            new Text(RECIPE + "etching_line", "The plan is kept. Three panels at a time.",
                    "Le plan est gardé. Trois panneaux à la fois."),
            new Text(RECIPE + "spindle_drill", "Up to four identical panels at a time.",
                    "Jusqu'à quatre panneaux identiques à la fois."),
            new Text(RECIPE + "screen_printer", "One pot per panel. The stencil of the same design is kept.",
                    "Un pot par panneau. Le pochoir du même plan est gardé."),
            new Text(RECIPE + "pick_and_place", "Its surface-mount parts, for each board of the panel.",
                    "Ses pièces de surface, pour chaque carte du panneau."),
            new Text(RECIPE + "reflow_oven", "Above 217 °C. Three panels at a time.",
                    "Au-dessus de 217 °C. Trois panneaux à la fois."),
            new Text(RECIPE + "inserter", "And DIP chips. Drilled panel: only if nothing is surface-mounted.",
                    "Et les puces DIP. Panneau percé : si rien n'est monté en surface."),
            new Text(RECIPE + "wave_solderer", "One bar per panel. Above 217 °C, three at a time.",
                    "Une barre par panneau. Au-dessus de 217 °C, trois à la fois."),
            new Text(RECIPE + "depaneler", "1 to 8 boards, by the size of the design.",
                    "1 à 8 cartes, selon la taille du plan."),
            new Text("guide.siliciumcraft.panels",
                    "A panel holds several identical boards: 8 up to 32 parts each, 4 up to 128, 2 up to 512, "
                            + "1 above. Press, etch and drill it like a board, then send it down an assembly line.",
                    "Un panneau porte plusieurs cartes identiques : 8 jusqu'à 32 pièces chacune, 4 jusqu'à 128, 2 "
                            + "jusqu'à 512, 1 au-delà. Il se presse, se grave et se perce comme une plaque, puis "
                            + "passe sur une ligne de montage."));

    private AssemblyTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
