package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;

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
                AudioTutorials::rack));
    }

    private static void rack(Director d) {
        BlockPos rack = d.at(3, 1, 3);
        BlockPos speaker = d.at(1, 1, 3);
        d.reveal(Direction.UP, rack);
        d.say(d.face(rack, Direction.NORTH),
                "A rack holds 8 modules: each one is a board you built, behind an aluminium faceplate.",
                "Un rack loge 8 modules : chacun est une carte que vous avez fabriquée, derrière une façade.");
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
}
