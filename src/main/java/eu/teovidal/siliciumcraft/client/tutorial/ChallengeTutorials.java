package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.client.tutorial.Director.Shown;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialCircuits.HalfAdder;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Tutoriel du banc de défis ({@code docs/17-DEFIS.md}). */
final class ChallengeTutorials {

    /** Le banc est à gauche ; ce qu'il affiche vient à sa droite, et les textes dessous. */
    private static final BlockPos BENCH = new BlockPos(4, 1, 2);
    private static final Vec3 SHEET = new Vec3(4, 1.2, 2.5);
    private static final Vec3 CAPTION = new Vec3(2.5, 1, 0.5);
    private static final int TICKS_PER_ROW = 18;

    private ChallengeTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(new Tutorial("challenge_bench", TutorialTopic.DESIGN,
                "Taking up a challenge", "Relever un défi",
                new Stage(5).put(BENCH.getX(), 1, BENCH.getZ(), ModBlocks.CHALLENGE_BENCH.get(), Direction.NORTH),
                List.of(ModBlocks.CHALLENGE_BENCH), ChallengeTutorials::challenge));
    }

    private static void challenge(Director d) {
        d.reveal(Direction.UP, BENCH);
        d.click(d.top(BENCH), Pointing.DOWN, null);
        d.say(d.face(BENCH, Direction.WEST),
                "The challenge bench sets 16 problems, from two resistors to a processor's arithmetic unit. No power needed.",
                "Le banc de défis pose 16 problèmes, de deux résistances à l'unité de calcul d'un processeur. Sans courant.");
        Shown sheet = d.draw(SHEET, Pointing.LEFT, HalfAdder.drawing());
        d.say(CAPTION,
                "Read the brief, then draw your answer at a workbench. Port names must match the brief exactly.",
                "Lisez l'énoncé, puis dessinez votre réponse à l'établi. Les noms des ports sont ceux de l'énoncé.");
        d.stop(sheet);
        d.click(d.top(BENCH), Pointing.DOWN, ModItems.LOGIC_PLAN);
        Shown table = d.table(SHEET, Pointing.LEFT, List.of("A", "B", "S", "C"),
                List.of(List.of("0", "0", "0", "0"), List.of("0", "1", "1", "0"), List.of("1", "0", "1", "0"),
                        List.of("1", "1", "0", "1")), TICKS_PER_ROW);
        d.say(CAPTION,
                "Come back with the plan on you, choose it and try it. Nothing is consumed, neither plan nor parts.",
                "Revenez avec le plan sur vous, choisissez-le et essayez. Rien n'est consommé, ni plan ni pièces.");
        d.say(CAPTION,
                "If one case fails, the bench shows it: what it applied, what it expected, what it got.",
                "Si un cas échoue, le banc le montre : ce qu'il a appliqué, ce qu'il attendait, ce qu'il a lu.");
        d.stop(table);
        // Des noms et des nombres : la même image dans toutes les langues.
        Shown ranking = d.screen(SHEET, Pointing.LEFT, "1. Ada       44", "2. Grace     50", "2. Alan      50",
                "4. Hedy      62");
        d.say(CAPTION,
                "Passed: each measure has its own ranking. The smallest circuit and the fastest can both be first.",
                "Réussi : chaque mesure a son classement. Le plus petit circuit et le plus rapide y sont premiers.");
        d.tip(CAPTION,
                "A circuit someone else already submitted counts for you, but does not enter the ranking.",
                "Un circuit déjà présenté par quelqu'un d'autre compte pour vous, mais n'entre pas au classement.");
        d.stop(ranking);
    }
}
