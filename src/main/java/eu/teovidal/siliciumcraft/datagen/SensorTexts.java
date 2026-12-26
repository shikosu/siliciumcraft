package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

/** Textes des capteurs. */
final class SensorTexts {

    /** @param key clé de traduction complète */
    record Text(String key, String english, String french) {
    }

    static final List<Text> ALL = List.of(
            new Text("item.siliciumcraft.ldr", "Photoresistor", "Photorésistance"),
            new Text("item.siliciumcraft.thermistor", "NTC Thermistor", "Thermistance CTN"));

    private SensorTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
