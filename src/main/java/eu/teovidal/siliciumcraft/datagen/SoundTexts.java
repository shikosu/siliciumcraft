package eu.teovidal.siliciumcraft.datagen;

import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.datagen.IndustryTexts.Text;
import eu.teovidal.siliciumcraft.sound.MachineSound;

/** Sous-titres des sons. */
final class SoundTexts {

    static final List<Text> ALL = Arrays.stream(MachineSound.values()).map(SoundTexts::subtitle).toList();

    private SoundTexts() {
        // Classe utilitaire : pas d'instance.
    }

    private static Text subtitle(MachineSound sound) {
        String key = ModSoundProvider.subtitle(sound);
        return switch (sound) {
            case FAN -> new Text(key, "Fan blows", "Un ventilateur souffle");
            case CONVEYOR -> new Text(key, "Conveyor rolls", "Un convoyeur roule");
            case SPINDLE -> new Text(key, "Drill whines", "Une perceuse siffle");
            case SAW -> new Text(key, "Saw grinds", "Une scie frotte");
            case ARC -> new Text(key, "Arc crackles", "Un arc électrique crépite");
            case HEATER -> new Text(key, "Oven hums", "Un four bourdonne");
            case BUBBLES -> new Text(key, "Etching bath bubbles", "Un bain de gravure bouillonne");
            case SOLDER -> new Text(key, "Solder sizzles", "De la soudure grésille");
            case PLACER -> new Text(key, "Machine head clicks", "Une tête de machine cliquette");
            case EXPOSURE -> new Text(key, "Shutter clicks", "Un obturateur claque");
            case WINDER -> new Text(key, "Winder spins", "Une bobineuse tourne");
            case PUMP -> new Text(key, "Vacuum pump throbs", "Une pompe à vide bat");
            case ARM -> new Text(key, "Robotic arm whirs", "Un bras robotisé ronronne");
            case HOIST -> new Text(key, "Hoist rolls", "Un chariot de plafond roule");
        };
    }
}
