package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import net.createmod.catnip.math.Pointing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Tutoriels des afficheurs. Les façades regardent au nord : la droite du lecteur est du côté des x faibles. */
final class DisplayTutorials {

    /** Motifs des chiffres 1 à 4. */
    private static final long[] DIGITS = {0x06, 0x5B, 0x4F, 0x66};
    /** Un cœur, ligne 0 en haut dans l'octet de poids faible. */
    private static final long HEART = 0x00_18_3C_7E_FF_FF_66_00L;
    /** Une flèche vers le haut. */
    private static final long ARROW = 0x00_18_18_18_FF_7E_3C_18L;

    private DisplayTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(new Tutorial("seven_segment", TutorialTopic.DESIGN,
                "Digits driven by your gates", "Des chiffres pilotés par vos portes",
                new Stage(7)
                        .put(2, 1, 2, ModBlocks.SEVEN_SEGMENT.get(), Direction.NORTH)
                        .put(3, 1, 2, ModBlocks.SEVEN_SEGMENT.get(), Direction.NORTH)
                        .put(4, 1, 2, ModBlocks.SEVEN_SEGMENT.get(), Direction.NORTH)
                        .put(5, 1, 2, ModBlocks.SEVEN_SEGMENT.get(), Direction.NORTH)
                        .put(4, 1, 3, ModBlocks.BUS_CABLE_32.get())
                        .put(4, 1, 4, ModBlocks.PCB.get(), Direction.NORTH)
                        .fill(2, 1, 3, 2, 1, 4, ModBlocks.COPPER_CABLE.get())
                        .put(2, 1, 5, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH),
                List.of(ModBlocks.SEVEN_SEGMENT), DisplayTutorials::digits),
                new Tutorial("led_matrix", TutorialTopic.DESIGN,
                        "A screen of LED matrices", "Un écran de matrices de DEL",
                        new Stage(7)
                                .put(2, 1, 2, ModBlocks.LED_MATRIX.get(), Direction.NORTH)
                                .put(3, 1, 2, ModBlocks.LED_MATRIX.get(), Direction.NORTH)
                                .put(2, 1, 3, ModBlocks.BUS_CABLE_16.get())
                                .put(2, 1, 4, ModBlocks.PCB.get(), Direction.NORTH)
                                .fill(3, 1, 3, 3, 1, 4, ModBlocks.COPPER_CABLE.get())
                                .put(3, 1, 5, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH),
                        List.of(ModBlocks.LED_MATRIX), DisplayTutorials::matrices));
    }

    private static void digits(Director d) {
        BlockPos units = d.at(2, 1, 2);
        BlockPos left = d.at(5, 1, 2);
        BlockPos board = d.at(4, 1, 4);
        BlockPos generator = d.at(2, 1, 5);
        d.revealBox(Direction.UP, units, left);
        d.say(d.face(units, Direction.NORTH),
                "One block, one digit. Power and bus come in by any face but the front.",
                "Un bloc, un chiffre. Le courant et le bus entrent par toute face sauf la façade.");
        d.reveal(Direction.UP, generator);
        d.light(generator, true);
        d.lay(d.at(2, 1, 4), d.at(2, 1, 3));
        d.say(d.top(units),
                "Displays side by side pass the current on: one cable is enough. 12 V, 9 V at least.",
                "Des afficheurs côte à côte se passent le courant : un câble suffit. 12 V, 9 V au moins.");
        d.reveal(Direction.UP, board);
        d.lay(d.at(4, 1, 3), d.at(4, 1, 3));
        d.current(Wire.BUS, 4, board, d.at(4, 1, 2));
        d.say(d.top(d.at(4, 1, 3)),
                "The bus carries a b c d e f g and the point. A display with no bus of its own uses its neighbour's.",
                "Le bus porte a b c d e f g et le point. Un afficheur sans bus prend celui de ses voisins.");
        for (int i = 0; i < DIGITS.length; i++) {
            d.display(d.at(5 - i, 1, 2), DIGITS[i]);
        }
        d.click(d.face(units, Direction.NORTH), Pointing.RIGHT, null);
        d.say(d.face(units, Direction.NORTH),
                "Click a digit to choose its first conductor: 0, 8, 16 or 24. 32 conductors, 4 digits.",
                "Cliquez un chiffre pour choisir son premier conducteur : 0, 8, 16 ou 24. 32 conducteurs, 4 chiffres.");
        d.say(d.face(left, Direction.NORTH),
                "There is no decoder inside: turning a number into segments is your circuit's job.",
                "Il n'y a pas de décodeur dedans : changer un nombre en segments est le travail de votre circuit.");
    }

    private static void matrices(Director d) {
        BlockPos right = d.at(2, 1, 2);
        BlockPos left = d.at(3, 1, 2);
        BlockPos board = d.at(2, 1, 4);
        BlockPos generator = d.at(3, 1, 5);
        d.revealBox(Direction.UP, right, left);
        d.reveal(Direction.UP, generator);
        d.light(generator, true);
        d.lay(d.at(3, 1, 4), d.at(3, 1, 3));
        d.reveal(Direction.UP, board);
        d.lay(d.at(2, 1, 3), d.at(2, 1, 3));
        d.current(Wire.BUS, 4, board, right);
        d.say(d.face(right, Direction.NORTH),
                "Each matrix keeps its 8 rows. Conductors 0 to 7: the dots. 8 to 10: the row. 11: write.",
                "Chaque matrice garde ses 8 lignes. Conducteurs 0 à 7 : les points. 8 à 10 : la ligne. 11 : écriture.");
        d.display(right, HEART);
        d.say(d.face(right, Direction.NORTH),
                "While write is 1, the chosen row copies the data at every tick. At 0, it holds.",
                "Tant que l'écriture vaut 1, la ligne choisie recopie les données à chaque tick. À 0, elle les garde.");
        d.tip(d.face(right, Direction.NORTH),
                "Keep the counter and the ROM on one board: a second board would delay the data by a tick.",
                "Gardez le compteur et la ROM sur une seule carte : une seconde carte retarderait la donnée d'un tick.");
        d.click(d.face(left, Direction.NORTH), Pointing.RIGHT, null);
        d.display(left, ARROW);
        d.say(d.face(left, Direction.NORTH),
                "Click to number each matrix, 0 to 15: conductors 12 to 15 pick the one that writes.",
                "Cliquez pour numéroter chaque matrice, de 0 à 15 : les conducteurs 12 à 15 choisissent laquelle écrit.");
        d.warn(d.face(left, Direction.NORTH),
                "Without power for 1 second, the image is lost.",
                "Sans courant pendant 1 seconde, l'image est perdue.");
    }
}
