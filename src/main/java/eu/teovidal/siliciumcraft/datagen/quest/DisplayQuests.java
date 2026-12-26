package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModItems;

/** Les afficheurs : montrer ce que calculent ses portes. */
final class DisplayQuests {

    private DisplayQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("displays", Chapter.Group.SIDE, ModItems.SEVEN_SEGMENT,
                new Words("Displays", "Afficheurs"),
                new Words("Show what your circuits compute", "Montrer ce que calculent vos circuits"),
                List.of(
                        Quest.at(0, 0, "digit", ModItems.SEVEN_SEGMENT).title("One Digit", "Un chiffre")
                                .after("gates.logic", "transistors.led").own(ModItems.SEVEN_SEGMENT)
                                .text("""
                                        A 7-segment display takes 8 LEDs and a resistor. Feed it 12 V and a bus on any
                                        face but the front.

                                        It reads a, b, c, d, e, f, g and the point, from conductor 0. Click it to start
                                        from 8, 16 or 24: a 32-conductor bus drives four digits.

                                        + Displays placed side by side share one power cable and one bus.
                                        """, """
                                        Un afficheur 7 segments demande 8 DEL et une résistance. Donnez-lui 12 V et un
                                        bus par toute face sauf la façade.

                                        Il lit a, b, c, d, e, f, g et le point, à partir du conducteur 0. Cliquez-le
                                        pour partir de 8, 16 ou 24 : un bus de 32 conducteurs pilote quatre chiffres.

                                        + Des afficheurs côte à côte partagent un seul câble d'alimentation et un seul
                                        bus.
                                        """),
                        Quest.at(2.5, 0, "decoder", ModItems.LOGIC_PLAN).title("The Decoder", "Le décodeur")
                                .after("digit").read()
                                .text("""
                                        The display knows nothing about numbers: build the BCD to 7-segment decoder in
                                        the logic editor. Four bits in, seven segments out.

                                        Segments to light, bit 0 being a, in hexadecimal: 0 is 3F, 1 is 06, 2 is 5B,
                                        3 is 4F, 4 is 66, 5 is 6D, 6 is 7D, 7 is 07, 8 is 7F, 9 is 6F.

                                        > A ROM does the same job with the table as its content.

                                        ! A floating or conflicting conductor counts as 0.
                                        """, """
                                        L'afficheur ne connaît pas les nombres : construisez le décodeur BCD vers
                                        7 segments dans l'éditeur logique. Quatre bits en entrée, sept segments en
                                        sortie.

                                        Segments à allumer, le bit 0 étant a, en hexadécimal : 0 vaut 3F, 1 vaut 06,
                                        2 vaut 5B, 3 vaut 4F, 4 vaut 66, 5 vaut 6D, 6 vaut 7D, 7 vaut 07, 8 vaut 7F,
                                        9 vaut 6F.

                                        > Une ROM fait le même travail, avec cette table pour contenu.

                                        ! Un conducteur en l'air ou en conflit vaut 0.
                                        """),
                        Quest.at(5, 0, "matrix", ModItems.LED_MATRIX).title("64 Dots", "64 points")
                                .after("digit").own(ModItems.LED_MATRIX)
                                .text("""
                                        The matrix keeps each of its 8 rows in a latch. On a 16-conductor bus: 0 to 7
                                        the dots of a row, 8 to 10 the row number, 11 write, 12 to 15 the matrix number.

                                        While write is 1, the chosen row copies the data at every tick. At 0, the image
                                        holds. A counter and a ROM on the same board draw a picture in 8 ticks. On separate boards,
                                        each board between them delays the data by a tick.

                                        + Row 0 is at the top, bit 7 on the left.

                                        ! Without power for 1 second, the image is lost.
                                        """, """
                                        La matrice garde chacune de ses 8 lignes dans un verrou. Sur un bus de
                                        16 conducteurs : 0 à 7 les points d'une ligne, 8 à 10 son numéro,
                                        11 l'écriture, 12 à 15 le numéro de la matrice.

                                        Tant que l'écriture vaut 1, la ligne choisie recopie les données à chaque tick.
                                        À 0, l'image reste. Un compteur et une ROM sur la même carte dessinent une image
                                        en 8 ticks. Sur deux cartes, la donnée arrive un tick après.

                                        + La ligne 0 est en haut, le bit 7 à gauche.

                                        ! Sans courant pendant 1 seconde, l'image est perdue.
                                        """),
                        Quest.at(7.5, 0, "wall", ModItems.LED_MATRIX).detour().title("A Screen", "Un écran")
                                .after("matrix").own(ModItems.LED_MATRIX, 4)
                                .text("""
                                        Matrices placed side by side make one screen, without borders. One power cable
                                        and one bus behind any of them serve all.

                                        Click each one to give it its number, from 0 to 15, then pick it with
                                        conductors 12 to 15. Four make 16 by 16 dots.

                                        + Sneak and click to go back one number.
                                        """, """
                                        Des matrices côte à côte forment un seul écran, sans bords. Un câble
                                        d'alimentation et un bus derrière l'une d'elles servent à toutes.

                                        Cliquez chacune pour lui donner son numéro, de 0 à 15, puis choisissez-la avec
                                        les conducteurs 12 à 15. Quatre font 16 points sur 16.

                                        + Accroupi, un clic revient au numéro précédent.
                                        """)));
    }
}
