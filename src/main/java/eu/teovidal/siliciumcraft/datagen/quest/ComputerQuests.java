package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.CertificationBenchBlockEntity;
import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.Items;

/** Ère 5 : assembler un ordinateur, le programmer, puis dessiner son processeur. */
final class ComputerQuests {

    private ComputerQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("computer", Chapter.Group.ERAS, ModItems.CHASSIS,
                new Words("5. The Computer", "5. L'ordinateur"),
                new Words("Assemble it, program it, then draw its processor",
                        "L'assembler, le programmer, puis dessiner son processeur"),
                List.of(
                Quest.at(0, 0, "gates", ModItems.INVENTION_SHEET).milestone()
                        .title("Three Gates for a Processor", "Trois portes pour un processeur")
                        .after("chips.macro", "gates.memory").achieve("reference_cpu")
                        .text("""
                        Invent a NAND, an XOR and a D flip-flop, all three in CMOS. Then click the logic workbench
                        with a chip plan until it shows the processor.

                        It is a RISC-V, RV32I version: 40 instructions, 32 registers of 32 bits. Its speed comes from
                        your fastest NAND and flip-flop.
                        """, """
                        Inventez une NAND, un OU exclusif et une bascule D, les trois en CMOS. Cliquez ensuite sur
                        l'établi logique avec un plan de puce, jusqu'à voir le processeur.

                        C'est un RISC-V, version RV32I : 40 instructions, 32 registres de 32 bits. Sa vitesse vient
                        de votre NAND et de votre bascule les plus rapides.
                        """),
                Quest.at(2.5, 0, "chips", ModItems.CHIP).title("Nine Chips", "Neuf puces")
                        .after("gates").own(ModItems.CHIP, 9).own(ModItems.QFP_PACKAGE)
                        .text("""
                        One processor, four RAM and four ROM: three chip plans, three mask sets.

                        Each memory gives 8 bits at a time, and the processor wants 32: that is why there are four of
                        each.

                        The processor has more than 40 pins: it goes in a QFP package.
                        """, """
                        Un processeur, quatre RAM et quatre ROM : trois plans de puce, trois jeux de masques.

                        Chaque mémoire donne 8 bits à la fois, et le processeur en veut 32 : voilà pourquoi il en
                        faut quatre de chaque.

                        Le processeur a plus de 40 broches : il lui faut un boîtier QFP.
                        """),
                Quest.at(4.5, 0, "cards", ModItems.CPU_CARD).title("Five Cards", "Cinq cartes")
                        .after("chips", "transistors.diode", "relays.inductor", "boards.signal", "gates.counter")
                        .own(ModItems.CPU_CARD)
                        .own(ModItems.RAM_CARD).own(ModItems.ROM_CARD).own(ModItems.POWER_CARD).own(ModItems.IO_CARD)
                        .text("""
                        Craft the cards, then put the chips on them in the crafting grid, one per slot: the processor
                        on its card, four RAM on one, four ROM on the other.

                        The power card makes the 5 V of all the others. The I/O card links the program to the
                        terminal and to redstone.
                        """, """
                        Fabriquez les cartes, puis montez les puces dessus dans la grille de fabrication, une par
                        case : le processeur sur sa carte, quatre RAM sur une autre, quatre ROM sur la dernière.

                        La carte d'alimentation fait les 5 V de toutes les autres. La carte d'entrées-sorties relie
                        le programme au terminal et à la redstone.
                        """),
                Quest.at(4.5, 2, "chassis", ModItems.CHASSIS).title("The Chassis", "Le châssis")
                        .after("gates", "boards.signal").own(ModItems.CHASSIS)
                        .text("""
                        It takes one card of each kind and links them through its backplane. Power goes in at the
                        back, 24 V at most.

                        ! Taking out a card stops the computer and erases its RAM.
                        """, """
                        Il reçoit une carte de chaque sorte et les relie par son fond de panier. Le courant entre à
                        l'arrière, 24 V au plus.

                        ! Retirer une carte arrête l'ordinateur et efface sa RAM.
                        """),
                Quest.at(6.5, 2, "terminal", ModItems.TERMINAL).title("Write a Program", "Écrire un programme")
                        .after("chassis").own(ModItems.TERMINAL).own(ModItems.PROGRAM_TAPE)
                        .text("""
                        Put the terminal against the chassis, by any side except its screen. Hold a program tape and
                        click it: write in assembly, or import a compiled file. The editor's Examples button opens
                        ready-made programs, and the import screen writes a C kit for your own compiler.

                        Your first program can be three instructions long: load 0xF0000010 into a register, load the
                        letter A into another, store it. That address is the screen.

                        + End with a jump to itself: a processor never stops on its own.
                        """, """
                        Collez le terminal au châssis, par n'importe quelle face sauf l'écran. Tenez une bande
                        programme et cliquez dessus : écrivez en assembleur, ou importez un fichier compilé. Le
                        bouton « Exemples » de l'éditeur ouvre des programmes tout faits, et l'écran d'import
                        écrit un kit C pour votre propre compilateur.

                        Votre premier programme peut tenir en trois instructions : mettre 0xF0000010 dans un
                        registre, la lettre A dans un autre, puis écrire. Cette adresse est l'écran.

                        + Finissez par un saut sur place : un processeur ne s'arrête jamais de lui-même.
                        """),
                Quest.at(6.5, 0, "burner", ModItems.ROM_BURNER).title("Burn the ROM", "Graver la ROM")
                        .after("cards").own(ModItems.ROM_BURNER).socket(MachineKind.ROM_BURNER)
                        .text("""
                        It copies the program tape into the ROM card, chips included. The tape is kept.

                        To change program, just burn the same card again.
                        """, """
                        Il copie la bande programme dans la carte ROM, munie de ses puces. La bande est gardée.

                        Pour changer de programme, regravez simplement la même carte.
                        """),
                Quest.at(9, 1, "computer", ModItems.CHASSIS).milestone().title("Hello, World!", "Bonjour, monde !")
                        .after("burner", "terminal").achieve("computer")
                        .text("""
                        Five cards in, power on: the processor reads its first instruction at address 0, and your
                        letter appears.

                        If nothing happens, open the terminal's Debugger: it shows the instructions, the registers
                        and the memory, sets breakpoints and runs step by step.

                        > This processor is a gift. The next one will be yours.
                        """, """
                        Les cinq cartes en place, le courant mis : le processeur lit sa première instruction à
                        l'adresse 0, et votre lettre s'affiche.

                        S'il ne se passe rien, ouvrez le « Débogueur » du terminal : il montre les instructions,
                        les registres et la mémoire, pose des points d'arrêt et avance pas à pas.

                        > Ce processeur était un cadeau. Le prochain sera le vôtre.
                        """),
                Quest.at(11.5, 1, "design", ModItems.LOGIC_PLAN).title("Draw a Processor", "Dessiner un processeur")
                        .after("computer").read()
                        .text("""
                        Take it one block at a time, one sheet each: an adder, then the ALU with its shifts and
                        comparisons. The 32 registers. The decoder, which turns an instruction into orders. The
                        program counter.

                        Test each sheet on its own before joining them. Repeated parts and net labels save thousands
                        of wires.

                        + One instruction per clock cycle is the simplest design, and it is already a real processor.
                        """, """
                        Allez bloc par bloc, une feuille pour chacun : un additionneur, puis l'ALU avec ses décalages
                        et ses comparaisons. Les 32 registres. Le décodeur, qui change une instruction en ordres. Le
                        compteur de programme.

                        Essayez chaque feuille seule avant de les réunir. Les copies multiples et les étiquettes
                        épargnent des milliers de fils.

                        + Une instruction par cycle d'horloge est l'architecture la plus simple, et c'est déjà un
                        vrai processeur.
                        """),
                Quest.at(13.5, 1, "certified", ModItems.CERTIFICATION_BENCH).milestone()
                        .title("By the Book", "Conforme")
                        .after("design").own(ModItems.CERTIFICATION_BENCH).achieve("cpu_certified")
                        .socket(CertificationBenchBlockEntity.NOMINAL_V, CertificationBenchBlockEntity.NOMINAL_W,
                                "Socket at the back", "Prise à l'arrière")
                        .text("""
                        The bench runs the official RISC-V tests on your drawing, and compares every step with a
                        reference. If one fails, it names the instruction at fault.

                        + Give it the logic design alone: you debug without paying for an engraving.
                        """, """
                        Le banc lance les tests officiels de RISC-V sur votre dessin, et compare chaque pas à une
                        référence. Si un essai échoue, il nomme l'instruction fautive.

                        + Donnez-lui le plan logique seul : la mise au point ne coûte alors aucune gravure.
                        """),
                Quest.at(16, 1, "own_cpu", Items.NETHER_STAR).milestone()
                        .title("From Copper to Code", "Du cuivre au code")
                        .after("certified").achieve("own_cpu")
                        .text("""
                        Engrave your certified processor, put it in the chassis, and run a program.

                        Every transistor of this machine has a reason you know. Few people can say that of their
                        computer.
                        """, """
                        Gravez votre processeur certifié, mettez-le dans le châssis, et lancez un programme.

                        Chaque transistor de cette machine a une raison que vous connaissez. Peu de gens peuvent en
                        dire autant de leur ordinateur.
                        """)));
    }
}
