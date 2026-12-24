package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

import eu.teovidal.siliciumcraft.datagen.IndustryTexts.Text;
import eu.teovidal.siliciumcraft.quest.QuestBook;

/** Textes du mod autour du livre de quêtes ; ceux du livre lui-même sont dans {@code datagen.quest}. */
final class QuestTexts {

    static final List<Text> ALL = List.of(
            new Text(QuestBook.WELCOME_KEY,
                    "SiliciumCraft: not sure where to start? %s "
                            + "It also has a button at the top left of the inventory screen.",
                    "SiliciumCraft : par où commencer ? %s "
                            + "Il a aussi un bouton en haut à gauche de l'écran d'inventaire."),
            new Text(QuestBook.OPEN_KEY, "Open the quest book.", "Ouvrez le livre de quêtes."),
            new Text(QuestBook.OPEN_TIP_KEY, "Click to open it", "Cliquez pour l'ouvrir"));

    private QuestTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
