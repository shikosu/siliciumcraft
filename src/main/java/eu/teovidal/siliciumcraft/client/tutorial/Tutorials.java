package eu.teovidal.siliciumcraft.client.tutorial;

import java.util.List;
import java.util.stream.Stream;

/** Tous les tutoriels du mod, dans l'ordre où un même bloc les propose. */
public final class Tutorials {

    private static final List<Tutorial> ALL = Stream.of(EnergyTutorials.all(), DesignTutorials.all(),
            ComponentTutorials.all(), AudioTutorials.all(), DisplayTutorials.all(), BoardTutorials.all(),
            SensorTutorials.all(), IndustryTutorials.all(), AssemblyTutorials.all(),
            SiliconTutorials.all(), LotTutorials.all(), ComputerTutorials.all(),
            ChallengeTutorials.all(),
            // En dernier : elle vaut pour toutes les machines, et se lit après la leur.
            List.of(MachineTutorials.automation())).flatMap(List::stream).toList();

    private Tutorials() {
        // Classe utilitaire : pas d'instance.
    }

    public static List<Tutorial> all() {
        return ALL;
    }
}
