package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.Items;

/** La carte d'ensemble : d'où l'on part, où l'on va, et par quel chemin. */
final class StartQuests {

    private StartQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("start", Chapter.Group.NONE, Items.FILLED_MAP,
                new Words("Your Path", "Votre chemin"),
                new Words("From a lit lamp to your own processor", "D'une lampe allumée à votre propre processeur"),
                List.of(
                Quest.at(0, 0, "welcome", ModItems.PCB).title("Welcome", "Bienvenue").read()
                        .text("""
                        In SiliciumCraft you follow the road electronics took: from a lamp at the end of a wire to a
                        computer whose processor you drew yourself.

                        Nothing is handed to you. You draw your circuits, you try them, then you build them.

                        This page is your map. Follow the arrows: each step says what it brings and where it leads.
                        The chapters, behind the arrow on the left, give the details, item by item.

                        A gear is a key moment. A diamond is a detour: useful, never required.

                        + Quests block nothing. They complete by themselves, even when done early. Only pages to
                        read need a click on their tick: start with this one.
                        """, """
                        Dans SiliciumCraft, vous refaites le chemin de l'électronique : d'une lampe au bout d'un fil
                        à un ordinateur dont vous avez dessiné le processeur.

                        Rien n'est donné d'avance. Vous dessinez vos circuits, vous les essayez, puis vous les
                        fabriquez.

                        Cette page est votre carte. Suivez les flèches : chaque étape dit ce qu'elle apporte et où
                        elle mène. Les chapitres, derrière la flèche de gauche, donnent le détail, objet par objet.

                        Un engrenage est un moment clé. Un losange est un détour : utile, jamais obligatoire.

                        + Les quêtes ne bloquent rien. Elles se valident toutes seules, même faites en avance. Seules
                        les pages à lire demandent un clic sur leur coche : commencez par celle-ci.
                        """),
                Quest.at(2, 0, "help", Items.BOOK).title("Three Kinds of Help", "Trois aides à connaître")
                        .after("welcome").read()
                        .text("""
                        1. Animated tutorials. In your inventory, point at a block of the mod and hold <tutorial>.
                        In a machine window, the question mark opens the same tutorial.

                        2. Recipes. With JEI installed, click an item to see how to make it, machines included.

                        3. The multimeter. Click a cable or a machine with it: it reads voltage, current and power.
                        It is the first thing to try when something does not work.
                        """, """
                        1. Les tutoriels animés. Dans votre inventaire, pointez un bloc du mod et gardez <tutorial>
                        enfoncé. Dans la fenêtre d'une machine, le point d'interrogation ouvre le même tutoriel.

                        2. Les recettes. Avec JEI, cliquez sur un objet pour voir comment le fabriquer, machines
                        comprises.

                        3. Le multimètre. Cliquez avec sur un câble ou une machine : il lit la tension, le courant et
                        la puissance. C'est le premier réflexe quand quelque chose ne marche pas.
                        """),
                Quest.at(4.5, 0, "power", ModItems.LAMP).milestone()
                        .title("Era 0: Make Light", "Ère 0 : faire de la lumière")
                        .after("help").achieve("lamp").linkTo("power.materials")
                        .text("""
                        Your first goal: a crank, two cables and a lamp. It takes a little copper, iron and redstone.

                        You will meet voltage, current and power, and see why a voltage drops when you ask too much
                        of its source.

                        > Then a combustion generator will replace your arm, and power every machine that follows.
                        """, """
                        Votre premier but : une manivelle, deux câbles et une lampe. Il suffit d'un peu de cuivre, de
                        fer et de redstone.

                        Vous y rencontrerez la tension, le courant et la puissance, et vous verrez pourquoi une
                        tension baisse quand on demande trop à sa source.

                        > Un générateur à combustion remplacera ensuite votre bras, et alimentera toutes les machines
                        de la suite.
                        """),
                Quest.at(7, 0, "board", ModItems.SOLDERING_STATION).milestone()
                        .title("Your First Circuit Board", "Votre première carte électronique")
                        .after("power").achieve("board_running").linkTo("boards.workbench")
                        .text("""
                        Draw a circuit on the electronics workbench, turn it into a board with four machines, then
                        place it in the world: it really runs.

                        Everything else is made this way. Learn this chain well.

                        > From here, two roads: straight on to transistors, or relays first.
                        """, """
                        Dessinez un circuit sur l'établi électronique, faites-en une carte avec quatre machines, puis
                        posez-la dans le monde : elle fonctionne vraiment.

                        Tout le reste se fabrique de cette façon. Apprenez bien cette chaîne.

                        > De là, deux routes : tout droit vers les transistors, ou d'abord les relais.
                        """),
                Quest.at(9.5, 0, "relay", ModItems.RELAY).milestone().title("Era 1: Relays", "Ère 1 : les relais")
                        .after("board").achieve("relay_click").linkTo("relays.winder")
                        .text("""
                        A relay is a switch moved by a coil. It is slow and noisy, but it was enough to build the
                        first computers.

                        You can skip relays, but not the coil winder of this era: later on, the computer and the
                        factory need the inductors it makes.
                        """, """
                        Un relais est un interrupteur actionné par une bobine. Il est lent et bruyant, mais il a
                        suffi à construire les premiers ordinateurs.

                        Vous pouvez vous passer des relais, mais pas de la bobineuse de cette ère : plus tard,
                        l'ordinateur et l'usine auront besoin des inductances qu'elle fabrique.
                        """),
                Quest.at(11.5, 0, "tube", ModItems.TRIODE).detour()
                        .title("Era 2: Vacuum Tubes", "Ère 2 : les tubes à vide")
                        .after("relay").achieve("tubes_warm").linkTo("tubes.pump")
                        .text("""
                        In a vacuum, a hot wire lets electrons go. A grid placed on their way controls them: this is
                        the first amplifier.

                        Nothing later depends on tubes. Come for the glow, and to understand what transistors
                        replaced.
                        """, """
                        Dans le vide, un fil chaud laisse partir des électrons. Une grille placée sur leur chemin les
                        commande : c'est le premier amplificateur.

                        Rien, dans la suite, ne dépend des tubes. Venez pour leur lueur, et pour comprendre ce que
                        les transistors ont remplacé.
                        """),
                Quest.at(7, 3, "transistor", ModItems.NPN).milestone()
                        .title("Era 3: The Transistor", "Ère 3 : le transistor")
                        .after("board").achieve("transistor").linkTo("transistors.arc")
                        .text("""
                        Quartz becomes silicon, silicon becomes transistors. No moving part, no filament: a small
                        voltage controls a current.

                        This is the turning point of the mod. Machines for chips and for mass production all need
                        transistors.

                        > Next: make logic gates out of them.
                        """, """
                        Le quartz devient du silicium, et le silicium des transistors. Plus de pièce mobile, plus de
                        filament : une petite tension commande un courant.

                        C'est le tournant du mod. Les machines à puces et la production en série demandent toutes des
                        transistors.

                        > Ensuite : en faire des portes logiques.
                        """),
                Quest.at(4.5, 3, "gate", ModItems.INVENTION_SHEET).milestone()
                        .title("Invent a Logic Gate", "Inventer une porte logique")
                        .after("transistor").achieve("gate").linkTo("gates.bench")
                        .text("""
                        A gate exists for you only once you have wired it and the test bench has accepted it. It
                        keeps the delay and the power you measured, everywhere you use it.

                        Your gates open the second editor, the logic one, where you no longer draw transistors but
                        whole functions.
                        """, """
                        Une porte n'existe pour vous qu'une fois câblée par vos soins et acceptée par le banc de
                        test. Elle garde partout le retard et la puissance mesurés ce jour-là.

                        Vos portes ouvrent le second éditeur, celui de la logique, où l'on ne dessine plus des
                        transistors mais des fonctions entières.
                        """),
                Quest.at(2, 3, "chip", ModItems.CHIP).milestone()
                        .title("Era 4: Your First Chip", "Ère 4 : votre première puce")
                        .after("gate").achieve("chip").linkTo("chips.puller")
                        .text("""
                        A board of a thousand gates would fill a room. Engraved in silicon, it fits on a fingernail.

                        You pull a crystal, slice it, print your circuit on it layer after layer, then sort the good
                        chips from the bad ones.

                        > Then choose: a computer, a factory, or both.
                        """, """
                        Une carte de mille portes remplirait une pièce. Gravée dans le silicium, elle tient sur un
                        ongle.

                        Vous tirez un cristal, vous le tranchez, vous y imprimez votre circuit couche après couche,
                        puis vous triez les bonnes puces et les mauvaises.

                        > Ensuite, à vous de choisir : un ordinateur, une usine, ou les deux.
                        """),
                Quest.at(-0.5, 3, "factory", ModItems.SUPERVISION_STATION).detour()
                        .title("Build a Factory", "Bâtir une usine")
                        .after("chip").own(ModItems.SUPERVISION_STATION).linkTo("factory.conveyor")
                        .text("""
                        Conveyors, robotic arms and assembly machines make your boards, your components and your
                        chips by the batch. From a supervision station, you order boards and the line does the rest.

                        You can start on it as soon as you have transistors. Machines that place components need a
                        chip.
                        """, """
                        Convoyeurs, bras robotisés et machines d'assemblage fabriquent vos cartes, vos composants et
                        vos puces en série. Depuis un poste de supervision, vous commandez des cartes et la ligne
                        fait le reste.

                        On peut s'y mettre dès les premiers transistors. Les machines qui posent des composants
                        demandent une puce.
                        """),
                Quest.at(2, 6, "computer", ModItems.TERMINAL).milestone()
                        .title("Era 5: A Computer", "Ère 5 : un ordinateur")
                        .after("chip").achieve("computer").linkTo("computer.gates")
                        .text("""
                        A processor, memory, a terminal: put your chips on cards and your cards in a chassis, then
                        write a program and run it.

                        The mod gives you the plan of a RISC-V processor once you have invented the three gates it
                        is made of. It speaks the same language as real ones: programs compiled from C run on it.
                        """, """
                        Un processeur, des mémoires, un terminal : montez vos puces sur des cartes et vos cartes dans
                        un châssis, puis écrivez un programme et lancez-le.

                        Le mod vous donne le plan d'un processeur RISC-V dès que vous avez inventé les trois portes
                        qui le composent. Il parle la même langue que les vrais : un programme compilé depuis le C y
                        fonctionne.
                        """),
                Quest.at(-0.5, 5, "synth", ModItems.AUDIO_RACK).detour()
                        .title("On the Side: a Synthesizer", "À côté : un synthé")
                        .after("chip").achieve("synth_rack").linkTo("synth.sound")
                        .text("""
                        Electronics also makes music. Build your own sound modules, test them on the bench, put them
                        in a rack and patch cords between them.

                        Your gates can even play the notes. Nothing later needs this branch.
                        """, """
                        L'électronique fait aussi de la musique. Construisez vos modules de son, essayez-les au banc,
                        rangez-les dans un rack et tirez des cordons entre eux.

                        Vos portes peuvent même jouer les notes. Rien, dans la suite, ne demande cette branche.
                        """),
                Quest.at(9.5, 1.5, "challenges", ModItems.CHALLENGE_BENCH).detour()
                        .title("On the Side: Challenges", "À côté : les défis")
                        .after("board").achieve("challenge_passed").linkTo("challenges.bench")
                        .text("""
                        Sixteen briefs, from the voltage divider to the arithmetic unit of a processor. The bench tries
                        your circuit and measures it, then compares it with your record, a reference and the other
                        players.

                        The first ones ask for two components: you can start long before your first gate.
                        """, """
                        Seize énoncés, du pont diviseur à l'unité de calcul d'un processeur. Le banc essaie votre
                        circuit et le mesure, puis le compare à votre record, à une référence et aux autres joueurs.

                        Les premiers demandent deux composants : on peut s'y mettre bien avant sa première porte.
                        """),
                Quest.at(5, 6, "own_cpu", ModItems.CPU_CARD).milestone()
                        .title("Your Own Processor", "Votre propre processeur")
                        .after("computer").achieve("own_cpu").linkTo("computer.design")
                        .text("""
                        The end of the road: a processor drawn by you, gate by gate, certified against the official
                        RISC-V tests, running your program.

                        You started with copper wire. Everything in between, you made.
                        """, """
                        Le bout du chemin : un processeur dessiné par vous, porte par porte, certifié par les tests
                        officiels de RISC-V, qui exécute votre programme.

                        Tout a commencé par un fil de cuivre. Ce qu'il y a entre les deux, vous l'avez fait.
                        """)));
    }
}
