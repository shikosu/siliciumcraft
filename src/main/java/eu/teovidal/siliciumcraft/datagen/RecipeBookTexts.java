package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

import eu.teovidal.siliciumcraft.fabrication.MachineRecipes;
import eu.teovidal.siliciumcraft.recipe.ItemGuide;

/** Textes du livre de recettes (JEI) : précisions des recettes de machine, et pages d'explication. */
final class RecipeBookTexts {

    record Text(String key, String english, String french) {
    }

    static final List<Text> ALL = List.of(
            // Clés écrites ici : le paquetage client.jei ne doit être chargé que par JEI.
            new Text("recipe.siliciumcraft.supply", "%s · %s V · %s W", "%s · %s V · %s W"),
            new Text("recipe.siliciumcraft.kept", "Not consumed", "Non consommé"),
            new Text(MachineRecipes.LAYER_KEY, "Layer %s of %s: %s", "Couche %s sur %s : %s"),
            new Text(MachineRecipes.YIELD_KEY, "At most: yield depends on clean air and defects.",
                    "Au plus : le rendement dépend de l'air et des défauts."),
            new Text(MachineRecipes.BOARD_PARTS_KEY, "Every part listed by the design.",
                    "Toutes les pièces demandées par le plan."),
            new Text(MachineRecipes.LOGIC_CHIP_KEY, "One package per chip. Count depends on design size.",
                    "Un boîtier par puce. Nombre selon la taille du plan."),
            guide("schematic_plan",
                    "Hold it and use an Electronics Workbench to draw a circuit. Use it on a Test Bench to have a "
                            + "gate recognised. To make the board, place it in the Etching and Soldering Stations: "
                            + "it is not consumed.",
                    "Tenez-le et cliquez sur l'établi électronique pour dessiner un circuit, ou sur le banc de "
                            + "test pour faire reconnaître une porte. Pour fabriquer la carte, posez-le dans la "
                            + "station de gravure puis dans la station de soudure : il n'est pas consommé."),
            guide("invention_sheet",
                    "Draw a gate with transistors, then use the schematic on a Test Bench. If the gate works, you "
                            + "get its sheet, with the delay and power that were measured, and the gate becomes "
                            + "available in the logic editor.",
                    "Dessinez une porte avec des transistors, puis présentez le plan au banc de test. Si la porte "
                            + "marche, vous recevez sa fiche, avec le retard et la puissance mesurés, et elle "
                            + "devient disponible dans l'éditeur logique."),
            guide("logic_plan",
                    "Hold it and use a Logic Workbench to draw a circuit with the gates you invented. The design "
                            + "can become a circuit board or a silicon chip: the machines do not consume it.",
                    "Tenez-le et cliquez sur l'établi logique pour dessiner un circuit avec les portes que vous "
                            + "avez inventées. Ce plan peut devenir une carte ou une puce de silicium : les "
                            + "machines ne le consomment pas."),
            guide("macro_plan",
                    "Hold a blank plan and use a Logic Workbench: each click moves on to the next chip that your "
                            + "inventions allow. RAM: a CMOS latch or flip-flop. ROM: a CMOS NAND or NOR. Processor: "
                            + "CMOS NAND, XOR and D flip-flop. Regulator, op-amps and OTA: a gate made of "
                            + "bipolar transistors.",
                    "Tenez un plan vierge et cliquez sur l'établi logique : chaque clic passe à la puce suivante "
                            + "que vos inventions permettent. RAM : un verrou ou une bascule CMOS. ROM : une NAND ou "
                            + "une NOR CMOS. Processeur : NAND, XOR et bascule D CMOS. Régulateur, AOP et OTA : "
                            + "une porte à transistors bipolaires."),
            guide("program_tape",
                    "Hold it and use a Serial Terminal: write a program or import a file. A ROM Burner then copies "
                            + "it onto a ROM card, and keeps the tape.",
                    "Tenez-la et cliquez sur un terminal série : écrivez un programme ou importez un fichier. Le "
                            + "graveur de ROM le copie ensuite dans une carte ROM, et garde la bande."),
            guide("rack_module",
                    "In the crafting grid: an assembled audio board, the invention sheet of the same schematic and "
                            + "an iron or aluminium faceplate. The sheet stays in the grid.",
                    "Dans la grille de fabrication : une carte audio assemblée, la fiche d'invention du même schéma "
                            + "et une façade (lingot de fer ou d'aluminium). La fiche reste dans la grille."),
            guide("audio",
                    "Put modules in the rack and patch them on its front. Power the rack from the grid. Right-click "
                            + "the rack, then a speaker block or a keyboard, with the audio cable: 16 blocks at most, "
                            + "4 speakers and 1 keyboard per rack. Play on the keyboard or with the rack controls.",
                    "Posez des modules dans le rack et reliez-les sur sa façade. Alimentez le rack par le réseau. "
                            + "Avec le câble audio, clic droit sur le rack puis sur un bloc haut-parleur ou un clavier : "
                            + "16 blocs au plus, 4 haut-parleurs et 1 clavier par rack. Jouez au clavier ou avec les "
                            + "commandes du rack."),
            guide("cards",
                    "Mount the chips in the crafting grid, one per slot: one processor, or four identical RAM or ROM "
                            + "chips. A mounted card placed alone in the grid gives its chips back; a ROM card then "
                            + "loses its program.",
                    "Montez les puces dans la grille de fabrication, une par case : un processeur, ou quatre puces "
                            + "RAM ou ROM identiques. Une carte montée, placée seule dans la grille, rend ses puces ; "
                            + "une carte ROM y perd son programme."),
            guide("wafer",
                    "Each layer takes one exposure, then one pass in the Process Station: %s layers at tier T1, %s "
                            + "at T2, %s at T3. The finished wafer goes to the Chip Tester. Dust ruins chips: work "
                            + "in a clean room.",
                    "Chaque couche demande une insolation, puis un passage dans la station de procédé : %s couches "
                            + "en T1, %s en T2, %s en T3. Le wafer fini va au testeur de puces. La poussière gâche "
                            + "les puces : travaillez en salle blanche."));

    private RecipeBookTexts() {
        // Classe utilitaire : pas d'instance.
    }

    private static Text guide(String name, String english, String french) {
        return new Text(ItemGuide.PREFIX + name, english, french);
    }
}
