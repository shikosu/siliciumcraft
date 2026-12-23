package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModItems;

/** Ère 2 : les tubes, un détour que rien n'impose. */
final class TubeQuests {

    private TubeQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("tubes", Chapter.Group.ERAS, ModItems.TRIODE,
                new Words("2. Vacuum Tubes", "2. Les tubes à vide"),
                new Words("The first amplifier (optional)", "Le premier amplificateur (facultatif)"),
                List.of(
                Quest.at(0, 0, "pump", ModItems.VACUUM_PUMP).title("Vacuum Pump", "La pompe à vide")
                        .after("power.lamp").own(ModItems.VACUUM_PUMP).socket(MachineKind.VACUUM_PUMP)
                        .text("""
                        It empties a glass bulb and seals it. With no air left, electrons can fly from one wire to
                        another.

                        Like the coil winder, it wants 12 V.
                        """, """
                        Elle vide une ampoule de verre et la scelle. Sans air, des électrons peuvent voler d'un fil à
                        l'autre.

                        Comme la bobineuse, elle veut du 12 V.
                        """),
                Quest.at(2, 0, "diode", ModItems.VACUUM_DIODE).title("Vacuum Diode", "La diode à vide")
                        .after("pump").own(ModItems.VACUUM_DIODE)
                        .text("""
                        A glass bottle, an iron nugget for the anode, a coal for the filament and a wire.

                        Only the hot filament gives off electrons, so current flows one way only.
                        """, """
                        Une fiole, une pépite de fer pour l'anode, un charbon pour le filament et un fil.

                        Seul le filament chaud libère des électrons : le courant ne passe donc que dans un sens.
                        """),
                Quest.at(4, 0, "triode", ModItems.TRIODE).title("The Third Electrode", "La troisième électrode")
                        .after("diode").own(ModItems.TUBE_GRID).own(ModItems.TRIODE)
                        .text("""
                        Add a grid between the two, and a small voltage on it commands a large current. The triode
                        amplifies.

                        ! Put the grid in first. Otherwise the pump starts at once and makes a diode.
                        """, """
                        Ajoutez une grille entre les deux, et une petite tension sur elle commande un gros courant.
                        La triode amplifie.

                        ! Mettez la grille en premier. Sinon, la pompe démarre aussitôt et fait une diode.
                        """),
                Quest.at(6.5, 0, "warm", ModItems.TRIODE).milestone().title("Warming Up", "Laisser chauffer")
                        .after("triode", "boards.running").achieve("tubes_warm")
                        .text("""
                        Choose the Tubes technology: the board makes its own 250 V from the 12 V of the grid, and
                        heats the filaments.

                        To begin, a follower: VCC on the anode, an input A on the grid, and on the cathode an output
                        Y with a 2.2 kΩ resistor to ground. Y follows A.

                        A board just powered says nothing. Give it about ten seconds: tubes have to warm up.
                        """, """
                        Choisissez la technologie Tubes : la carte fabrique elle-même 250 V à partir du 12 V du
                        réseau, et chauffe les filaments.

                        Pour commencer, un suiveur : VCC sur l'anode, une entrée A sur la grille, et sur la cathode
                        une sortie Y avec une résistance de 2,2 kΩ vers la masse. Y suit A.

                        Une carte qu'on vient d'alimenter reste muette. Laissez-lui une dizaine de secondes : les
                        tubes doivent chauffer.
                        """)));
    }
}
