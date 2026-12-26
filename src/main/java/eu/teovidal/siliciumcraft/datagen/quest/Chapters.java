package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.List;

/** Les chapitres du livre, dans l'ordre où on les lit. */
final class Chapters {

    private Chapters() {
        // Classe utilitaire : pas d'instance.
    }

    /** Une méthode, pas une constante : les items n'existent qu'une fois les registres remplis. */
    static List<Chapter> all() {
        return List.of(StartQuests.chapter(), PowerQuests.chapter(), BoardQuests.chapter(), RelayQuests.chapter(),
                TubeQuests.chapter(), TransistorQuests.chapter(), GateQuests.chapter(), ChipQuests.chapter(),
                ComputerQuests.chapter(), SynthQuests.chapter(), DisplayQuests.chapter(),
                ChallengeQuests.chapter(), FactoryQuests.chapter());
    }
}
