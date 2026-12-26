package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;

/** Tutoriels de l'ordinateur ({@code docs/08-MONDE.md} et {@code docs/09-CPU-RV32I.md}). */
final class ComputerTutorials {

    /** L'ordinateur, son terminal contre lui, et le générateur au bout du câble. */
    private static final BlockPos COMPUTER = new BlockPos(3, 1, 1);
    private static final BlockPos TERMINAL = new BlockPos(2, 1, 1);
    private static final BlockPos GENERATOR = new BlockPos(3, 1, 4);
    /** Décalage du décor vers le bas, pour loger un écran de quatre lignes entre lui et le titre, en blocs. */
    private static final float SCREEN_ROOM = -0.7F;

    private ComputerTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("chassis", TutorialTopic.COMPUTER,
                        "Assembling a computer", "Monter un ordinateur",
                        computerStage(),
                        List.of(ModBlocks.CHASSIS, ModItems.POWER_CARD, ModItems.CPU_CARD, ModItems.RAM_CARD,
                                ModItems.ROM_CARD, ModItems.IO_CARD), ComputerTutorials::chassis),
                new Tutorial("terminal", TutorialTopic.COMPUTER,
                        "Writing and running a program", "Écrire et lancer un programme",
                        computerStage(),
                        List.of(ModBlocks.TERMINAL, ModItems.PROGRAM_TAPE, ModBlocks.CHASSIS),
                        ComputerTutorials::terminal),
                new Tutorial("rom_burner", TutorialTopic.COMPUTER,
                        "Burning a program", "Graver un programme",
                        Workshop.stage(ModBlocks.ROM_BURNER.get()),
                        List.of(ModBlocks.ROM_BURNER, ModItems.ROM_CARD, ModItems.PROGRAM_TAPE),
                        ComputerTutorials::romBurner),
                new Tutorial("certification_bench", TutorialTopic.COMPUTER,
                        "Certifying your own processor", "Certifier son propre processeur",
                        Workshop.stage(ModBlocks.CERTIFICATION_BENCH.get()),
                        List.of(ModBlocks.CERTIFICATION_BENCH), ComputerTutorials::certification));
    }

    private static Stage computerStage() {
        return Workshop.stage(ModBlocks.CHASSIS.get())
                .put(TERMINAL.getX(), 1, TERMINAL.getZ(), ModBlocks.TERMINAL.get(), Direction.NORTH);
    }

    private static void plugIn(Director d) {
        d.reveal(Direction.UP, GENERATOR);
        d.lay(d.at(3, 1, 3), d.at(3, 1, 2));
        d.light(GENERATOR, true);
    }

    private static void chassis(Director d) {
        d.reveal(Direction.UP, COMPUTER);
        d.click(d.top(COMPUTER), Pointing.DOWN, null);
        d.say(d.face(COMPUTER, Direction.WEST),
                "The chassis takes one card of each kind. Click to open it.",
                "Le châssis reçoit une carte de chaque sorte. Cliquez pour l'ouvrir.");
        d.insert(ModItems.POWER_CARD, COMPUTER);
        d.say(d.face(COMPUTER, Direction.WEST),
                "The power card makes the 5 V of all the others: nothing starts without it.",
                "La carte d'alimentation fait les 5 V de toutes les autres : rien ne démarre sans elle.");
        d.insert(ModItems.CPU_CARD, COMPUTER);
        d.say(d.face(COMPUTER, Direction.WEST),
                "The processor card carries one RISC-V chip: the reference one, or yours once certified.",
                "La carte processeur porte une puce RISC-V : celle de référence, ou la vôtre une fois certifiée.");
        d.insert(ModItems.ROM_CARD, COMPUTER);
        d.insert(ModItems.RAM_CARD, COMPUTER);
        d.say(d.face(COMPUTER, Direction.WEST),
                "The ROM keeps the program, the RAM the data. Each takes 4 identical 8-bit chips: 32 bits in all.",
                "La ROM garde le programme, la RAM les données. Chacune porte 4 puces identiques de 8 bits.");
        d.insert(ModItems.IO_CARD, COMPUTER);
        d.say(d.face(COMPUTER, Direction.WEST),
                "The input-output card links the program to the world: redstone, buses, terminal, timer.",
                "La carte d'entrées-sorties relie le programme au monde : redstone, bus, terminal, compteur.");
        plugIn(d);
        d.light(COMPUTER, true);
        d.current(Wire.COPPER, 2, GENERATOR, COMPUTER);
        d.say(d.face(d.at(3, 1, 2), Direction.WEST),
                "Plug it in at the back, 24 V at most. It starts, and reads its first instruction at address 0.",
                "Branchez-le à l'arrière, 24 V au plus. Il démarre, et lit sa première instruction à l'adresse 0.");
        d.tip(d.top(COMPUTER),
                "To mount chips on a card, put them together in the crafting grid.",
                "Pour monter des puces sur une carte, réunissez-les dans la grille de fabrication.");
        d.warn(d.top(COMPUTER),
                "Removing a card stops the computer and erases its RAM.",
                "Retirer une carte arrête l'ordinateur et efface sa RAM.");
    }

    private static void terminal(Director d) {
        d.ponder().setSceneOffsetY(SCREEN_ROOM);
        d.reveal(Direction.UP, COMPUTER);
        d.reveal(Direction.UP, TERMINAL);
        d.say(d.face(TERMINAL, Direction.WEST),
                "Place the terminal against the computer, by any of its sides except the screen.",
                "Collez le terminal à l'ordinateur, par n'importe laquelle de ses faces sauf l'écran.");
        d.click(d.top(TERMINAL), Pointing.DOWN, ModItems.PROGRAM_TAPE);
        Shown editor = d.screen(d.top(TERMINAL), Pointing.DOWN,
                "  li   t0, 0xF0000010", "  li   t1, 'A'", "  sb   t1, 0(t0)", "1: j   1b");
        d.say(d.face(TERMINAL, Direction.WEST),
                "Hold a program tape and click it: you can write in assembly, or import a compiled file.",
                "Tenez une bande programme et cliquez : écrivez en assembleur, ou importez un fichier compilé.");
        d.say(d.face(TERMINAL, Direction.WEST),
                "This program writes the letter A at address 0xF0000010: the output of the terminal.",
                "Ce programme écrit la lettre A à l'adresse 0xF0000010 : la sortie du terminal.");
        d.stop(editor);
        d.say(d.face(TERMINAL, Direction.WEST),
                "The ROM burner then copies the tape onto the ROM card, which goes back into the computer.",
                "Le graveur de ROM copie ensuite la bande sur la carte ROM, qui retourne dans l'ordinateur.");
        d.insert(ModItems.ROM_CARD, COMPUTER);
        plugIn(d);
        d.light(COMPUTER, true);
        d.light(TERMINAL, true);
        d.current(Wire.COPPER, 2, GENERATOR, COMPUTER);
        Shown output = d.screen(d.top(TERMINAL), Pointing.DOWN, "A");
        d.say(d.face(TERMINAL, Direction.WEST),
                "The computer runs: the letter shows up. Click with an empty hand to read, and to type.",
                "L'ordinateur tourne : la lettre s'affiche. Cliquez main vide pour lire, et pour taper.");
        d.stop(output);
        d.tip(d.face(TERMINAL, Direction.WEST),
                "A program goes wrong? The terminal can pause it, run it step by step and show the registers.",
                "Un programme se trompe ? Le terminal le met en pause, l'avance pas à pas et montre les registres.");
    }

    private static void romBurner(Director d) {
        Workshop shop = Workshop.open(d, MachineKind.ROM_BURNER,
                "The ROM burner writes a program into the memory that the computer reads at startup.",
                "Le graveur de ROM écrit un programme dans la mémoire que l'ordinateur lit au démarrage.");
        shop.feed("A ROM card with its 4 chips, and your program tape, which is not consumed.",
                "Une carte ROM munie de ses 4 puces, et votre bande programme, qui n'est pas consommée.",
                ModItems.ROM_CARD, ModItems.PROGRAM_TAPE);
        shop.run();
        shop.deliver(ModItems.ROM_CARD,
                "Put the card in the computer: it keeps the program even without power.",
                "Mettez la carte dans l'ordinateur : elle garde le programme même sans courant.");
        shop.tip("To change the program, just burn the same card again.",
                "Pour changer de programme, regravez simplement la même carte.");
    }

    private static void certification(Director d) {
        d.ponder().setSceneOffsetY(SCREEN_ROOM);
        d.reveal(Direction.UP, COMPUTER);
        d.say(d.top(COMPUTER),
                "Have you designed a processor yourself, gate by gate? This bench proves that it works.",
                "Vous avez dessiné un processeur vous-même, porte par porte ? Ce banc prouve qu'il marche.");
        plugIn(d);
        d.say(d.face(d.at(3, 1, 2), Direction.WEST),
                "Power plug at the back: 24 V, 96 W.",
                "Prise à l'arrière : 24 V, 96 W.");
        d.sayDuring(PonderPalette.WHITE, d.face(COMPUTER, Direction.WEST),
                "Give it the chip or, to save an etching, the logic plan alone.",
                "Donnez-lui la puce ou, pour économiser une gravure, le plan logique seul.",
                () -> d.insert(ModItems.CHIP, COMPUTER));
        d.light(COMPUTER, true);
        Shown current = d.current(Wire.COPPER, 3, GENERATOR, COMPUTER);
        d.smoke(COMPUTER, ParticleTypes.ENCHANT, 100);
        Shown log = d.screen(d.top(COMPUTER), Pointing.DOWN,
                "rv32ui-add ... OK", "rv32ui-beq ... OK", "rv32ui-lw  ... OK", "rv32ui-sra ... OK");
        d.say(d.face(COMPUTER, Direction.WEST),
                "It runs the official RISC-V test programs, and compares every step with a reference.",
                "Il lance les programmes de test officiels de RISC-V, et compare chaque pas à une référence.");
        d.stop(log);
        d.light(COMPUTER, false);
        d.stop(current);
        d.eject(ModItems.CHIP.toStack(), COMPUTER, Direction.NORTH, 140);
        d.tip(d.face(COMPUTER, Direction.WEST),
                "The certificate holds for every chip of this plan and tier. The plan alone is tried at tier 1.",
                "Le certificat vaut pour toutes les puces de ce plan et de ce tier. Le plan seul est essayé au tier 1.");
        d.warn(d.face(COMPUTER, Direction.WEST),
                "If a test fails, the report names the instruction that went wrong.",
                "Si un essai échoue, le rapport nomme l'instruction fautive.");
    }
}
