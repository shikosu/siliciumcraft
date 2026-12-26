package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

import eu.teovidal.siliciumcraft.registry.ModItems;

/** La branche facultative : un synthé modulaire ({@code docs/15} et {@code 16}). */
final class SynthQuests {

    private SynthQuests() {
        // Classe utilitaire : pas d'instance.
    }

    static Chapter chapter() {
        return new Chapter("synth", Chapter.Group.SIDE, ModItems.AUDIO_RACK,
                new Words("The Modular Synth", "Le synthé modulaire"),
                new Words("Build the modules, then make them sing", "Fabriquez les modules, faites-les chanter"),
                List.of(
                Quest.at(0, -1, "sound", ModItems.SPEAKER).title("Ears and Plugs", "Des oreilles et des prises")
                        .after("relays.inductor").own(ModItems.SPEAKER).own(ModItems.JACK, 2)
                        .text("""
                        A synthesizer makes sound out of voltages. This branch is optional: nothing else in the mod
                        needs it.

                        A speaker is a coil that moves a membrane: one inductor, one iron ingot and one paper.

                        A jack is a plug that links two modules: one copper wire, one iron nugget and one paper give 2.
                        """, """
                        Un synthétiseur fait du son avec des tensions. Cette branche est facultative : rien d'autre
                        dans le mod n'en dépend.

                        Un haut-parleur est un électroaimant qui remue une membrane : une bobine, un lingot de fer et
                        un papier.

                        Un jack est la prise qui relie deux modules : un fil de cuivre, une pépite de fer et un papier
                        en donnent 2.
                        """),
                Quest.at(0, 1, "foil", ModItems.CAPACITOR_POLARIZED).title("Aluminium Foil", "Des feuilles d'aluminium")
                        .after("transistors.arc").own(ModItems.ALUMINIUM_INGOT).own(ModItems.CAPACITOR_POLARIZED, 4)
                        .text("""
                        Clay holds aluminium. In the arc furnace, 2 clay balls and 3 coals give one aluminium ingot.

                        Rolled thin, with a blotting paper between, it makes a polarised capacitor: large values in a
                        small can. One ingot, one paper and one copper wire give 4.

                        ! It has a direction: the + pin must be the higher one. Reversed, it lets current through,
                        heats and bursts. Above its rated voltage, it dies too.
                        """, """
                        L'argile contient de l'aluminium. Au four à arc, 2 mottes d'argile et 3 charbons donnent un
                        lingot d'aluminium.

                        En feuilles minces, avec un buvard entre elles, il fait un condensateur polarisé : une grande
                        valeur dans un petit boîtier. Un lingot, un papier et un fil de cuivre en donnent 4.

                        ! Il a un sens : la broche + doit être la plus haute. À l'envers, il laisse passer le courant,
                        chauffe et claque. Au-delà de sa tension, il meurt aussi.
                        """),
                Quest.at(2, 0, "listen", ModItems.SCHEMATIC_PLAN).title("Hear Your Circuit", "Écoutez votre circuit")
                        .after("sound", "foil", "transistors.npn").read()
                        .text("""
                        In the electronics editor, choose the technology Audio: the board then has two supplies, VCC at
                        +12 V and VEE at -12 V.

                        The button Listen computes 3 s of your circuit, then plays them: the speaker, else the output
                        jack, else the selected channel. A speaker takes 1 W at most.

                        Modules speak in volts. Audio: -5 to +5 V. Pitch: 1 V per octave, 0 V is middle C. Control:
                        0 to 5 V. Gate: 0 or 5 V.
                        """, """
                        Dans l'éditeur électronique, choisissez la technologie Audio : la carte a alors deux
                        alimentations, VCC à +12 V et VEE à -12 V.

                        Le bouton Écouter calcule 3 s de votre circuit puis les joue : le haut-parleur, sinon le jack
                        de sortie, sinon la voie choisie. Un haut-parleur supporte 1 W au plus.

                        Les modules parlent en volts. Audio : -5 à +5 V. Hauteur : 1 V par octave, 0 V est le do du
                        milieu. Commande : 0 à 5 V. Porte : 0 ou 5 V.
                        """),
                Quest.at(4, 2, "jfet", ModItems.JFET_N).detour().title("JFET", "Le JFET")
                        .after("listen", "transistors.furnace").own(ModItems.JFET_N, 4)
                        .text("""
                        A JFET conducts with its gate at 0 V. Pull the gate 2 V below the source and it is off. It
                        serves as a switch, a current source or a variable resistor.

                        In the diffusion furnace, from top to bottom: bone meal, bone meal, clay, with one silicon and
                        3 wires, give 4 N-channel JFETs. Clay, clay, bone meal give 4 P-channel ones.
                        """, """
                        Un JFET conduit avec sa grille à 0 V. Tirez la grille 2 V sous la source, et il se bloque. Il
                        sert d'interrupteur, de source de courant ou de résistance variable.

                        Au four à diffusion, de haut en bas : poudre d'os, poudre d'os, argile, avec un silicium et
                        3 fils, donnent 4 JFET à canal N. Argile, argile, poudre d'os donnent 4 JFET à canal P.
                        """),
                Quest.at(4, 0, "chips", ModItems.OTA).title("Two Audio Chips", "Deux puces pour le son")
                        .after("listen", "chips.macro").own(ModItems.OP_AMP_AUDIO).own(ModItems.OTA)
                        .text("""
                        The audio op-amp is fast and quiet on its inputs. The OTA gives a current, and another current
                        sets its gain: it makes filters, oscillators and volume controls.

                        Both are chips. Invent a gate made of bipolar transistors: their chip plans open up. Then
                        follow the chip chain: masks, wafer layers, tester, package.

                        + These chips are tiny: a wafer holds 64 of them, and the tester waits for 64 packages.
                        """, """
                        L'AOP audio est rapide et ne perturbe presque pas ses entrées. L'OTA donne un courant, et un
                        autre courant règle son gain : il fait des filtres, des oscillateurs et des volumes commandés.

                        Ce sont des puces. Inventez une porte à transistors bipolaires : leurs plans de puce s'ouvrent.
                        Suivez ensuite la chaîne des puces : masques, couches du wafer, testeur, boîtier.

                        + Ces puces sont minuscules : un wafer en porte 64, et le testeur attend 64 boîtiers.
                        """).linkTo("chips.analog"),
                Quest.at(6, 0, "module", ModItems.INVENTION_SHEET).milestone()
                        .title("Invent a Module", "Inventer un module")
                        .after("chips").achieve("synth_module")
                        .text("""
                        Draw an Audio schematic with a ground and jacks. Set each jack: input or output, and its Signal.
                        One output, and one input per signal at most. Then click the test bench with the plan.

                        Jacks name the module. Oscillator: at most a pitch input, audio out. Filter: audio in, pitch or
                        control optional, audio out. Amplifier: audio and control in, audio out. Envelope: gate in,
                        control out. Percussion: gate in, control (accent) and pitch optional, audio out.

                        + Have the components on you: the bench does not use them up. It gives a sheet with the
                        measurements, or says what to fix.

                        > To begin, take the Simple oscillator: an empty Audio sheet offers Example circuits. It needs
                        only one audio op-amp, 5 resistors, one capacitor and one jack.
                        """, """
                        Dessinez un schéma Audio avec une masse et des jacks. Réglez chaque jack : entrée ou sortie, et
                        son Signal. Une sortie, et au plus une entrée par signal. Puis cliquez le banc de test avec le
                        plan.

                        Les jacks disent le module. Oscillateur : au plus une entrée hauteur, sortie audio. Filtre :
                        entrée audio, hauteur ou commande au choix, sortie audio. Ampli : audio et commande, sortie
                        audio. Enveloppe : porte en entrée, commande en sortie. Percussion : porte en entrée, commande
                        (accent) et hauteur au choix, sortie audio.

                        + Ayez les composants sur vous : le banc ne les consomme pas. Il donne une fiche avec les
                        mesures, ou dit quoi corriger.

                        > Pour commencer, prenez l'Oscillateur simple : une feuille Audio vide propose des Montages
                        d'exemple. Il ne demande qu'un AOP audio, 5 résistances, un condensateur et un jack.
                        """).linkTo("gates.bench"),
                Quest.at(8, 0, "rack", ModItems.RACK_MODULE).title("The Rack", "Le rack")
                        .after("module", "boards.running", "relays.transformer").own(ModItems.AUDIO_RACK).own(ModItems.RACK_MODULE)
                        .text("""
                        Make a board from the same plan with your four machines. In a crafting grid, join the board, the
                        sheet and an iron or aluminium ingot: here is a module. The sheet is given back.

                        The rack takes 6 iron ingots, a jack, an op-amp of either kind and a transformer. It holds
                        8 modules: click a free slot with a module in hand.

                        + To take one out, sneak and click it with an empty hand.
                        """, """
                        Faites une carte du même plan avec vos quatre machines. Dans la grille de fabrication,
                        réunissez la carte, la fiche et un lingot de fer ou d'aluminium : voici un module. La fiche
                        vous est rendue.

                        Le rack demande 6 lingots de fer, un jack, un AOP, audio ou non, et un transformateur. Il
                        loge 8 modules : cliquez un emplacement libre, module en main.

                        + Pour en retirer un, accroupissez-vous et cliquez-le, main vide.
                        """),
                Quest.at(10, 0, "first_sound", ModItems.AUDIO_SPEAKER).milestone()
                        .title("First Sound", "Le premier son")
                        .after("rack").own(ModItems.AUDIO_SPEAKER).own(ModItems.AUDIO_CABLE).achieve("synth_rack")
                        .text("""
                        Power the rack from the back, from 9 to 24 V. Link a speaker block with the audio cable: click one
                        block, then the other. 16 blocks at most, 4 speakers per rack.

                        Open the front panel. Drag a cord from a module output to the OUT jack. An oscillator plays at
                        once.

                        + The sound carries 24 blocks. It follows the Jukebox/Note Blocks volume.

                        ! All modules share 12 W. Beyond that, the rack goes silent.
                        """, """
                        Alimentez le rack par l'arrière, de 9 à 24 V. Reliez un bloc haut-parleur avec le câble
                        audio : cliquez un bloc, puis l'autre. 16 blocs au plus, 4 haut-parleurs par rack.

                        Ouvrez la façade. Tirez un cordon d'une sortie de module à la prise SORTIE. Un oscillateur
                        joue aussitôt.

                        + Le son porte à 24 blocs. Il suit le volume des blocs musicaux.

                        ! Les modules se partagent 12 W. Au-delà, le rack se tait.
                        """),
                Quest.at(12, 0, "voice", ModItems.PCB).title("A Full Voice", "Une voix complète")
                        .after("first_sound").own(ModItems.RACK_MODULE, 4)
                        .text("""
                        VCO, VCF, VCA, envelope: patch them in this order, and the envelope to the VCA control.

                        VCO: an OTA charges 3.9 nF, an op-amp reverses it at each limit. Two PNP give 1 V per octave.
                        VCF: two OTAs, each charging 470 pF. VCA: an OTA into a resistor. Envelope: 10 kΩ charges 1 µF,
                        470 kΩ empties it. Its gate button on the panel plays a note.

                        > These circuits are in the electronics editor, already drawn: on an empty sheet, with the
                        technology Audio, click Example circuits.

                        ! Always put a resistor on the control pin of an OTA, or it burns.

                        + The quest counts the modules you carry: gather all 4 before placing them.
                        """, """
                        VCO, VCF, VCA, enveloppe : reliez-les dans cet ordre, et l'enveloppe à la commande du VCA.

                        VCO : un OTA charge 3,9 nF, un AOP l'inverse à chaque butée. Deux PNP donnent le 1 V par octave.
                        VCF : deux OTA qui chargent chacun 470 pF. VCA : un OTA sur une résistance. Enveloppe : 10 kΩ
                        chargent 1 µF, 470 kΩ le vident. Son bouton de porte, en façade, joue une note.

                        > Ces montages sont dans l'éditeur électronique, déjà dessinés : sur une feuille vide, avec
                        la technologie Audio, cliquez Montages d'exemple.

                        ! Mettez toujours une résistance sur la broche de commande d'un OTA, sinon il grille.

                        + La quête compte les modules sur vous : réunissez les 4 avant de les poser.
                        """),
                Quest.at(13.5, -1.5, "keyboard", ModItems.AUDIO_KEYBOARD).detour().title("Keyboard", "Le clavier")
                        .after("voice").own(ModItems.AUDIO_KEYBOARD)
                        .text("""
                        Link the keyboard to the rack with the audio cable. Click it to play, with the mouse or your
                        computer keys. The arrows change the octave.

                        On the rack, patch the keyboard pitch jack into the VCO, and the keyboard gate jack into the
                        envelope.

                        + One note at a time, and one player at a time.
                        """, """
                        Reliez le clavier au rack avec le câble audio. Cliquez-le pour jouer, à la souris ou aux
                        touches de l'ordinateur. Les flèches changent d'octave.

                        Sur le rack, tirez la prise de hauteur du clavier vers le VCO, et celle de porte vers
                        l'enveloppe.

                        + Une note à la fois, et un joueur à la fois.
                        """),
                Quest.at(14, 0, "converter", ModItems.RESISTOR).title("Numbers into Notes", "Des nombres en notes")
                        .after("voice").read()
                        .text("""
                        A converter module turns 8 bits into a voltage. Its inputs are 8 Input parts, named D0 to D7,
                        D0 being the lightest bit. Its jack is an output, signal Pitch.

                        An R-2R ladder of 100 kΩ, then an op-amp of gain 1 + 1 kΩ / 15 kΩ: one step is 1/48 V, and a
                        semitone is 4 steps. Send 4 times the note number.

                        > It is among the Example circuits: 8-bit converter. The rack reads these bits on a bus cable.
                        """, """
                        Un module convertisseur fait une tension avec 8 bits. Ses entrées sont 8 composants Entrée,
                        nommés D0 à D7, D0 étant le bit de poids faible. Son jack est une sortie, signal Hauteur.

                        Une échelle R-2R de 100 kΩ, puis un AOP de gain 1 + 1 kΩ / 15 kΩ : un pas vaut 1/48 V, et un
                        demi-ton 4 pas. Envoyez 4 fois le numéro de la note.

                        > Il est dans les Montages d'exemple : Convertisseur 8 bits. Le rack lit ces bits sur un câble
                        de bus.
                        """),
                Quest.at(16, 0, "sequencer", ModItems.LOGIC_PLAN).milestone()
                        .title("The Sequencer", "Le séquenceur")
                        .after("converter", "gates.counter").achieve("synth_sequencer")
                        .text("""
                        Let your gates play. A logic board with a counter gives the notes: send it out on a 16-bit
                        bus, note on bits 0 to 7, clock on bit 8. Bring the bus cable to a side, the top or the bottom
                        of the rack.

                        On the panel, set the converter to start at conductor 0 and patch it into the VCO pitch. Gate A
                        already reads conductor 8: patch it into the envelope.

                        + Wire a 4-bit counter to bits 2 to 5, and the free bits to a Constant 0: the note climbs one
                        semitone per step. Set RUN to 1 to start.
                        """, """
                        Faites jouer vos portes. Une carte logique avec un compteur donne les notes : sortez-les sur
                        un bus de 16 bits, la note sur les bits 0 à 7, l'horloge sur le bit 8. Amenez le câble de bus
                        sur un côté, le dessus ou le dessous du rack.

                        Sur la façade, faites partir le convertisseur du conducteur 0 et tirez-le vers la hauteur du
                        VCO. La porte A lit déjà le conducteur 8 : tirez-la vers l'enveloppe.

                        + Reliez un compteur 4 bits aux bits 2 à 5, et les bits libres à une Constante 0 : la note
                        monte d'un demi-ton à chaque pas. Mettez RUN à 1 pour partir.
                        """)));
    }
}
