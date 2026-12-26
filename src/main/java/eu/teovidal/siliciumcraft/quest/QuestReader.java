package eu.teovidal.siliciumcraft.quest;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;

/**
 * Seule classe du mod, hors tests, qui connaisse les types de FTB Quests. La machine virtuelle ne la charge qu'au
 * premier appel : ne l'appeler que si ce mod est là.
 */
final class QuestReader {

    private QuestReader() {
        // Classe utilitaire : pas d'instance.
    }

    /** Écrit sur le disque le livre que le serveur vient de lire. */
    static void save() {
        ServerQuestFile.INSTANCE.saveNow();
    }
}
