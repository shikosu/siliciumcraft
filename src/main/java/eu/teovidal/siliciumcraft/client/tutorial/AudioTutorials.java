package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

import eu.teovidal.siliciumcraft.client.tutorial.Director.Wire;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModItems;
import net.createmod.catnip.math.Pointing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Tutoriel du synthé modulaire : le rack, son haut-parleur et son clavier. */
final class AudioTutorials {

    private AudioTutorials() {
        // Classe utilitaire : pas d'instance.
    }

    static List<Tutorial> all() {
        return List.of(new Tutorial("audio_rack", TutorialTopic.DESIGN,
                "A modular synthesizer", "Un synthé modulaire",
                new Stage(7)
                        .put(3, 1, 3, ModBlocks.AUDIO_RACK.get(), Direction.NORTH)
                        .fill(3, 1, 4, 3, 1, 5, ModBlocks.COPPER_CABLE.get())
                        .put(3, 1, 6, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH)
                        .put(1, 1, 3, ModBlocks.AUDIO_SPEAKER.get(), Direction.NORTH)
                        .put(5, 1, 3, ModBlocks.AUDIO_KEYBOARD.get(), Direction.NORTH),
                List.of(ModBlocks.AUDIO_RACK, ModBlocks.AUDIO_SPEAKER, ModBlocks.AUDIO_KEYBOARD),
                AudioTutorials::rack),
                new Tutorial("audio_sequencer", TutorialTopic.DESIGN,
                        "Notes played by your gates", "Des notes jouées par vos portes",
                        // Le rack regarde au nord : ses côtés à broches sont à l'est et à l'ouest, sa prise au sud. La
                        // carte, tournée pareil, sort à l'ouest : elle se place donc à l'est du rack.
                        new Stage(6)
                                .put(1, 1, 2, ModBlocks.AUDIO_RACK.get(), Direction.NORTH)
                                .fill(2, 1, 2, 3, 1, 2, ModBlocks.BUS_CABLE_16.get())
                                .put(4, 1, 2, ModBlocks.PCB.get(), Direction.NORTH)
                                .fill(1, 1, 3, 4, 1, 3, ModBlocks.COPPER_CABLE.get())
                                .put(2, 1, 4, ModBlocks.COMBUSTION_GENERATOR.get(), Direction.SOUTH)
                                .put(0, 1, 1, ModBlocks.AUDIO_SPEAKER.get(), Direction.NORTH),
                        List.of(ModBlocks.AUDIO_RACK), AudioTutorials::sequencer));
    }

    private static void rack(Director d) {
        BlockPos rack = d.at(3, 1, 3);
        BlockPos speaker = d.at(1, 1, 3);
        d.reveal(Direction.UP, rack);
        d.say(d.face(rack, Direction.NORTH),
                "A rack holds 8 modules: each is a board you built, behind an iron or aluminium faceplate.",
                "Un rack loge 8 modules : chacun est une carte de votre fabrication, à façade de fer ou d'aluminium.");
        d.click(d.face(rack, Direction.NORTH), Pointing.RIGHT, ModItems.RACK_MODULE);
        d.say(d.face(rack, Direction.NORTH),
                "Module in hand, click a free slot. Sneak with an empty hand to take it back.",
                "Module en main, cliquez un emplacement libre. Accroupi, main vide, il revient.");
        d.lay(d.at(3, 1, 6), d.at(3, 1, 4));
        d.light(rack, true);
        d.say(d.top(rack),
                "Power comes in at the back: 9 V or more, and 12 W at most for all the modules.",
                "L'alimentation arrive derrière : 9 V au moins, et 12 W au plus pour tous les modules.");
        d.click(d.face(rack, Direction.NORTH), Pointing.RIGHT, null);
        d.say(d.face(rack, Direction.NORTH),
                "Open the front panel to patch cords between modules and turn the knobs.",
                "Ouvrez la façade pour tirer les cordons entre modules et tourner les boutons.");
        d.reveal(Direction.UP, speaker);
        d.click(d.top(speaker), Pointing.DOWN, ModItems.AUDIO_CABLE);
        d.click(d.top(rack), Pointing.DOWN, ModItems.AUDIO_CABLE);
        d.say(d.top(speaker),
                "Audio cable: click one block, then the other. 16 blocks at most, 4 speakers per rack.",
                "Câble audio : cliquez un bloc, puis l'autre. 16 blocs au plus, 4 haut-parleurs par rack.");
        BlockPos keyboard = d.at(5, 1, 3);
        d.reveal(Direction.UP, keyboard);
        d.click(d.top(keyboard), Pointing.DOWN, ModItems.AUDIO_CABLE);
        d.click(d.top(rack), Pointing.DOWN, ModItems.AUDIO_CABLE);
        d.say(d.top(keyboard),
                "The same cable links one keyboard to the rack. Click it to play: one player at a time.",
                "Le même câble relie un clavier au rack. Cliquez-le pour jouer : un joueur à la fois.");
    }

    private static void sequencer(Director d) {
        BlockPos rack = d.at(1, 1, 2);
        BlockPos middle = d.at(3, 1, 2);
        BlockPos board = d.at(4, 1, 2);
        BlockPos generator = d.at(2, 1, 4);
        BlockPos speaker = d.at(0, 1, 1);
        d.reveal(Direction.UP, rack, speaker);
        d.reveal(Direction.UP, board);
        d.reveal(Direction.UP, generator);
        d.revealBox(Direction.UP, d.at(1, 1, 3), d.at(4, 1, 3));
        d.light(generator, true);
        d.light(board, true);
        d.light(rack, true);
        d.say(d.top(board),
                "Your gates can play the notes: a logic board sends them to the rack.",
                "Vos portes peuvent jouer les notes : une carte logique les envoie au rack.");
        d.lay(d.at(3, 1, 2), d.at(2, 1, 2));
        d.current(Wire.BUS, 4, board, rack);
        d.say(d.top(middle),
                "A 16-bit bus carries the note and its gate. It plugs into a side, the top or the bottom.",
                "Un bus de 16 bits porte la note et sa porte. Il se branche sur un côté, dessus ou dessous.");
        d.click(d.face(rack, Direction.NORTH), Pointing.RIGHT, null);
        d.say(d.face(rack, Direction.NORTH),
                "A converter module reads 8 conductors, from 0, 8, 16 or 24, and makes a voltage.",
                "Un module convertisseur lit 8 conducteurs, à partir de 0, 8, 16 ou 24, et en fait une tension.");
        d.say(d.face(rack, Direction.NORTH),
                "At 1 V per octave and 1/48 V per step, a semitone is 4 steps.",
                "À 1 V par octave et 1/48 V par pas, un demi-ton vaut 4 pas.");
        d.say(d.face(rack, Direction.NORTH),
                "Gate A reads conductor 8 at first. Patch it into an envelope: each pulse starts a note.",
                "La porte A lit d'abord le conducteur 8. Reliez-la à une enveloppe : chaque front lance une note.");
    }
}
