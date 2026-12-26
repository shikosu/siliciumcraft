package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.Items;

/** Ère 0 : produire, transporter et mesurer le courant. */
final class PowerQuests {

    private PowerQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("power", Chapter.Group.ERAS, ModItems.HAND_CRANK_DYNAMO,
                new Words("0. Electricity", "0. Le courant"),
                new Words("Produce, carry and measure power", "Produire, transporter et mesurer"),
                List.of(
                Quest.at(0, 0, "materials", Items.COPPER_INGOT).title("What to Gather", "Ce qu'il faut réunir")
                        .after("start.help")
                        .own(Items.COPPER_INGOT, 3).own(Items.IRON_INGOT, 7).own(Items.REDSTONE)
                        .own(Items.PAPER, 2).own(Items.GLASS, 3).own(Items.CHARCOAL)
                        .own(Items.STICK)
                        .text("""
                        This is enough for a dynamo, four cables and a lamp. Four of the iron ingots and the redstone
                        go into a compass.

                        The paper insulates the cables: plant some sugar cane now, you will use a lot of it.

                        > The rest of the mod mostly needs copper and iron. A good copper vein is a good start.
                        """, """
                        De quoi faire une dynamo, quatre câbles et une lampe. Quatre des lingots de fer et la
                        redstone passent dans une boussole.

                        Le papier isole les câbles : plantez de la canne à sucre dès maintenant, vous en utiliserez
                        beaucoup.

                        > La suite du mod demande surtout du cuivre et du fer. Un bon filon de cuivre est un bon
                        départ.
                        """),
                Quest.at(2, 0, "wire", ModItems.COPPER_WIRE).title("Copper Wire", "Du fil de cuivre")
                        .after("materials").own(ModItems.COPPER_WIRE, 6)
                        .text("""
                        One copper ingot gives 6 wires in the crafting grid. Nearly every component starts here.

                        Copper is used because it resists little: about 0.017 ohms for a metre of 1 mm² wire.
                        """, """
                        Un lingot de cuivre donne 6 fils dans la grille de fabrication. Presque tous les composants
                        commencent ici.

                        On prend du cuivre parce qu'il résiste peu : environ 0,017 ohm pour un mètre de fil de 1 mm².
                        """),
                Quest.at(4, -1, "dynamo", ModItems.HAND_CRANK_DYNAMO).title("Hand-Crank Dynamo", "La dynamo")
                        .after("wire").own(ModItems.HAND_CRANK_DYNAMO)
                        .text("""
                        It gives 12 V as long as the crank turns. One click turns it for 10 seconds.

                        Its socket is at the back, opposite the crank. This holds for most of the mod: power comes in
                        or out at the back.
                        """, """
                        Elle donne 12 V tant que la manivelle tourne. Un clic la fait tourner 10 secondes.

                        Sa prise est à l'arrière, à l'opposé de la manivelle. Retenez-le pour presque tout le mod :
                        le courant entre ou sort par l'arrière.
                        """),
                Quest.at(4, 1, "cable", ModItems.COPPER_CABLE).title("Copper Cable", "Le câble de cuivre")
                        .after("wire").own(ModItems.COPPER_CABLE, 4)
                        .text("""
                        It carries current from block to block. It is made for 16 A: beyond that it heats up, and
                        from 27 A it ends up melting.

                        + Current depends on voltage: for the same power, twice the volts means half the amps.
                        """, """
                        Il porte le courant de bloc en bloc. Il est prévu pour 16 A : au-delà il chauffe, et à partir
                        de 27 A il finit par fondre.

                        + Le courant dépend de la tension : pour une même puissance, deux fois plus de volts font
                        deux fois moins d'ampères.
                        """),
                Quest.at(6, 0, "lamp", ModItems.LAMP).milestone().title("Let There Be Light", "Que la lumière soit")
                        .after("dynamo", "cable").own(ModItems.LAMP).achieve("lamp")
                        .text("""
                        Place the dynamo, run cables from its back to the lamp, and turn the crank.

                        Your first circuit works. The lamp takes 10 W under 12 V, so less than 1 A.

                        > Next: read what really happens in the cable.
                        """, """
                        Posez la dynamo, tirez des câbles de son dos jusqu'à la lampe, et tournez la manivelle.

                        Votre premier circuit marche. La lampe prend 10 W sous 12 V, soit moins de 1 A.

                        > Ensuite : lire ce qui se passe vraiment dans le câble.
                        """),
                Quest.at(8, 0, "multimeter", ModItems.MULTIMETER).title("Measure First", "Mesurer d'abord")
                        .after("lamp").own(ModItems.RESISTOR).own(ModItems.MULTIMETER)
                        .text("""
                        Click the cable with it: with one lamp, 11.2 V instead of 12. With three lamps, 9.93 V.

                        Every source has an internal resistance R. Its voltage is U = E − R × I: the more current you
                        draw, the lower it falls.

                        + A machine that runs slowly is almost always a machine that lacks volts. Measure before you
                        rebuild.
                        """, """
                        Cliquez avec sur le câble : avec une lampe, 11,2 V au lieu de 12. Avec trois lampes, 9,93 V.

                        Toute source a une résistance interne R. Sa tension vaut U = E − R × I : plus on lui tire de
                        courant, plus elle baisse.

                        + Une machine lente est presque toujours une machine qui manque de volts. Mesurez avant de
                        tout reconstruire.
                        """),
                Quest.at(10, 0, "generator", ModItems.COMBUSTION_GENERATOR).milestone()
                        .title("Combustion Generator", "Le générateur à combustion")
                        .after("multimeter").own(ModItems.COMBUSTION_GENERATOR)
                        .text("""
                        It burns whatever a furnace burns and gives up to 800 W. One coal lasts 80 seconds at full
                        power, much longer when little is asked.

                        Sneak and click with an empty hand to choose 12, 24 or 48 V.

                        ! Set it to 24 V for the workshop, and take the 12 V lamps off that line.

                        > You can now power machines: go and make your first board.
                        """, """
                        Il brûle tout ce que brûle un four et donne jusqu'à 800 W. Un charbon tient 80 secondes à
                        pleine puissance, bien plus quand on lui demande peu.

                        Accroupi et main vide, cliquez pour choisir 12, 24 ou 48 V.

                        ! Réglez-le sur 24 V pour l'atelier, et retirez de cette ligne les lampes de 12 V.

                        > Vous pouvez alimenter des machines : allez faire votre première carte.
                        """).linkTo("boards.workbench"),
                Quest.at(8, 2, "wire_drawer", ModItems.WIRE_DRAWER).title("Wire Drawer", "La tréfileuse")
                        .after("multimeter").own(ModItems.WIRE_DRAWER).socket(MachineKind.WIRE_DRAWER)
                        .text("""
                        It makes 8 wires from an ingot, instead of 6 by hand. In the long run, that is a third more
                        wire.

                        A hopper can feed it. Give it 12 V: a dynamo is enough, a generator set to 12 V is better.
                        """, """
                        Elle tire 8 fils d'un lingot, au lieu de 6 à la main. À la longue, c'est un tiers de fil
                        en plus.

                        Un entonnoir peut la remplir. Donnez-lui du 12 V : une dynamo suffit, un générateur réglé sur
                        12 V fait mieux.
                        """),
                Quest.at(10, 2, "power_cable", ModItems.POWER_CABLE)
                        .title("Bigger Cable", "Un câble plus gros")
                        .after("wire_drawer", "generator").own(ModItems.POWER_CABLE, 4)
                        .text("""
                        Two copper ingots and some paper in the wire drawer make a 6 mm² cable: with four times the
                        copper section, it loses four times less and carries 40 A.

                        Use it for the main line, and copper cable for each machine.
                        """, """
                        Deux lingots de cuivre et du papier dans la tréfileuse font un câble de 6 mm² : sa section
                        est quatre fois plus grande, il perd quatre fois moins et porte 40 A.

                        Gardez-le pour la ligne principale, et le câble de cuivre pour chaque machine.
                        """),
                Quest.at(12, 0, "converter", ModItems.FE_TO_GRID_CONVERTER).detour()
                        .title("Power from Other Mods", "L'énergie des autres mods")
                        .after("generator").own(ModItems.FE_TO_GRID_CONVERTER)
                        .text("""
                        If another mod already gives you FE, this block turns it into volts: 1 FE per tick is 20 W,
                        with 5% lost on the way.

                        Click it to choose 6, 12, 24 or 48 V. It gives up to 1000 W.
                        """, """
                        Si un autre mod vous donne déjà des FE, ce bloc les change en volts : 1 FE par tick fait
                        20 W, avec 5 % de pertes au passage.

                        Cliquez dessus pour choisir 6, 12, 24 ou 48 V. Il donne jusqu'à 1000 W.
                        """)));
    }
}
