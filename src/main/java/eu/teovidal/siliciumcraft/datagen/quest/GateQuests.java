package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.Items;

/** Ère 3, suite : inventer les portes, puis assembler avec elles. */
final class GateQuests {

    private GateQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("gates", Chapter.Group.ERAS, ModItems.INVENTION_SHEET,
                new Words("3. Logic Gates", "3. Les portes logiques"),
                new Words("Invent them, then build with them", "Les inventer, puis construire avec"),
                List.of(
                Quest.at(0, 0, "bench", ModItems.TEST_BENCH).title("Test Bench", "Le banc de test")
                        .after("transistors.mosfets", "power.multimeter").own(ModItems.TEST_BENCH)
                        .text("""
                        Hold a schematic and click the bench. It tries every combination of inputs, recognises the
                        gate, and measures its delay, its power and its noise margins.

                        Have the components of the circuit on you: the bench checks them, and does not use them up.

                        ! It only accepts transistors, resistors and the like. Relays and tubes are refused.
                        """, """
                        Tenez un plan électronique et cliquez sur le banc. Il essaie toutes les combinaisons
                        d'entrées, reconnaît la porte, et mesure son retard, sa puissance et ses marges de bruit.

                        Ayez les composants du circuit sur vous : le banc les vérifie, mais ne les consomme pas.

                        ! Il n'accepte que des transistors, des résistances et autres pièces simples. Il refuse les
                        relais et les tubes.
                        """),
                Quest.at(2.5, 0, "inverter", ModItems.INVENTION_SHEET).milestone()
                        .title("Eureka: the Inverter", "Eurêka : l'inverseur")
                        .after("bench").achieve("gate")
                        .text("""
                        One PMOS on top, its source on VCC. One NMOS below, its source on ground. Join both gates:
                        that is input A. Join both drains: that is output Y.

                        A low: the top one conducts, Y is high. A high: the bottom one conducts, Y is low. This is a
                        NOT gate.

                        Take it to the bench. If it passes, it is yours, with its data sheet.
                        """, """
                        Un PMOS en haut, sa source sur VCC. Un NMOS en bas, sa source à la masse. Reliez les deux
                        grilles : c'est l'entrée A. Reliez les deux drains : c'est la sortie Y.

                        A à 0 : celui du haut conduit, Y vaut 1. A à 1 : celui du bas conduit, Y vaut 0. C'est une
                        porte NON.

                        Portez-le au banc. S'il est accepté, la porte est à vous, avec sa fiche technique.
                        """),
                Quest.at(5, 0, "nand", ModItems.NMOS).title("The NAND Can Do It All", "La NAND sait tout faire")
                        .after("inverter").achieve("nand")
                        .text("""
                        Two NMOS in series from Y to ground, two PMOS in parallel from VCC to Y. Each input goes to
                        one NMOS and one PMOS.

                        Y falls only when both inputs are high. Four transistors, and any other gate can be built
                        from this one.

                        + Two versions of the same gate can live side by side: a fast one and a frugal one.
                        """, """
                        Deux NMOS en série de Y à la masse, deux PMOS en parallèle de VCC à Y. Chaque entrée va sur
                        un NMOS et un PMOS.

                        Y ne tombe à 0 que si les deux entrées sont à 1. Quatre transistors, et toutes les autres
                        portes peuvent se construire avec celle-ci.

                        + Deux versions d'une même porte peuvent coexister : une rapide et une économe.
                        """),
                Quest.at(5, 2, "logic", ModItems.LOGIC_WORKBENCH).title("Logic Workbench", "L'établi logique")
                        .after("inverter").own(ModItems.LOGIC_WORKBENCH).own(ModItems.LOGIC_PLAN)
                        .text("""
                        Hold a logic design and click: this second editor assembles the gates you invented. Orange is
                        1, blue is 0.

                        A sheet can become a chip inside another sheet: that is how one goes from a gate to a
                        processor.

                        A logic design is turned into a board by the same four machines, or into a silicon chip.
                        """, """
                        Tenez un plan logique et cliquez : ce second éditeur assemble les portes que vous avez
                        inventées. Orange vaut 1, bleu vaut 0.

                        Une feuille peut devenir une puce dans une autre feuille : c'est ainsi que l'on passe d'une
                        porte à un processeur.

                        Un plan logique devient une carte dans les quatre mêmes machines, ou une puce de silicium.
                        """),
                Quest.at(7.5, 2, "adder", ModItems.LOGIC_PLAN).detour()
                        .title("Teach It to Add", "Apprendre à additionner")
                        .after("logic", "nand").read()
                        .text("""
                        An XOR gives the sum of two bits, an AND gives the carry: this is the half adder. Two of them
                        and an OR add three bits: the full adder.

                        Chain eight full adders, each carry feeding the next: you add two bytes.

                        + Look at the critical path: the carry crosses all eight. This is what limits the speed.
                        """, """
                        Un OU exclusif donne la somme de deux bits, un ET donne la retenue : c'est le
                        demi-additionneur. Deux demi-additionneurs et un OU additionnent trois bits : c'est
                        l'additionneur complet.

                        Chaînez huit additionneurs complets, chaque retenue vers le suivant : vous additionnez deux
                        octets.

                        + Regardez le chemin critique : la retenue traverse les huit. C'est elle qui limite la
                        vitesse.
                        """),
                Quest.at(7.5, 0, "memory", ModItems.INVENTION_SHEET).milestone()
                        .title("One Bit to Remember", "Un bit pour se souvenir")
                        .after("nand").achieve("memory")
                        .text("""
                        Loop two gates on each other and the circuit remembers. The simplest is the SR latch: two NOR
                        gates, each output going to an input of the other.

                        Aim next for the D flip-flop: it copies its input on the rising edge of the clock, and holds
                        it until the next one. All of digital electronics beats to this rhythm.
                        """, """
                        Bouclez deux portes l'une sur l'autre, et le circuit se souvient. Le plus simple est le
                        verrou SR : deux portes NON-OU, la sortie de chacune allant sur une entrée de l'autre.

                        Visez ensuite la bascule D : elle recopie son entrée au front montant de l'horloge, et la
                        garde jusqu'au suivant. Toute l'électronique numérique bat à ce rythme.
                        """),
                Quest.at(10, 0, "counter", ModItems.QUARTZ_CRYSTAL).milestone()
                        .title("A 4-Bit Counter", "Un compteur 4 bits")
                        .after("memory", "logic").own(ModItems.QUARTZ_CRYSTAL).read()
                        .text("""
                        Connect the inverted output of a D flip-flop to its own input: it changes state at every
                        clock edge, so it halves the frequency.

                        Put four in a row, each clocked by the inverted output of the one before: they count from 0
                        to 15. A quartz crystal gives the beat, from 0.5 Hz so that you can watch it.

                        > On a board, this takes over a hundred transistors. On silicon, it is a speck: next
                        chapter.
                        """, """
                        Reliez la sortie inversée d'une bascule D à sa propre entrée : elle change d'état à chaque
                        front d'horloge, donc elle divise la fréquence par deux.

                        Mettez-en quatre à la suite, chacune cadencée par la sortie inversée de la précédente : elles
                        comptent de 0 à 15. Un quartz donne le rythme, dès 0,5 Hz pour le suivre à l'œil.

                        > Sur une carte, il y faut une centaine de transistors. Dans le silicium, c'est une
                        poussière : chapitre suivant.
                        """).linkTo("chips.puller"),
                Quest.at(2.5, 2, "share", Items.WRITABLE_BOOK).detour()
                        .title("An Invention Can Be Shared", "Une invention se partage")
                        .after("inverter").own(ModItems.INVENTION_SHEET)
                        .text("""
                        Every accepted gate gives an invention sheet, with its delay, power and noise margins: a real
                        data sheet.

                        Give it to another player: they learn your gate from it.
                        """, """
                        Chaque porte acceptée donne une fiche d'invention, avec son retard, sa puissance et ses
                        marges de bruit : une vraie fiche technique.

                        Donnez-la à quelqu'un d'autre : votre porte s'apprend avec elle.
                        """)));
    }
}
