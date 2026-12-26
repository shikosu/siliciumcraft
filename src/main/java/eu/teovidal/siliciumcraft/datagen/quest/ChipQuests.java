package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.Items;

/** Ère 4 : du cristal à la puce en boîtier. */
final class ChipQuests {

    private ChipQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("chips", Chapter.Group.ERAS, ModItems.CHIP,
                new Words("4. Chips", "4. Les puces"),
                new Words("Your circuit, engraved in silicon", "Votre circuit, gravé dans le silicium"),
                List.of(
                Quest.at(0, 0, "puller", ModItems.SILICON_INGOT).title("A Single Crystal", "Un seul cristal")
                        .after("transistors.npn").own(ModItems.CRYSTAL_PULLER).own(ModItems.SILICON_INGOT)
                        .socket(MachineKind.CRYSTAL_PULLER)
                        .text("""
                        A chip needs perfectly ordered atoms. The puller dips a seed in molten silicon and draws it
                        up slowly: the whole ingot is one crystal.

                        It takes 8 silicon and a clay ball, which makes it P type.

                        ! It wants 48 V, almost a whole generator to itself. Give it its own line.
                        """, """
                        Une puce demande des atomes parfaitement rangés. La tireuse trempe un germe dans le silicium
                        fondu et le remonte lentement : tout le lingot est un seul cristal.

                        Il lui faut 8 siliciums et une motte d'argile, qui le rend de type P.

                        ! Elle veut du 48 V, et presque un générateur pour elle seule. Donnez-lui sa propre ligne.
                        """),
                Quest.at(0, -2, "refined", ModItems.REFINED_SILICON_INGOT).detour()
                        .title("Purer Still", "Encore plus pur")
                        .after("puller").own(ModItems.REFINED_SILICON_INGOT)
                        .text("""
                        Put an ingot back in the puller to melt it again: impurities stay in the liquid. The crystal
                        has 5 times fewer defects.

                        For small chips it changes little. For large ones, it is worth it.
                        """, """
                        Remettez un lingot dans la tireuse pour le refondre : les impuretés restent dans le liquide.
                        Le cristal a 5 fois moins de défauts.

                        Pour une petite puce, cela change peu. Pour une grande, cela vaut le coup.
                        """),
                Quest.at(2, 0, "saw", ModItems.WAFER).title("Wafers", "Les wafers")
                        .after("puller").own(ModItems.WAFER_SAW).own(ModItems.WAFER, 8)
                        .socket(MachineKind.WAFER_SAW)
                        .text("""
                        The saw slices the ingot into 8 thin discs and polishes them like mirrors.

                        Each wafer carries up to 64 copies of your chip, all made at the same time.
                        """, """
                        La scie tranche le lingot en 8 disques minces, et les polit comme des miroirs.

                        Chaque wafer porte jusqu'à 64 exemplaires de votre puce, tous faits en même temps.
                        """),
                Quest.at(4, 0, "masks", ModItems.MASK_SET).title("The Mask Set", "Le jeu de masques")
                        .after("saw", "gates.logic").own(ModItems.CONTACT_ALIGNER).own(ModItems.MASK_BLANK, 7)
                        .own(ModItems.MASK_SET).socket(MachineKind.CONTACT_ALIGNER)
                        .text("""
                        Draw a logic design made of CMOS gates only. Put it in the contact aligner with 7 blank
                        masks: you get the image of each layer of your chip.

                        The set never wears out. Making it is expensive, copying a chip is not.

                        + Start with something small, such as your counter. A small chip almost never catches a speck
                        of dust.
                        """, """
                        Dessinez un plan logique fait uniquement de portes CMOS. Mettez-le dans l'aligneur par
                        contact avec 7 masques vierges : vous obtenez l'image de chaque couche de votre puce.

                        Le jeu ne s'use jamais. Le faire coûte cher, recopier une puce non.

                        + Commencez petit, avec votre compteur par exemple. Une petite puce n'attrape presque jamais
                        de poussière.
                        """),
                Quest.at(4, 2, "supplies", ModItems.PHOTORESIST).title("Shopping for a Wafer", "Les courses d'un wafer")
                        .after("saw").own(ModItems.PHOTORESIST, 7).own(ModItems.PROCESS_GAS, 3)
                        .own(Items.BONE_MEAL, 2).own(Items.CLAY_BALL).own(ModItems.COPPER_WIRE)
                        .text("""
                        All that a wafer needs in its 7 layers: one photoresist each time, 3 process gases, 2 bone
                        meal, 1 clay and 1 copper wire.

                        Gas grows the oxides, bone meal and clay dope, copper makes the tracks.
                        """, """
                        Tout ce qu'il faut à un wafer pour ses 7 couches : une résine photosensible à chaque fois,
                        3 gaz de procédé, 2 poudres d'os, 1 argile et 1 fil de cuivre.

                        Le gaz fait pousser les oxydes, la poudre d'os et l'argile dopent, le cuivre fait les pistes.
                        """),
                Quest.at(6, 0, "layers", ModItems.PROCESS_STATION).title("Layer after Layer", "Couche après couche")
                        .after("masks", "supplies").own(ModItems.PROCESS_STATION).socket(MachineKind.PROCESS_STATION)
                        .text("""
                        Back and forth, 7 times: the aligner prints a layer with a photoresist, the process station
                        makes it real with its material.

                        Point at the wafer: its tooltip names the next step.

                        ! Each pass gathers dust. Do not leave a large chip in the open air.
                        """, """
                        Sept allers-retours : l'aligneur imprime une couche avec une résine, la station de procédé la
                        réalise avec sa matière.

                        Pointez le wafer : son infobulle nomme l'étape suivante.

                        ! Chaque passage ramasse des poussières. Ne laissez pas une grande puce à l'air libre.
                        """),
                Quest.at(6, -2, "clean_room", ModItems.CLEAN_ROOM_FILTER)
                        .title("War on Dust", "Chasse à la poussière")
                        .after("masks").own(ModItems.CLEAN_ROOM_FILTER)
                        .text("""
                        A speck of dust is larger than a transistor. Close the machines in an airtight room and put a
                        filter in the ceiling: it blows inside, and is powered from outside in 24 V.

                        Click the filter to read the ISO class of the air. One class less means 10 times fewer
                        particles.
                        """, """
                        Une poussière est plus grosse qu'un transistor. Enfermez les machines dans une pièce étanche
                        et mettez un filtre au plafond : il souffle dedans, et se branche dehors en 24 V.

                        Cliquez sur le filtre pour lire la classe ISO de l'air. Une classe de moins, c'est 10 fois
                        moins de particules.
                        """),
                Quest.at(8, -2, "suit", ModItems.CLEAN_SUIT_HELMET).detour()
                        .title("The Dirtiest Thing Is You", "Le plus sale, c'est vous")
                        .after("clean_room").own(ModItems.CLEAN_SUIT_HELMET).own(ModItems.CLEAN_SUIT_CHESTPLATE)
                        .own(ModItems.CLEAN_SUIT_LEGGINGS).own(ModItems.CLEAN_SUIT_BOOTS)
                        .text("""
                        In a clean room, most of the dust comes from people. The full suit leaves 11% of yours.

                        Add an airlock: a small filtered room between two doors, never both open.
                        """, """
                        Dans une salle blanche, l'essentiel de la poussière vient des gens. La combinaison complète
                        n'en laisse que 11 %.

                        Ajoutez un sas : une petite pièce filtrée entre deux portes, jamais ouvertes ensemble.
                        """),
                Quest.at(8, 0, "chip", ModItems.CHIP).milestone().title("Set in Silicon", "Gravé dans le silicium")
                        .after("layers").own(ModItems.CHIP_TESTER).own(ModItems.DIP_PACKAGE, 4).achieve("chip")
                        .socket(MachineKind.CHIP_TESTER)
                        .text("""
                        Finished wafer, your design, packages: the tester tries each chip, cuts the wafer and
                        packages the good ones. The rest becomes scrap: 8 of them craft back into one raw silicon.

                        Have one package per chip on the wafer, 64 at most, or the tester waits. Up to 40 pins, a DIP
                        package is enough. Beyond that, use QFP.

                        > Your circuit is now twice as fast and ten times more frugal than on a board. In the logic
                        editor, it is one part like any other.
                        """, """
                        Wafer fini, votre plan, des boîtiers : le testeur essaie chaque puce, découpe le wafer et met
                        les bonnes en boîtier. Le reste devient des rebuts : 8 redonnent un silicium brut dans la
                        grille de fabrication.

                        Ayez un boîtier par puce du wafer, 64 au plus, sinon le testeur attend. Jusqu'à 40 broches,
                        un boîtier DIP suffit. Au-delà, il faut un QFP.

                        > Votre circuit va deux fois plus vite et consomme dix fois moins que sur une carte. Dans
                        l'éditeur logique, c'est une pièce comme une autre.
                        """).linkTo("chips.macro").linkTo("factory.placer"),
                Quest.at(10.5, 0, "macro", ModItems.MACRO_PLAN).title("Ready-Made Plans", "Des plans tout faits")
                        .after("chip").own(ModItems.MACRO_PLAN)
                        .text("""
                        A memory repeats the same cell thousands of times: nobody draws that by hand. Click the logic
                        workbench with a chip plan: each click moves to the next chip your inventions allow.

                        RAM asks for a CMOS latch or flip-flop, ROM for a CMOS NAND or NOR. The processor asks for
                        three gates: see the next chapter.
                        """, """
                        Une mémoire répète la même case des milliers de fois : personne ne dessine cela à la main.
                        Cliquez sur l'établi logique avec un plan de puce : chaque clic passe à la puce suivante que
                        vos inventions permettent.

                        La RAM demande un verrou ou une bascule CMOS, la ROM une NAND ou une NOR CMOS. Le processeur
                        demande trois portes : voir le chapitre suivant.
                        """).linkTo("computer.gates"),
                Quest.at(12.5, 0, "analog", ModItems.OP_AMP).detour().title("Neither 0 nor 1", "Ni 0 ni 1")
                        .after("macro").achieve("analog_chip")
                        .text("""
                        Invent a gate made of bipolar transistors: chip plans for the 5 V regulator and the
                        operational amplifier open up, and for two audio chips: the audio op-amp and the OTA.

                        All go into the electronics editor: stable supplies, comparators, filters, amplifiers.
                        """, """
                        Inventez une porte faite de transistors bipolaires : les plans de puce du régulateur 5 V et
                        de l'amplificateur opérationnel s'ouvrent à vous, et ceux de deux puces pour le son : l'AOP
                        audio et l'OTA.

                        Tous servent dans l'éditeur électronique : alimentations stables, comparateurs, filtres,
                        amplificateurs.
                        """),
                Quest.at(10.5, -2, "stepper", ModItems.WAFER_STEPPER).detour().title("Tier 2", "Tier 2 : plus fin")
                        .after("chip").own(ModItems.WAFER_STEPPER).socket(MachineKind.WAFER_STEPPER)
                        .text("""
                        It projects a reduced image of the mask. Transistors 10 times smaller, gates 6 times faster
                        than on a board, in 9 layers.

                        ! Dust does 3 times more harm: the clean room becomes necessary.
                        """, """
                        Il projette une image réduite du masque. Des transistors 10 fois plus petits, des portes
                        6 fois plus rapides que sur une carte, en 9 couches.

                        ! Les poussières font 3 fois plus de dégâts : la salle blanche devient nécessaire.
                        """),
                Quest.at(12.5, -2, "scanner", ModItems.EXCIMER_SCANNER).detour()
                        .title("Tier 3", "Tier 3 : l'ultraviolet profond")
                        .after("stepper").own(ModItems.EXCIMER_SCANNER).socket(MachineKind.EXCIMER_SCANNER)
                        .text("""
                        A laser in the deep ultraviolet: transistors 100 times smaller than in tier 1, gates 20 times
                        faster than on a board, in 11 layers.

                        ! Dust does 10 times more harm than in tier 1.
                        """, """
                        Un laser dans l'ultraviolet profond : des transistors 100 fois plus petits qu'au tier 1, des
                        portes 20 fois plus rapides que sur une carte, en 11 couches.

                        ! Les poussières font 10 fois plus de dégâts qu'au tier 1.
                        """)));
    }
}
