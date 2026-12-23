package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModItems;

/** Du plan à la carte en service : la chaîne que tout le reste réutilise. */
final class BoardQuests {

    private BoardQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("boards", Chapter.Group.ERAS, ModItems.PCB,
                new Words("0. First Board", "0. La première carte"),
                new Words("From a drawing to a working board", "Du dessin à la carte en service"),
                List.of(
                Quest.at(0, 0, "workbench", ModItems.ELECTRONIC_WORKBENCH)
                        .title("Electronics Workbench", "L'établi électronique")
                        .after("power.lamp").own(ModItems.RESISTOR, 2).own(ModItems.ELECTRONIC_WORKBENCH)
                        .text("""
                        This is where you draw circuits. The simulator runs while you draw: you see voltages and
                        currents at once.

                        Drawing is free and burns nothing. Try things.
                        """, """
                        C'est ici que l'on dessine les circuits. Le simulateur tourne pendant que vous dessinez : les
                        tensions et les courants se lisent tout de suite.

                        Dessiner est gratuit et ne brûle rien. Essayez.
                        """),
                Quest.at(2, 0, "plan", ModItems.SCHEMATIC_PLAN)
                        .title("A First Circuit: the Divider", "Premier circuit : le diviseur")
                        .after("workbench").own(ModItems.SCHEMATIC_PLAN)
                        .text("""
                        Hold a schematic and click the workbench. Place an input A, a 1 kΩ resistor, an output Y, a
                        2 kΩ resistor and a ground, one after the other on the same line.

                        Y gets two thirds of A: 3.3 V for 5 V. With redstone, a signal of 15 comes in and 10 comes
                        out.

                        + Give each pin its side of the board with the Pins button, then save. Machines never use up
                        a plan.
                        """, """
                        Tenez un plan électronique et cliquez sur l'établi. Posez une entrée A, une résistance de
                        1 kΩ, une sortie Y, une résistance de 2 kΩ et une masse, l'une après l'autre sur la même
                        ligne.

                        Y reçoit les deux tiers de A : 3,3 V pour 5 V. Avec la redstone, un signal de 15 entre et il
                        en ressort 10.

                        + Donnez à chaque broche sa face avec le bouton Broches, puis enregistrez. Les machines ne
                        consomment jamais un plan.
                        """),
                Quest.at(4, 0, "press", ModItems.LAMINATING_PRESS).title("1. Press", "1. Presser")
                        .after("workbench", "power.generator").own(ModItems.LAMINATE).own(ModItems.LAMINATING_PRESS)
                        .own(ModItems.COPPER_CLAD).socket(MachineKind.LAMINATING_PRESS)
                        .text("""
                        Paper and glass make a laminate. The press sticks a copper sheet on it: a laminate and a
                        copper ingot give a copper-clad board.

                        ! The four machines of this chain all want 24 V. Under 12 V they would crawl.
                        """, """
                        Du papier et du verre font un stratifié. La presse y colle une feuille de cuivre : un
                        stratifié et un lingot de cuivre donnent une plaque cuivrée.

                        ! Les quatre machines de cette chaîne veulent du 24 V. Sous 12 V, elles se traîneraient.
                        """),
                Quest.at(6, 0, "etch", ModItems.ETCHING_STATION).title("2. Etch", "2. Graver")
                        .after("press", "plan").own(ModItems.ETCHING_STATION).own(ModItems.ETCHED_BOARD)
                        .socket(MachineKind.ETCHING_STATION)
                        .text("""
                        The bath dissolves the copper, except where your plan has a track. Put in the copper-clad
                        board and your plan.

                        ! The board now belongs to this plan. If you change the circuit, etch another one.
                        """, """
                        Le bain dissout le cuivre, sauf là où votre plan a une piste. Mettez-y la plaque cuivrée et
                        votre plan.

                        ! La plaque est maintenant liée à ce plan. Si vous changez le circuit, gravez-en une autre.
                        """),
                Quest.at(8, 0, "drill", ModItems.CNC_DRILL).title("3. Drill", "3. Percer")
                        .after("etch").own(ModItems.CNC_DRILL).own(ModItems.DRILLED_BOARD)
                        .socket(MachineKind.CNC_DRILL)
                        .text("""
                        The drill makes the holes for the component legs. It only needs the etched board.

                        Its recipe takes a diamond: the only one of this chapter.
                        """, """
                        La perceuse fait les trous pour les pattes des composants. La plaque gravée lui suffit.

                        Sa recette demande un diamant : le seul de ce chapitre.
                        """),
                Quest.at(10, 0, "solder", ModItems.SOLDERING_STATION).title("4. Solder", "4. Souder")
                        .after("drill").own(ModItems.SOLDERING_STATION).own(ModItems.PCB)
                        .socket(MachineKind.SOLDERING_STATION)
                        .text("""
                        Put in the drilled board, its plan, then every component of the circuit. For the divider: two
                        resistors.

                        The screen names whatever is missing.
                        """, """
                        Mettez la plaque percée, son plan, puis tous les composants du circuit. Pour le diviseur :
                        deux résistances.

                        L'écran nomme ce qui manque.
                        """),
                Quest.at(12, 0, "running", ModItems.PCB).milestone().title("In Service", "En service")
                        .after("solder").achieve("board_running")
                        .text("""
                        Place the board and bring 5 to 24 V to its back. The board makes its own 5 V.

                        Put a lever or a redstone block on the side of the input: the output drives redstone on the
                        other side. Click the board to read its state.

                        > This is the whole loop of the mod: draw, build, place. What changes now is what you put on
                        the board.
                        """, """
                        Posez la carte et amenez de 5 à 24 V à l'arrière. Elle en tire elle-même ses 5 V.

                        Mettez un levier ou un bloc de redstone du côté de l'entrée : la sortie commande la redstone
                        de l'autre côté. Cliquez sur la carte pour lire son état.

                        > Voilà toute la boucle du mod : dessiner, fabriquer, poser. Ce qui change maintenant, c'est
                        ce que vous mettez sur la carte.
                        """).linkTo("transistors.arc").linkTo("relays.winder"),
                Quest.at(12, 2, "signal", ModItems.SIGNAL_CABLE)
                        .title("Link Two Boards", "Relier deux cartes")
                        .after("running").own(ModItems.SIGNAL_CABLE, 4)
                        .text("""
                        A signal cable carries one bit from the output of a board to the input of another. Two boards
                        side by side need none: their facing pins touch.

                        ! Two outputs that disagree on the same wire give X, and the boards smoke.
                        """, """
                        Un câble de signal porte un bit de la sortie d'une carte à l'entrée d'une autre. Deux cartes
                        côte à côte s'en passent : leurs broches en vis-à-vis se touchent.

                        ! Deux sorties en désaccord sur un même fil donnent X, et les cartes fument.
                        """)));
    }
}
