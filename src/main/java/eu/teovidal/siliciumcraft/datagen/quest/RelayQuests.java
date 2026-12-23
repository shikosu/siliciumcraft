package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.registry.ModItems;

/** Ère 1 : bobines, relais, et ce qu'ils apportent au réseau électrique. */
final class RelayQuests {

    private RelayQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("relays", Chapter.Group.ERAS, ModItems.RELAY,
                new Words("1. Relays", "1. Les relais"),
                new Words("A switch moved by a coil", "Un interrupteur actionné par une bobine"),
                List.of(
                Quest.at(0, 0, "winder", ModItems.COIL_WINDER).title("Coil Winder", "La bobineuse")
                        .after("power.lamp").own(ModItems.COIL_WINDER).socket(MachineKind.COIL_WINDER)
                        .text("""
                        Wire wound around iron becomes an electromagnet. This machine makes the three wound parts of
                        the mod.

                        ! It wants 12 V, not 24. Keep it on the line of the lamps, or give it its own source.
                        """, """
                        Du fil enroulé autour de fer devient un électroaimant. Cette machine fait les trois
                        composants bobinés du mod.

                        ! Elle veut du 12 V, pas du 24. Laissez-la sur la ligne des lampes, ou donnez-lui sa propre
                        source.
                        """),
                Quest.at(2, -1.5, "inductor", ModItems.INDUCTOR).title("Inductor", "La bobine")
                        .after("winder").own(ModItems.INDUCTOR, 2)
                        .text("""
                        One iron nugget and 2 wires give 2 inductors.

                        An inductor resists changes of current: u = L × di/dt. It smooths, filters, and makes
                        oscillators.
                        """, """
                        Une pépite de fer et 2 fils donnent 2 bobines.

                        Une bobine s'oppose aux variations du courant : u = L × di/dt. Elle lisse, elle filtre, et
                        elle fait osciller.
                        """),
                Quest.at(2, 0, "relay", ModItems.RELAY).title("Relay", "Le relais")
                        .after("winder").own(ModItems.RELAY, 2)
                        .text("""
                        One iron ingot, 4 wires and a gold nugget for the contacts give 2 relays.

                        ! Put the gold in first. Without it, the machine starts winding a transformer.

                        A relay has a coil, A1 and A2, and a contact: COM touches NC at rest, and NO when the coil
                        pulls.
                        """, """
                        Un lingot de fer, 4 fils et une pépite d'or pour les contacts donnent 2 relais.

                        ! Mettez l'or en premier. Sans lui, la machine commence un transformateur.

                        Un relais a une bobine, A1 et A2, et un contact : COM touche NC au repos, et NO quand la
                        bobine attire.
                        """),
                Quest.at(2, 1.5, "transformer", ModItems.TRANSFORMER).title("Transformer", "Le transformateur")
                        .after("winder").own(ModItems.TRANSFORMER)
                        .text("""
                        One iron ingot and 8 wires. Two coils share the same iron: a changing current in one creates
                        a voltage in the other.

                        It does nothing with a steady current. Something has to make the current vary.
                        """, """
                        Un lingot de fer et 8 fils. Deux bobines se partagent le même fer : un courant variable dans
                        l'une crée une tension dans l'autre.

                        Avec un courant continu, il ne fait rien. Il faut quelque chose qui fasse varier le courant.
                        """),
                Quest.at(4.5, 0, "click", ModItems.RELAY).milestone().title("Click-Clack", "Clic-clac")
                        .after("relay", "boards.running").achieve("relay_click")
                        .text("""
                        In the electronics editor, choose the Relay technology: the board then gets the grid voltage
                        as it is.

                        Wire an input A to A1 and the ground to A2. Wire VCC to COM and NO to an output Y. Solder,
                        place, power with 12 V, and send redstone into A: click.

                        About 12 mA in the coil command up to 1 A in the contact, and no wire joins the two. That
                        is the whole point of a relay.
                        """, """
                        Dans l'éditeur électronique, choisissez la technologie Relais : la carte reçoit alors la
                        tension du réseau telle quelle.

                        Reliez une entrée A à A1 et la masse à A2. Reliez VCC à COM et NO à une sortie Y. Soudez,
                        posez, alimentez en 12 V, et envoyez de la redstone dans A : clic.

                        Environ 12 mA dans la bobine commandent jusqu'à 1 A dans le contact, et aucun fil ne relie
                        les deux. C'est tout l'intérêt d'un relais.
                        """),
                Quest.at(6.5, 0, "buzzer", ModItems.BUZZER).detour().title("A Bell", "Une sonnette")
                        .after("click", "inductor").own(ModItems.BUZZER)
                        .text("""
                        Feed the coil through its own contact: VCC to COM, NC to A1, A2 to ground. The coil pulls,
                        cuts itself off, falls back and starts again, hundreds of times a second.

                        Put a buzzer across the coil: you hear it. You have just made your first oscillator.
                        """, """
                        Alimentez la bobine à travers son propre contact : VCC sur COM, NC sur A1, A2 à la masse. La
                        bobine attire, se coupe elle-même, retombe et recommence, des centaines de fois par seconde.

                        Mettez un buzzer aux bornes de la bobine : vous l'entendez. Voilà votre premier oscillateur.
                        """),
                Quest.at(4.5, -2, "breaker", ModItems.CIRCUIT_BREAKER).detour()
                        .title("Better Tripped Than Melted", "Couper plutôt que fondre")
                        .after("inductor").own(ModItems.CIRCUIT_BREAKER)
                        .text("""
                        Placed in series on a line, it cuts before the cable melts: slowly on an overload, at once on
                        a short circuit.

                        Sneak and click with an empty hand to set it: 16 A or less for copper cable, up to 32 A for
                        power cable.
                        """, """
                        Posé en série sur une ligne, il coupe avant que le câble ne fonde : lentement sur une
                        surcharge, tout de suite sur un court-circuit.

                        Accroupi et main vide, cliquez pour le régler : 16 A au plus sur du câble de cuivre, jusqu'à
                        32 A sur du câble de puissance.
                        """),
                Quest.at(4.5, 2, "battery", ModItems.LEAD_BATTERY).detour()
                        .title("Rainy-Day Volts", "Garder une réserve")
                        .after("relay", "transformer").own(ModItems.LEAD_BATTERY)
                        .text("""
                        It charges while the source holds, and takes over when the fuel runs out. Full, it holds the
                        energy of 20 coals.

                        Click it to match the voltage of the line: 12, 24 or 48 V.
                        """, """
                        Il se charge tant que la source tient, et prend le relais quand le combustible manque. Plein,
                        il contient l'énergie de 20 charbons.

                        Cliquez dessus pour l'accorder à la tension de la ligne : 12, 24 ou 48 V.
                        """),
                Quest.at(4.5, 3.5, "contactor", ModItems.CONTACTOR).detour()
                        .title("Power Contactor", "Le contacteur")
                        .after("relay").own(ModItems.CONTACTOR)
                        .text("""
                        A big relay for cables: a redstone signal closes the line, no signal opens it.

                        A lever, a sensor or one of your boards can now start and stop a whole workshop.
                        """, """
                        Un gros relais pour les câbles : un signal de redstone ferme la ligne, son absence l'ouvre.

                        Un levier, un capteur ou l'une de vos cartes peut maintenant démarrer et arrêter tout un
                        atelier.
                        """)));
    }
}
