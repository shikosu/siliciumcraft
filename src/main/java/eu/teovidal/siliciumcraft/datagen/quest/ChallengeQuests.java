package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModItems;
import net.minecraft.world.item.Items;

/** La branche facultative des défis notés ({@code docs/17-DEFIS.md}). */
final class ChallengeQuests {

    private ChallengeQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("challenges", Chapter.Group.SIDE, ModItems.CHALLENGE_BENCH,
                new Words("The Challenges", "Les défis"),
                new Words("Sixteen briefs, and a ranking for each measure", "Seize énoncés, et un classement par mesure"),
                List.of(
                Quest.at(0, 0, "bench", ModItems.CHALLENGE_BENCH).title("Challenge Bench", "Le banc de défis")
                        .after("power.multimeter", "boards.plan").own(ModItems.CHALLENGE_BENCH)
                        .text("""
                        It sets problems and marks your answers with real measures. It needs no power, consumes
                        nothing and blocks nothing: this branch is for the pleasure of designing.

                        Each brief gives the names of the inputs and outputs. Write them exactly the same on your plan,
                        in capitals.

                        + Green marks are for beginners, orange ones ask for practice, red ones for patience.
                        """, """
                        Il pose des problèmes et note vos réponses par de vraies mesures. Il se passe de courant, ne
                        consomme rien et ne bloque rien : cette branche est là pour le plaisir de concevoir.

                        Chaque énoncé donne le nom des entrées et des sorties. Écrivez-les à l'identique sur votre
                        plan, en majuscules.

                        + Les défis marqués en vert sont pour débuter, ceux en orange demandent de la pratique, ceux
                        en rouge de la patience.
                        """),
                Quest.at(2.5, 0, "first", ModItems.SCHEMATIC_PLAN).milestone()
                        .title("Two Resistors", "Deux résistances")
                        .after("bench").achieve("challenge_passed")
                        .text("""
                        Start with the voltage divider: 2.5 V from 5 V, even when the load draws 0.5 mA. Any 5 V
                        technology will do.

                        Equal resistors give half the supply, as long as nothing is connected. The load pulls OUT down:
                        the smaller the resistors, the less it falls, and the more they consume.

                        + A failure names the case: what the bench applied, what it expected, what it got. Correct the
                        plan and come back.
                        """, """
                        Commencez par le pont diviseur : 2,5 V à partir de 5 V, même quand la charge prend 0,5 mA.
                        N'importe quelle technologie en 5 V convient.

                        Deux résistances égales donnent la moitié de l'alimentation, tant que rien n'est branché. La
                        charge tire OUT vers le bas : plus les résistances sont petites, moins il descend, et plus
                        elles consomment.

                        + Un échec nomme le cas : ce que le banc a appliqué, ce qu'il attendait, ce qu'il a lu.
                        Corrigez le plan et revenez.
                        """),
                Quest.at(5, 0, "measures", ModItems.MULTIMETER).title("No Overall Mark", "Pas de note globale")
                        .after("first").read()
                        .text("""
                        A circuit is never simply better: it has fewer parts, or it is faster, or it consumes less. Each
                        measure therefore has its own record and its own ranking.

                        You can hold the three first places with three different circuits. Equal values share a rank.

                        ! A circuit another player has already submitted counts for you, but never enters the ranking.
                        Moving the parts around on the sheet does not make it a new one.
                        """, """
                        Un circuit n'est jamais meilleur tout court : il a moins de pièces, ou il va plus vite, ou il
                        consomme moins. Chaque mesure a donc son record et son classement.

                        Vous pouvez tenir les trois premières places avec trois circuits différents. Deux valeurs
                        égales ont le même rang.

                        ! Un circuit déjà présenté par un autre joueur compte pour vous, mais n'entre jamais au
                        classement. Déplacer les pièces sur la feuille n'en fait pas un nouveau.
                        """),
                Quest.at(5, 2, "logic", ModItems.LOGIC_PLAN).detour()
                        .title("Gates Are Counted in Transistors", "Les portes se comptent en transistors")
                        .after("first", "gates.logic").read()
                        .text("""
                        For a logic plan, the bench adds up the transistors of every gate and follows the slowest path,
                        with the delays you measured the day you invented them.

                        A NAND has 4 transistors, an AND 6. Rewriting a formula with NANDs alone often saves a third of
                        the circuit.

                        + To go faster, invent a better gate: the ranking goes back to your very first bench.
                        """, """
                        Pour un plan logique, le banc additionne les transistors de chaque porte et suit le chemin le
                        plus lent, avec les retards mesurés le jour de vos inventions.

                        Une NON-ET a 4 transistors, un ET en a 6. Récrire une formule avec des NON-ET seules fait
                        souvent gagner un tiers du circuit.

                        + Pour aller plus vite, inventez une meilleure porte : le classement remonte jusqu'à votre
                        tout premier banc de test.
                        """),
                Quest.at(7.5, 0, "reference", Items.TARGET).milestone()
                        .title("Better Than the Book", "Mieux que le corrigé")
                        .after("measures").achieve("reference_beaten")
                        .text("""
                        Each challenge comes with the measures of a reference circuit. It is correct and ordinary: a
                        textbook would print it.

                        Beat it on one measure, whichever you like. The bench never shows the circuit, only its
                        numbers.
                        """, """
                        Chaque défi donne les mesures d'un circuit de référence. Il est juste et ordinaire : c'est
                        celui qu'imprimerait un manuel.

                        Battez-le sur une mesure, celle que vous voulez. Le banc ne montre jamais ce circuit, seulement
                        ses nombres.
                        """),
                Quest.at(10, 0, "all", Items.DIAMOND).milestone()
                        .title("Nothing Left to Prove", "Plus rien à prouver")
                        .after("reference").achieve("all_challenges")
                        .text("""
                        A 1 kHz oscillator that ignores its battery, a filter that keeps a single note, a receiver that
                        reads bytes on one wire, the arithmetic unit of a processor.

                        Pass all sixteen. After that, only the other players of the server can still surprise you.
                        """, """
                        Un oscillateur à 1 kHz qui ignore sa pile, un filtre qui ne garde qu'une note, un récepteur qui
                        lit des octets sur un seul fil, l'unité de calcul d'un processeur.

                        Réussissez les seize. Après cela, seuls les autres joueurs du serveur pourront encore vous
                        surprendre.
                        """)));
    }
}
