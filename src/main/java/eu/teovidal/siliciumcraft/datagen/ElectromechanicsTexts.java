package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

/** Textes des ères des relais et des tubes : machines, contacteur et composants. */
final class ElectromechanicsTexts {

    /** @param key clé de traduction complète */
    record Text(String key, String english, String french) {
    }

    private static final String BLOCK = "block.siliciumcraft.";
    private static final String ITEM = "item.siliciumcraft.";

    static final List<Text> ALL = List.of(
            new Text(BLOCK + "coil_winder", "Coil Winder", "Bobineuse"),
            new Text(BLOCK + "vacuum_pump", "Vacuum Pump", "Pompe à vide"),
            new Text(BLOCK + "contactor", "Power Contactor", "Contacteur de puissance"),
            new Text(ITEM + "relay", "Relay", "Relais"),
            new Text(ITEM + "transformer", "Transformer", "Transformateur"),
            new Text(ITEM + "vacuum_diode", "Vacuum Diode", "Diode à vide"),
            new Text(ITEM + "triode", "Triode", "Triode"),
            new Text(ITEM + "tube_grid", "Tube Grid", "Grille de tube"),
            new Text(ITEM + "zener", "Zener Diode", "Diode Zener"),
            new Text(ITEM + "led", "LED", "DEL"),
            new Text(ITEM + "potentiometer", "Potentiometer", "Potentiomètre"),
            new Text(ITEM + "capacitor_hv", "High-Voltage Capacitor", "Condensateur haute tension"),
            new Text(ITEM + "buzzer", "Buzzer", "Buzzer"),
            new Text(ITEM + "regulator", "5 V Regulator", "Régulateur 5 V"),
            new Text(ITEM + "op_amp", "Operational Amplifier", "Amplificateur opérationnel"));

    private ElectromechanicsTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
