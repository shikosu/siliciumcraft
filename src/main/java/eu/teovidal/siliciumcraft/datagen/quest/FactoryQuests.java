package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import eu.teovidal.siliciumcraft.block.industry.HoistDockBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.RoboticArmBlockEntity;
import eu.teovidal.siliciumcraft.block.industry.SupervisionStationBlockEntity;
import eu.teovidal.siliciumcraft.registry.ModItems;

/** L'usine : transporter, assembler, commander, puis fabriquer les puces par lots. */
final class FactoryQuests {

    private FactoryQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("factory", Chapter.Group.SERIES, ModItems.ROBOTIC_ARM,
                new Words("The Factory", "L'usine"),
                new Words("Boards, components and chips by the batch", "Cartes, composants et puces à la chaîne"),
                List.of(
                Quest.at(0, 0, "conveyor", ModItems.CONVEYOR).title("Conveyors", "Les convoyeurs")
                        .after("transistors.npn").own(ModItems.CONVEYOR, 8)
                        .text("""
                        A line empties the chest or the machine behind it and fills the one in front. If the way out
                        is full, items queue: nothing falls, nothing is lost.

                        Your workshop machines work with it as they are.
                        """, """
                        Une ligne vide le coffre ou la machine placé derrière elle, et remplit celui de devant. Si la
                        sortie est pleine, les objets font la queue : rien ne tombe, rien ne se perd.

                        Les machines de votre atelier s'en accommodent telles quelles.
                        """),
                Quest.at(2, 0, "motor", ModItems.CONVEYOR_MOTOR).title("Conveyor Motor", "Le moteur")
                        .after("conveyor", "relays.inductor").own(ModItems.CONVEYOR_MOTOR)
                        .text("""
                        One motor against the belt drives the whole line, up to 32 segments. In 24 V, it takes 10 W,
                        plus 2 W per segment.

                        It runs all the time, unless you put a signal cable on it: it then obeys your circuit.
                        """, """
                        Un seul moteur contre la bande entraîne toute la ligne, jusqu'à 32 segments. En 24 V, il
                        prend 10 W, plus 2 W par segment.

                        Il tourne tout le temps, sauf si vous lui posez un câble de signal : il obéit alors à votre
                        circuit.
                        """),
                Quest.at(4, 0, "arm", ModItems.ROBOTIC_ARM).title("Robotic Arm", "Le bras robotisé")
                        .after("motor", "boards.signal").own(ModItems.ROBOTIC_ARM).own(ModItems.TEACH_PENDANT)
                        .socket(RoboticArmBlockEntity.NOMINAL_V, RoboticArmBlockEntity.NOMINAL_W,
                                "Socket at the back", "Prise à l'arrière")
                        .text("""
                        It moves items between chests, belts and machines, up to 3 blocks away. Teach it with the
                        pendant: click the arm, where to take, where to put.

                        On Manual, the Cycle button makes one move. On Remote, a signal cable or a supervision
                        station commands it.
                        """, """
                        Il déplace des objets entre coffres, bandes et machines, à 3 blocs au plus. Apprenez-lui le
                        geste avec le boîtier : cliquez sur le bras, la prise, puis la dépose.

                        En Manuel, le bouton Cycle fait un mouvement. À Distance, un câble de signal ou un poste de
                        supervision le commande.
                        """),
                Quest.at(2, 2, "sensor", ModItems.OPTICAL_SENSOR).title("Optical Sensor", "Le capteur optique")
                        .after("conveyor", "transistors.led", "boards.signal").own(ModItems.OPTICAL_SENSOR)
                        .text("""
                        It watches one piece of belt and gives 1 while an item is there. It needs no power.

                        One of your boards can then count items, stop the belt, or start a machine at the right time.
                        """, """
                        Il surveille un morceau de bande et donne 1 tant qu'un objet est là. Il se passe de courant.

                        Une de vos cartes peut alors compter les objets, arrêter la bande, ou lancer une machine au
                        bon moment.
                        """),
                Quest.at(0, 2, "sorter", ModItems.CONVEYOR_SORTER).detour().title("Sorting", "Trier")
                        .after("conveyor", "relays.relay", "boards.signal").own(ModItems.CONVEYOR_SORTER)
                        .text("""
                        A belt with three ways out. Click the edge of a way out with an item: only that item goes
                        there. The rest takes a way with no filter.
                        """, """
                        Une bande à trois sorties. Cliquez sur le bord d'une sortie avec un objet : elle ne prend
                        plus que celui-là. Le reste part vers une sortie sans filtre.
                        """),
                Quest.at(6.5, -2, "panels", ModItems.DRILLED_PANEL).title("Panels", "Des panneaux")
                        .after("conveyor", "boards.drill").own(ModItems.LAMINATE_PANEL)
                        .own(ModItems.COPPER_CLAD_PANEL).own(ModItems.DRILLED_PANEL)
                        .text("""
                        A panel carries several identical boards: 8 for a small circuit, 4, 2 or 1 for larger ones.
                        It is pressed, etched and drilled in the workshop, in the time of a single board.

                        This is where the gain is: same work, eight boards.
                        """, """
                        Un panneau porte plusieurs cartes identiques : 8 pour un petit circuit, 4, 2 ou 1 pour les
                        plus grands. Il se presse, se grave et se perce à l'atelier, dans le temps d'une seule carte.

                        Tout le gain est là : le même travail, huit cartes.
                        """),
                Quest.at(6.5, 0, "printer", ModItems.SCREEN_PRINTER).title("1. Solder Paste", "1. La pâte à braser")
                        .after("motor", "panels").own(ModItems.STENCIL).own(ModItems.SOLDER_PASTE, 8)
                        .own(ModItems.SCREEN_PRINTER).socket(AssemblyKind.SCREEN_PRINTER)
                        .text("""
                        It spreads paste through a stencil, exactly where the components will sit. To get the
                        stencil, put an iron ingot and your plan in the etching station.

                        Seen from the front, panels go from left to right, and two machines side by side pass them
                        along.
                        """, """
                        Il étale de la pâte à travers un pochoir, juste là où iront les composants. Pour avoir le
                        pochoir, mettez un lingot de fer et votre plan dans la station de gravure.

                        Vu de face, les panneaux vont de gauche à droite, et deux machines voisines se les passent.
                        """),
                Quest.at(8.5, -2, "reels", ModItems.COMPONENT_REEL)
                        .title("Components on Reels", "Des composants en bobine")
                        .after("motor").own(ModItems.REEL_WINDER).own(ModItems.EMPTY_REEL)
                        .own(ModItems.COMPONENT_REEL).socket(MachineKind.REEL_WINDER)
                        .text("""
                        A placing machine cannot pick from a heap. The reel winder puts loose components on a tape,
                        256 per reel, one kind at a time.
                        """, """
                        Une placeuse ne sait pas piocher dans un tas. L'embobineuse range les composants en vrac sur
                        une bande, 256 par bobine, une seule sorte à la fois.
                        """),
                Quest.at(8.5, 0, "placer", ModItems.PICK_AND_PLACE).title("2. Place", "2. Placer")
                        .after("printer", "reels", "arm", "chips.chip").own(ModItems.PICK_AND_PLACE)
                        .socket(AssemblyKind.PICK_AND_PLACE)
                        .text("""
                        It places 40 components a second on the paste. Give it the plan and one reel per kind of
                        component.

                        This is the first machine that needs one of your chips.
                        """, """
                        Elle pose 40 composants par seconde sur la pâte. Donnez-lui le plan et une bobine par sorte
                        de composant.

                        C'est la première machine qui demande une de vos puces.
                        """),
                Quest.at(10.5, 0, "oven", ModItems.REFLOW_OVEN).title("3. Melt", "3. Fondre")
                        .after("placer", "power.power_cable").own(ModItems.REFLOW_OVEN).socket(AssemblyKind.REFLOW_OVEN)
                        .text("""
                        The paste melts and everything is soldered at once. It heats up first, for about a minute.

                        ! It wants 48 V: give it its own line. In 24 V, it never gets hot enough. Panels then wait,
                        and nothing is spoiled.
                        """, """
                        La pâte fond, et tout est soudé d'un coup. Le four chauffe d'abord, pendant une minute
                        environ.

                        ! Il veut du 48 V : donnez-lui sa propre ligne. En 24 V, il n'est jamais assez chaud. Les
                        panneaux attendent alors, et rien n'est perdu.
                        """),
                Quest.at(12.5, 0, "depaneler", ModItems.DEPANELER).milestone().title("4. Cut Apart", "4. Séparer")
                        .after("oven").own(ModItems.DEPANELER).socket(AssemblyKind.DEPANELER)
                        .text("""
                        It saws the panel along its grooves: the finished boards come out.

                        Put the four machines side by side, all on Manual. Turn on the oven, wait until it is hot,
                        then press Cycle on the other three: your first assembly line is running.
                        """, """
                        Elle scie le panneau le long de ses rainures : les cartes finies sortent.

                        Collez les quatre machines l'une à l'autre, toutes en Manuel. Allumez le four, attendez
                        qu'il soit chaud, puis appuyez sur le bouton Cycle des trois autres : votre première ligne de
                        montage tourne.
                        """),
                Quest.at(15, 0, "supervision", ModItems.SUPERVISION_STATION).milestone()
                        .title("Order Boards", "Commander des cartes")
                        .after("depaneler").own(ModItems.TERMINAL).own(ModItems.NETWORK_CABLE, 8)
                        .own(ModItems.SUPERVISION_STATION)
                        .socket(SupervisionStationBlockEntity.NOMINAL_V, SupervisionStationBlockEntity.NOMINAL_W,
                                "Socket at the back", "Prise à l'arrière")
                        .text("""
                        Run network cable under the machines and the arms, up to the station, and set them all to
                        Remote. Put in your plans, choose how many boards, and start.

                        The screen shows the state of each machine and what it lacks. Once the order is done, the
                        line stops by itself.
                        """, """
                        Passez du câble réseau sous les machines et les bras jusqu'au poste, et mettez-les tous sur
                        Distance. Posez vos plans, choisissez le nombre de cartes, et lancez.

                        L'écran montre l'état de chaque machine et ce qui lui manque. Une fois la commande finie, la
                        ligne s'arrête seule.
                        """),
                Quest.at(17.5, -1.5, "inserter", ModItems.INSERTER).detour()
                        .title("Parts with Legs", "Les composants à pattes")
                        .after("supervision").own(ModItems.INSERTER).socket(AssemblyKind.INSERTER)
                        .text("""
                        Relays, transformers, tubes and DIP chips have legs. This machine threads them through the
                        holes, after the oven.

                        A panel with no such part goes through untouched: one line makes every kind of board.
                        """, """
                        Relais, transformateurs, tubes et puces DIP ont des pattes. Cette machine les enfile dans les
                        trous, après le four.

                        Un panneau sans pièce de ce genre passe sans être touché : une seule ligne fait toutes les
                        cartes.
                        """),
                Quest.at(19.5, -1.5, "wave", ModItems.WAVE_SOLDERER).detour()
                        .title("The Solder Wave", "La vague de soudure")
                        .after("inserter", "power.power_cable").own(ModItems.WAVE_SOLDERER).own(ModItems.SOLDER_BAR, 16)
                        .socket(AssemblyKind.WAVE_SOLDERER)
                        .text("""
                        A pump raises a wave of molten solder that licks the underside of the panel. One solder bar
                        per panel.

                        Like the oven, it wants 48 V, and a good minute to warm up. Place it between the inserter and
                        the depaneler.
                        """, """
                        Une pompe soulève une vague de soudure fondue, qui lèche le dessous du panneau. Il faut une
                        barre de soudure par panneau.

                        Comme le four, elle veut du 48 V et une bonne minute de chauffe. Placez-la entre l'inséreuse
                        et la dépaneleuse.
                        """),
                Quest.at(17.5, 0, "etching_line", ModItems.ETCHING_LINE).detour()
                        .title("Etch without Stopping", "Graver sans s'arrêter")
                        .after("supervision", "boards.etch").own(ModItems.ETCHING_LINE)
                        .socket(AssemblyKind.ETCHING_LINE)
                        .text("""
                        A laser draws your plan, the bath dissolves the copper, water rinses. Three panels follow one
                        another inside, and one comes out every 4 seconds.
                        """, """
                        Un laser dessine votre plan, le bain dissout le cuivre, l'eau rince. Trois panneaux s'y
                        suivent, et il en sort un toutes les 4 secondes.
                        """),
                Quest.at(19.5, 0, "spindle", ModItems.SPINDLE_DRILL).detour()
                        .title("Four Panels at Once", "Quatre panneaux d'un coup")
                        .after("etching_line", "boards.drill").own(ModItems.SPINDLE_DRILL)
                        .socket(AssemblyKind.SPINDLE_DRILL)
                        .text("""
                        It drills a stack of up to four identical panels in 10 seconds, the time of one.

                        Placed right after the etching line, and before the paste printer, it completes a line that
                        goes from copper to finished boards.
                        """, """
                        Elle perce jusqu'à quatre panneaux identiques empilés en 10 secondes, le temps d'un seul.

                        Collée à la ligne de gravure, et juste avant le sérigraphe, elle complète une ligne qui va du
                        cuivre à la carte finie.
                        """),
                Quest.at(17.5, 1.5, "passives", ModItems.PASSIVES_LINE).detour()
                        .title("Resistors by the Reel", "Des résistances à la bobine")
                        .after("supervision").own(ModItems.PASSIVES_LINE).socket(AssemblyKind.PASSIVES_LINE)
                        .text("""
                        Put in one component as a model: the line never uses it up. Add raw materials and an empty
                        reel, and it makes 256 copies at once.

                        With a signal cable, it keeps one full reel ahead for each model. With a supervision station,
                        it only makes what your orders need.
                        """, """
                        Posez un composant comme modèle : la ligne ne le consomme jamais. Ajoutez des matières et une
                        bobine vide : elle en fait 256 copies d'un coup.

                        Avec un câble de signal, elle garde une bobine pleine d'avance pour chaque modèle. Avec un
                        poste de supervision, elle ne fait que ce que demandent vos commandes.
                        """),
                Quest.at(19.5, 1.5, "discretes", ModItems.DISCRETES_LINE).detour()
                        .title("Transistors by the Reel", "Des transistors à la bobine")
                        .after("passives", "chips.saw").own(ModItems.DISCRETES_LINE).socket(AssemblyKind.DISCRETES_LINE)
                        .text("""
                        One blank wafer is enough for 256 diodes, LEDs or transistors.

                        With this line, all that a placing machine uses is made by the batch.
                        """, """
                        Une tranche vierge suffit pour 256 diodes, DEL ou transistors.

                        Avec cette ligne, tout ce que pose une placeuse se fabrique en série.
                        """),
                Quest.at(4, 5, "pods", ModItems.WAFER_POD).title("Chips by the Lot", "Des puces par lots")
                        .after("arm", "sensor", "chips.chip").own(ModItems.POD_LOADER).own(ModItems.WAFER_POD, 2)
                        .socket(AssemblyKind.POD_LOADER)
                        .text("""
                        In a real fab, wafers never travel alone: they go 25 at a time in a sealed pod.

                        A layer is processed as fast for 25 wafers as for one. And the pod keeps the dust out: a lot
                        gains one ISO class over the room.
                        """, """
                        Dans une vraie usine, les wafers ne voyagent jamais seuls : ils vont par 25, dans une boîte
                        fermée.

                        L'îlot de procédés traite 25 wafers aussi vite qu'un seul. Et la boîte arrête la poussière :
                        un lot gagne une classe ISO sur celle de la pièce.
                        """),
                Quest.at(6.5, 5, "photo", ModItems.PHOTO_CELL).title("Expose a Whole Lot", "Insoler un lot entier")
                        .after("pods", "chips.clean_room").own(ModItems.PHOTO_CELL).socket(AssemblyKind.PHOTO_CELL)
                        .text("""
                        Put one of your lithography machines in it: it sets how fine the lines are. Add up to four
                        mask sets, and photoresist: one for four wafers.
                        """, """
                        Mettez-y une de vos machines de lithographie : c'est elle qui donne la finesse. Ajoutez
                        jusqu'à quatre jeux de masques, et de la résine : une pour quatre wafers.
                        """),
                Quest.at(8.5, 5, "process", ModItems.PROCESS_CELL).title("Process a Whole Lot", "Traiter un lot entier")
                        .after("photo", "chips.layers", "power.power_cable").own(ModItems.PROCESS_CELL)
                        .socket(AssemblyKind.PROCESS_CELL)
                        .text("""
                        It etches, dopes or coats the exposed lot, and that is one layer done. Keep its four
                        materials in stock: gas, both dopants, copper wire.

                        The lot then goes back to lithography for the next layer, until the last one.
                        """, """
                        Il grave, dope ou métallise le lot insolé, et voilà une couche de faite. Gardez-y les quatre
                        matières : gaz, les deux dopants, fil de cuivre.

                        Le lot retourne ensuite à la lithographie pour la couche suivante, jusqu'à la dernière.
                        """),
                Quest.at(10.5, 5, "prober", ModItems.WAFER_PROBER).title("Sort a Whole Lot", "Trier un lot entier")
                        .after("process").own(ModItems.WAFER_PROBER).socket(AssemblyKind.WAFER_PROBER)
                        .text("""
                        It tries every chip of the lot, cuts the wafers and packages the good ones. Give it the
                        designs of your chips, which it keeps, and packages.
                        """, """
                        Il essaie chaque puce du lot, découpe les wafers et met les bonnes en boîtier. Donnez-lui les
                        plans de vos puces, qu'il garde, et des boîtiers.
                        """),
                Quest.at(13, 5, "hoist", ModItems.HOIST_DOCK).milestone()
                        .title("The Ceiling Hoist", "Le chariot de plafond")
                        .after("prober").own(ModItems.CEILING_RAIL, 16).own(ModItems.HOIST_DOCK)
                        .socket(HoistDockBlockEntity.NOMINAL_V, HoistDockBlockEntity.NOMINAL_W,
                                "Socket at the back", "Prise à l'arrière")
                        .text("""
                        Hang a rail 2 to 6 blocks above the machines, over their ports, with the dock at one end. The
                        hoist finds its own way and carries the most urgent pod first.

                        In a supervision station, a mask set is an order for chips, counted in wafers.

                        > From quartz to boards, your factory now makes everything.
                        """, """
                        Suspendez un rail 2 à 6 blocs au-dessus des machines, sur leurs ports, avec la station au
                        bout. Le chariot trouve seul son chemin et porte d'abord la boîte la plus urgente.

                        Dans un poste de supervision, un jeu de masques est une commande de puces, comptée en wafers.

                        > Du quartz à la carte, votre usine sait maintenant tout faire.
                        """)));
    }
}
