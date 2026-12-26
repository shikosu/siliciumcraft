package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialCircuits.HalfAdder;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialCircuits.Inverter;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Tutoriels de la conception : dessiner, inventer, assembler ({@code docs/05} et {@code docs/06}). */
final class DesignTutorials {

    /** L'établi est à gauche ; sa feuille s'affiche à sa droite, et les textes dessous. */
    private static final BlockPos BENCH = new BlockPos(4, 1, 2);
    private static final Vec3 SHEET = new Vec3(4, 1.2, 2.5);
    private static final Vec3 CAPTION = new Vec3(2.5, 1, 0.5);
    private static final int TICKS_PER_ROW = 18;

    private DesignTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(
                new Tutorial("electronic_workbench", TutorialTopic.DESIGN,
                        "Drawing a circuit", "Dessiner un circuit",
                        stage(ModBlocks.ELECTRONIC_WORKBENCH.get()),
                        List.of(ModBlocks.ELECTRONIC_WORKBENCH, ModItems.SCHEMATIC_PLAN),
                        DesignTutorials::electronicWorkbench),
                new Tutorial("test_bench", TutorialTopic.DESIGN,
                        "Inventing a logic gate", "Inventer une porte logique",
                        stage(ModBlocks.TEST_BENCH.get()),
                        List.of(ModBlocks.TEST_BENCH, ModItems.INVENTION_SHEET, ModItems.SCHEMATIC_PLAN),
                        DesignTutorials::testBench),
                new Tutorial("logic_workbench", TutorialTopic.DESIGN,
                        "Assembling logic gates", "Assembler des portes logiques",
                        stage(ModBlocks.LOGIC_WORKBENCH.get()),
                        List.of(ModBlocks.LOGIC_WORKBENCH, ModItems.LOGIC_PLAN, ModItems.MACRO_PLAN),
                        DesignTutorials::logicWorkbench));
    }

    private static Stage stage(Block bench) {
        return new Stage(5).put(BENCH.getX(), 1, BENCH.getZ(), bench, Direction.NORTH);
    }

    private static void electronicWorkbench(Director d) {
        d.reveal(Direction.UP, BENCH);
        d.click(d.top(BENCH), Pointing.DOWN, ModItems.SCHEMATIC_PLAN);
        d.say(d.face(BENCH, Direction.WEST),
                "Hold an electronic plan and click the workbench: the circuit editor opens.",
                "Tenez un plan électronique et cliquez sur l'établi : l'éditeur de circuits s'ouvre.");
        Shown sheet = d.draw(SHEET, Pointing.LEFT, Inverter.drawing());
        d.say(CAPTION,
                "Click to place a part, then click its pins to wire it. Drawing is free: nothing is consumed.",
                "Cliquez pour poser un composant, puis sur ses broches pour câbler. Dessiner est gratuit.");
        d.drive(sheet, "Y");
        d.say(CAPTION,
                "The simulator runs live. Here input A is at 0 V: the top transistor pulls Y up to 5 V.",
                "Le simulateur tourne en direct. Ici, l'entrée A est à 0 V : le transistor du haut tire Y à 5 V.");
        d.drive(sheet, "A");
        d.say(CAPTION,
                "A at 5 V: the bottom one conducts, and Y falls to 0 V. This circuit is an inverter.",
                "A à 5 V : celui du bas conduit, et Y tombe à 0 V. Ce circuit est un inverseur.");
        d.tip(CAPTION,
                "Press P to place a probe: it reads the voltage of a wire.",
                "Appuyez sur P pour poser une sonde : elle mesure la tension d'un fil.");
        d.tip(CAPTION,
                "Tabs under the sheet show it over time (Scope), by frequency (Bode), or as a DC curve (Curves).",
                "Sous la feuille, des onglets la montrent dans le temps (Oscillo), en fréquence (Bode) ou en courbe.");
        d.stop(sheet);
    }

    private static void testBench(Director d) {
        d.reveal(Direction.UP, BENCH);
        d.click(d.top(BENCH), Pointing.DOWN, ModItems.SCHEMATIC_PLAN);
        d.say(d.face(BENCH, Direction.WEST),
                "The test bench turns your circuit into a logic gate. Hold its plan and click.",
                "Le banc de test fait de votre circuit une porte logique. Tenez son plan et cliquez.");
        d.say(d.face(BENCH, Direction.WEST),
                "Carry the parts of the circuit with you: the bench checks them, but does not consume them.",
                "Ayez sur vous les composants du circuit : le banc les vérifie, mais ne les consomme pas.");
        Shown table = d.table(SHEET, Pointing.LEFT, List.of("A", "B", "Y"),
                List.of(List.of("0", "0", "1"), List.of("0", "1", "1"), List.of("1", "0", "1"),
                        List.of("1", "1", "0")), TICKS_PER_ROW);
        d.say(CAPTION,
                "It tries every combination of inputs, and recognizes the gate: here, a NAND.",
                "Il essaie toutes les combinaisons d'entrées, et reconnaît la porte : ici, une NON-ET.");
        d.say(CAPTION,
                "It also measures the delay, the power and the noise margins. Your gate keeps them everywhere.",
                "Il mesure aussi le retard, la puissance et les marges de bruit. Votre porte les garde partout.");
        d.stop(table);
        d.eject(ModItems.INVENTION_SHEET.toStack(), BENCH, Direction.WEST, 150);
        d.tip(d.face(BENCH, Direction.WEST).add(-1, 0, 0),
                "Passed: the gate is yours, with its invention sheet. Lend it to teach the gate to someone.",
                "Réussi : la porte est à vous, avec sa fiche d'invention. Prêtez-la pour l'apprendre à quelqu'un.");
    }

    private static void logicWorkbench(Director d) {
        d.reveal(Direction.UP, BENCH);
        d.click(d.top(BENCH), Pointing.DOWN, ModItems.LOGIC_PLAN);
        d.say(d.face(BENCH, Direction.WEST),
                "Hold a logic plan and click: this editor assembles the gates you have invented.",
                "Tenez un plan logique et cliquez : cet éditeur assemble les portes que vous avez inventées.");
        Shown sheet = d.draw(SHEET, Pointing.LEFT, HalfAdder.drawing());
        d.say(CAPTION,
                "An XOR and an AND make a half adder: S is the sum, C the carry.",
                "Un OU exclusif et un ET font un demi-additionneur : S est la somme, C la retenue.");
        d.sayDuring(PonderPalette.WHITE, CAPTION,
                "Orange is 1, blue is 0. One plus zero makes one: S lights up.",
                "Orange vaut 1, bleu vaut 0. Un plus zéro font un : S s'allume.",
                () -> d.drive(sheet, "A", "S"));
        d.sayDuring(PonderPalette.WHITE, CAPTION,
                "One plus one makes two, written 10 in binary: S goes out, and the carry C lights up.",
                "Un plus un font deux, qui s'écrit 10 en binaire : S s'éteint, et la retenue C s'allume.",
                () -> d.drive(sheet, "A", "B", "C"));
        d.tip(CAPTION,
                "Turn a sheet into a sub-circuit to reuse it: from one adder to a whole processor.",
                "Faites d'une feuille un sous-circuit pour la réutiliser : d'un additionneur à un processeur.");
        d.stop(sheet);
        d.click(d.top(BENCH), Pointing.DOWN, ModItems.MACRO_PLAN);
        d.say(d.face(BENCH, Direction.WEST),
                "A chip plan used here gets a ready-made chip, such as a memory, once you know the gates it needs.",
                "Un plan de puce utilisé ici reçoit une puce toute faite, une mémoire par exemple, si vous avez ses portes.");
    }
}
