package eu.teovidal.siliciumcraft.datagen;

import eu.teovidal.siliciumcraft.datagen.IndustryTexts.Text;
import eu.teovidal.siliciumcraft.item.WaferPodItem;
import java.util.List;

/** Textes des machines à lots de wafers et du rail de plafond. */
final class LotTexts {

    private static final String BLOCK = "block.siliciumcraft.";
    private static final String SCREEN = "screen.siliciumcraft.assembly.";
    private static final String STATUS = SCREEN + "status.";
    private static final String HINT = SCREEN + "lot.hint.";
    private static final String STATION = "screen.siliciumcraft.supervision_station.";
    private static final String DOCK = "screen.siliciumcraft.hoist_dock.";
    private static final String RECIPE = "recipe.siliciumcraft.assembly.";

    static final List<Text> ALL = List.of(
            new Text(BLOCK + "pod_loader", "Lot Loader", "Chargeur de lots"),
            new Text(BLOCK + "photo_cell", "Lithography Cell", "Cellule de lithographie"),
            new Text(BLOCK + "process_cell", "Process Cell", "Îlot de procédés"),
            new Text(BLOCK + "wafer_prober", "Lot Tester", "Testeur de lots"),
            new Text(BLOCK + "ceiling_rail", "Ceiling Rail", "Rail de plafond"),
            new Text(BLOCK + "hoist_dock", "Hoist Dock", "Station du chariot"),
            new Text("item.siliciumcraft.wafer_pod", "Wafer Pod", "Boîte à wafers"),
            new Text(WaferPodItem.COUNT_KEY, "%s of %s wafers", "%s wafers sur %s"),
            new Text(WaferPodItem.EMPTY_KEY, "Empty: holds %s identical wafers",
                    "Vide : contient %s wafers identiques"),
            new Text(WaferPodItem.UNLOAD_KEY, "Right-click to empty it", "Clic droit pour la vider"),

            new Text(SCREEN + "lot", "Layer %s/%s, %s wafers", "Couche %s/%s, %s wafers"),
            new Text(STATUS + "no_pod", "No pod on the port", "Pas de boîte sur le port"),
            new Text(STATUS + "no_wafers", "Not enough identical wafers", "Pas assez de wafers identiques"),
            new Text(STATUS + "no_optics", "No lithography machine inside", "Pas de machine de lithographie"),
            new Text(STATUS + "wrong_optics", "These masks need another lithography machine",
                    "Ces masques demandent une autre machine de lithographie"),
            new Text(STATUS + "wrong_optics.short", "Wrong lithography", "Autre lithographie"),
            new Text(STATUS + "no_masks", "The masks of this lot are not here",
                    "Les masques de ce lot ne sont pas ici"),
            new Text(STATUS + "no_masks.short", "Masks missing", "Masques manquants"),
            new Text(STATUS + "no_resist", "Not enough photoresist", "Pas assez de résine"),
            new Text(STATUS + "no_gas", "Not enough process gas", "Pas assez de gaz"),
            new Text(STATUS + "no_n_dopant", "Not enough N dopant", "Pas assez de dopant N"),
            new Text(STATUS + "no_p_dopant", "Not enough P dopant", "Pas assez de dopant P"),
            new Text(STATUS + "no_metal", "Not enough copper wire", "Pas assez de fil de cuivre"),
            new Text(STATUS + "no_die_plan", "The plan of this lot is not here", "Le plan de ce lot n'est pas ici"),
            new Text(STATUS + "no_die_plan.short", "Plan missing", "Plan manquant"),
            new Text(STATUS + "no_packages", "Not enough packages", "Pas assez de boîtiers"),

            new Text(HINT + "pod_loader.input", "Empty pods", "Boîtes vides"),
            new Text(HINT + "pod_loader.material", "Identical wafers: 25 make a full lot",
                    "Wafers identiques : 25 font un lot complet"),
            new Text(HINT + "pod_loader.output", "Full pod, ready for the hoist",
                    "Boîte pleine, prête pour le chariot"),
            new Text(HINT + "photo_cell.input", "Lot waiting for its next layer", "Lot qui attend sa prochaine couche"),
            new Text(HINT + "photo_cell.optics",
                    "A lithography machine: contact aligner, stepper or scanner. It sets the finesse.",
                    "Une machine de lithographie : aligneur, photorépéteur ou scanner. Elle donne la finesse."),
            new Text(HINT + "photo_cell.library", "Masks. They are kept.", "Masques. Ils sont gardés."),
            new Text(HINT + "photo_cell.material", "Photoresist: one for four wafers",
                    "Résine : une pour quatre wafers"),
            new Text(HINT + "photo_cell.output", "Exposed lot, for a process cell",
                    "Lot insolé, pour un îlot de procédés"),
            new Text(HINT + "process_cell.input", "Exposed lot", "Lot insolé"),
            new Text(HINT + "process_cell.material", "Process gas, N and P dopants, copper wire: one for four wafers",
                    "Gaz, dopants N et P, fil de cuivre : un pour quatre wafers"),
            new Text(HINT + "process_cell.output", "Lot with one more layer", "Lot avec une couche de plus"),
            new Text(HINT + "wafer_prober.input", "Finished lot", "Lot terminé"),
            new Text(HINT + "wafer_prober.library", "Plans of the chips. They are kept.",
                    "Plans des puces. Ils sont gardés."),
            new Text(HINT + "wafer_prober.material", "DIP or QFP packages: the first ones that fit are used",
                    "Boîtiers DIP ou QFP : les premiers qui conviennent servent"),
            new Text(HINT + "wafer_prober.output", "Empty pod, back to the loader", "Boîte vide, à rendre au chargeur"),
            new Text(HINT + "wafer_prober.chips", "Good chips", "Puces bonnes"),
            new Text(HINT + "wafer_prober.scrap", "Silicon scrap", "Chutes de silicium"),

            new Text(STATION + "count.wafers", "Wafers ordered: %s · started: %s · done: %s",
                    "Wafers demandés : %s · lancés : %s · finis : %s"),
            new Text(STATION + "steps.wafers", "Step of 1 lot of 25; Shift: 10, Ctrl: 100",
                    "Pas de 1 lot de 25 ; Maj : 10, Ctrl : 100"),
            new Text(STATION + "interrupted.wafers", "Stopped before the end. Starting it again makes a new count.",
                    "Arrêtée avant la fin. La relancer recommence le compte."),

            new Text(DOCK + "stops", "Ports and chests under the rail: %s", "Ports et coffres sous le rail : %s"),
            new Text(DOCK + "lots", "Lots being made: %s (limit: %s)", "Lots en cours : %s (limite : %s)"),
            new Text(DOCK + "lots.no_loop", "Lots being made: %s", "Lots en cours : %s"),
            new Text(DOCK + "status.no_rail", "No rail in front of the dock", "Pas de rail devant la station"),
            new Text(DOCK + "status.no_stop",
                    "No pod machine or chest 2 to 6 blocks under the rail",
                    "Ni machine à lots ni coffre, 2 à 6 blocs sous le rail"),
            new Text(DOCK + "status.shared_rail", "Another dock is on this rail: one hoist per rail",
                    "Une autre station est sur ce rail : un seul chariot par rail"),
            new Text(DOCK + "status.waiting", "Nothing to carry", "Rien à transporter"),
            new Text(DOCK + "status.ready", "A pod can be carried", "Une boîte peut être transportée"),
            new Text(DOCK + "status.working", "Carrying", "En marche"),
            new Text(DOCK + "status.blocked", "No room for its pod: put a chest under the rail",
                    "Plus de place pour sa boîte : posez un coffre sous le rail"),
            new Text(DOCK + "status.no_power", "Not enough power: needs 24 V, 120 W",
                    "Pas assez de courant : il faut 24 V, 120 W"),

            new Text(RECIPE + "pod_loader", "25 wafers in 5 s.", "25 wafers en 5 s."),
            new Text(RECIPE + "photo_cell", "25 wafers in 25 s. The machine and the masks are kept.",
                    "25 wafers en 25 s. La machine et les masques sont gardés."),
            new Text(RECIPE + "process_cell", "25 wafers in 25 s, for one layer.",
                    "25 wafers en 25 s, pour une couche."),
            new Text(RECIPE + "wafer_prober", "One wafer at a time. The plan is kept, the empty pod comes back.",
                    "Un wafer à la fois. Le plan est gardé, la boîte vide ressort."),
            new Text("guide.siliciumcraft.lots",
                    "A pod carries up to 25 identical wafers. At each layer, the lot goes through the lithography "
                            + "cell, then the process cell. A hoist on a ceiling rail can carry the pods.",
                    "Une boîte porte jusqu'à 25 wafers identiques. À chaque couche, le lot passe par la cellule de "
                            + "lithographie, puis par l'îlot de procédés. Un chariot sur un rail de plafond peut "
                            + "porter les boîtes."));

    private LotTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
