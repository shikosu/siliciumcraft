package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.Items;

/** Ère 3 : du quartz au transistor. */
final class TransistorQuests {

    private TransistorQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("transistors", Chapter.Group.ERAS, ModItems.NPN,
                new Words("3. Transistors", "3. Les transistors"),
                new Words("From quartz to the great turning point", "Du quartz au grand tournant"),
                List.of(
                Quest.at(0, 0, "arc", ModItems.ARC_FURNACE).title("Make Silicon", "Produire du silicium")
                        .after("power.generator").own(ModItems.ARC_FURNACE).own(ModItems.RAW_SILICON, 4)
                        .socket(MachineKind.ARC_FURNACE)
                        .text("""
                        Quartz is silicon bound to oxygen. At about 1900 °C, carbon takes the oxygen away: one quartz
                        and 2 coals give one silicon.

                        Quartz comes from the Nether: this is the time to go.
                        """, """
                        Le quartz est du silicium lié à de l'oxygène. Vers 1900 °C, le carbone emporte l'oxygène : un
                        quartz et 2 charbons donnent un silicium.

                        Le quartz vient du Nether : c'est le moment d'y aller.
                        """),
                Quest.at(2, 1.5, "dopants", Items.BONE_MEAL).title("N and P", "N et P")
                        .after("arc").own(Items.BONE_MEAL, 2).own(Items.CLAY_BALL, 2).own(Items.GLASS_PANE)
                        .text("""
                        Pure silicon hardly conducts. A pinch of impurities changes everything.

                        Bone meal holds phosphorus: it brings free electrons, and makes N silicon. Clay holds
                        aluminium: it lacks electrons, and makes P silicon.

                        A glass pane is an insulator, for the gate of a MOSFET.
                        """, """
                        Le silicium pur conduit à peine. Une pincée d'impuretés change tout.

                        La poudre d'os contient du phosphore : il apporte des électrons libres, et fait du silicium
                        N. L'argile contient de l'aluminium : il en manque, et fait du silicium P.

                        Une vitre est un isolant : elle servira à la grille d'un MOSFET.
                        """),
                Quest.at(2, 0, "furnace", ModItems.DIFFUSION_FURNACE)
                        .title("Diffusion Furnace", "Le four à diffusion")
                        .after("arc").own(ModItems.DIFFUSION_FURNACE).socket(MachineKind.DIFFUSION_FURNACE)
                        .text("""
                        Heat drives the impurities into silicon, layer by layer. You choose the layers, from top to
                        bottom, and the furnace makes the part they describe.

                        Each batch takes one silicon, plus copper wire for the legs, and gives 4 parts.
                        """, """
                        La chaleur fait entrer les impuretés dans le silicium, couche par couche. Vous choisissez les
                        couches, de haut en bas, et le four fait le composant qu'elles décrivent.

                        Chaque fournée prend un silicium, du fil de cuivre pour les pattes, et donne 4 composants.
                        """),
                Quest.at(4.5, 0, "npn", ModItems.NPN).milestone().title("The Turning Point", "Le tournant")
                        .after("furnace", "dopants").own(ModItems.NPN, 4)
                        .text("""
                        N, P, N: bone meal, clay, bone meal, with 3 wires. Here are 4 NPN transistors.

                        A small current into the base lets a large one through, from collector to emitter: 100 times
                        larger or so.

                        > Keep a few: the machines of the next chapters need them.
                        """, """
                        N, P, N : poudre d'os, argile, poudre d'os, avec 3 fils. Voici 4 transistors NPN.

                        Un petit courant dans la base en laisse passer un grand, du collecteur à l'émetteur : environ
                        100 fois plus.

                        > Gardez-en quelques-uns : les machines des chapitres suivants en demandent.
                        """),
                Quest.at(4.5, -2, "curves", ModItems.ELECTRONIC_WORKBENCH).detour()
                        .title("The Portrait of a Transistor", "Le portrait d'un transistor")
                        .after("npn", "boards.workbench").read()
                        .text("""
                        The curves of a transistor tell more than any sentence: its collector current against its
                        voltage, one curve per base current.

                        On an electronic plan: emitter to ground, a DC source on the collector, and a 50 µA current
                        source into the base. Then open Curves, under the sheet. In Family, click the first button:
                        the five curves appear.

                        Where they lie flat, the transistor amplifies. On the left, where they fall together, it is
                        a closed switch.

                        > Next to it, Bode shows what a filter or an amplifier does at each frequency.
                        """, """
                        Les courbes d'un transistor en disent plus qu'une phrase : son courant de collecteur selon
                        sa tension, une courbe par courant de base.

                        Sur un plan électronique : l'émetteur à la masse, une source continue au collecteur, et une
                        source de courant de 50 µA vers la base. Ouvrez alors Courbes, sous la feuille. Dans Famille,
                        cliquez sur le premier bouton : les cinq courbes apparaissent.

                        Là où elles sont plates, le transistor amplifie. À gauche, où elles tombent ensemble, c'est
                        un interrupteur fermé.

                        > Juste à côté, Bode montre ce que fait un filtre ou un ampli à chaque fréquence.
                        """),
                Quest.at(7, 0, "mosfets", ModItems.NMOS).milestone().title("The CMOS Pair", "Le couple CMOS")
                        .after("npn").own(ModItems.NMOS, 4).own(ModItems.PMOS, 4)
                        .text("""
                        N, glass pane, N makes an NMOS. P, glass pane, P makes a PMOS. The gate is insulated: a
                        voltage is enough to command them, with no current.

                        One conducts when its gate is high, the other when it is low. Together, they make gates that
                        use almost nothing at rest.

                        > You now have everything to invent a logic gate.
                        """, """
                        N, vitre, N : un NMOS. P, vitre, P : un PMOS. La grille est isolée : une tension suffit à les
                        commander, sans courant.

                        L'un conduit quand sa grille est à l'état haut, l'autre quand elle est à l'état bas.
                        Ensemble, ils font des portes qui ne consomment presque rien au repos.

                        > Vous avez tout ce qu'il faut pour inventer une porte logique.
                        """).linkTo("gates.bench"),
                Quest.at(4.5, 2, "diode", ModItems.DIODE).title("Diode", "La diode")
                        .after("furnace", "dopants").own(ModItems.DIODE, 4)
                        .text("""
                        Two layers are enough: P then N, with 2 wires. Current flows from P to N, and not the other
                        way.

                        You will need some for the power card of the computer.
                        """, """
                        Deux couches suffisent : P puis N, avec 2 fils. Le courant passe de P vers N, et pas dans
                        l'autre sens.

                        Il vous en faudra pour la carte d'alimentation de l'ordinateur.
                        """),
                Quest.at(6.5, 2, "led", ModItems.LED).title("Light and Reference", "Lumière et référence")
                        .after("diode").own(ModItems.LED).own(ModItems.ZENER)
                        .text("""
                        A third layer changes the diode. With glowstone, it gives light: an LED. With a second N
                        layer, it holds a fixed voltage when reversed: a Zener.

                        ! A LED always needs a series resistor. Without one, it burns.
                        """, """
                        Une troisième couche change la diode. Avec de la glowstone, elle éclaire : c'est une DEL.
                        Avec une seconde couche N, elle garde une tension fixe à l'envers : c'est une Zener.

                        ! Une DEL demande toujours une résistance en série. Sans elle, elle grille.
                        """),
                Quest.at(9, 0, "smoke", Items.BLAZE_POWDER).detour().title("Magic Smoke", "La fumée magique")
                        .after("npn", "boards.running").achieve("part_burnt")
                        .text("""
                        Every part has limits: power, voltage, current. Beyond them, on a real board, it burns. The
                        editor warns you before that happens.

                        It happens to everyone once. Put 5 V straight across a 10 Ω resistor: 2.5 W is far too much
                        for it.
                        """, """
                        Chaque composant a ses limites : puissance, tension, courant. Au-delà, sur une vraie carte,
                        il grille. L'éditeur vous prévient avant.

                        Cela arrive une fois à tout le monde. Mettez 5 V aux bornes d'une résistance de 10 Ω : 2,5 W,
                        c'est beaucoup trop pour elle.
                        """),
                Quest.at(2, 3.5, "sensors", ModItems.LDR).detour().title("Sensing the World", "Sentir le monde")
                        .after("arc").own(ModItems.ALUMINIUM_INGOT).own(ModItems.LDR).own(ModItems.THERMISTOR)
                        .text("""
                        A photoresistor conducts better in the light: 1 MΩ in the dark, about 160 Ω in full daylight.
                        An NTC thermistor conducts better when warm: 10 kΩ at 25 °C.

                        Neither gives a voltage. Put a 10 kΩ resistor in series between VCC and ground, and take the
                        output in the middle: that is a voltage divider.

                        + In the editor, set the light or the temperature of the part to try your circuit. On a placed
                        board, the part measures the world around it.
                        """, """
                        Une photorésistance conduit mieux à la lumière : 1 MΩ dans le noir, environ 160 Ω en plein
                        jour. Une thermistance CTN conduit mieux au chaud : 10 kΩ à 25 °C.

                        Aucune ne donne une tension. Mettez-la en série avec 10 kΩ entre VCC et la masse, et prenez la
                        sortie au milieu : c'est un pont diviseur.

                        + Dans l'éditeur, réglez la lumière ou la température du composant pour essayer le montage.
                        Sur une carte posée, il mesure ce qui l'entoure.
                        """),
                Quest.at(4.5, 3.5, "adc", ModItems.BUS_CABLE_8).detour().title("From Volts to Numbers",
                                "Des volts aux nombres")
                        .after("sensors", "boards.signal").own(ModItems.BUS_CABLE_8).read()
                        .text("""
                        Select an output in the editor and choose "8-bit ADC": it becomes an analog to digital
                        converter on 8 wires.

                        code = 256 × V / Vref, rounded down, from 0 to 255, twenty times per second. Vref is 5 V, or the
                        grid voltage on a relay board. An 8-bit bus cable carries it to a logic board or to a
                        processor.
                        """, """
                        Choisissez une sortie dans l'éditeur et mettez-la sur « CAN 8 bits » : elle devient un
                        convertisseur analogique-numérique sur 8 fils.

                        code = 256 × V / Vref, arrondi par défaut, de 0 à 255, vingt fois par seconde. Vref vaut 5 V,
                        ou la tension du réseau sur une carte à relais. Un câble bus 8 bits le porte à une carte
                        logique ou à un processeur.
                        """)));
    }
}
