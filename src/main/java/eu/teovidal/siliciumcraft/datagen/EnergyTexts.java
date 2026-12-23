package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

import eu.teovidal.siliciumcraft.block.CircuitBreakerBlock;
import eu.teovidal.siliciumcraft.block.LeadAccumulatorBlock;
import eu.teovidal.siliciumcraft.item.MultimeterItem;

/** Textes du réseau d'énergie : accumulateur, disjoncteur, câble de puissance et tréfileuse. */
final class EnergyTexts {

    /** @param key clé de traduction complète */
    record Text(String key, String english, String french) {
    }

    private static final String BLOCK = "block.siliciumcraft.";

    static final List<Text> ALL = List.of(
            new Text(BLOCK + "lead_battery", "Lead-Acid Accumulator", "Accumulateur au plomb"),
            new Text(BLOCK + "circuit_breaker", "Circuit Breaker", "Disjoncteur"),
            new Text(BLOCK + "power_cable", "Power Cable (6 mm²)", "Câble de puissance (6 mm²)"),
            new Text(BLOCK + "wire_drawer", "Wire Drawer", "Tréfileuse"),
            new Text(LeadAccumulatorBlock.TOOLTIP_KEY, "Charge: %s %% · %s V", "Charge : %s %% · %s V"),
            new Text(MultimeterItem.ACCUMULATOR_KEY, "U = %s · I = %s · P = %s · %s %% (%s)",
                    "U = %s · I = %s · P = %s · %s %% (%s)"),
            new Text(MultimeterItem.ACCUMULATOR_MODE_KEY + "idle", "standby", "en attente"),
            new Text(MultimeterItem.ACCUMULATOR_MODE_KEY + "charging", "charging", "en charge"),
            new Text(MultimeterItem.ACCUMULATOR_MODE_KEY + "discharging", "discharging", "en décharge"),
            new Text(MultimeterItem.BREAKER_KEY, "U = %s · I = %s · P = %s · rated %s A (%s)",
                    "U = %s · I = %s · P = %s · calibre %s A (%s)"),
            new Text(MultimeterItem.BREAKER_STATE_KEY + "closed", "closed", "fermé"),
            new Text(MultimeterItem.BREAKER_STATE_KEY + "open", "open", "ouvert"),
            new Text(MultimeterItem.BREAKER_STATE_KEY + "tripped", "tripped", "déclenché"),
            new Text(CircuitBreakerBlock.RATING_KEY, "Rating: %s A", "Calibre : %s A"),
            new Text(CircuitBreakerBlock.CLOSED_KEY, "Closed (%s A)", "Fermé (%s A)"),
            new Text(CircuitBreakerBlock.OPENED_KEY, "Open (%s A)", "Ouvert (%s A)"),
            new Text(CircuitBreakerBlock.HOT_KEY, "Still hot (%s A): wait before resetting it",
                    "Encore chaud (%s A) : patientez avant de le réarmer"));

    private EnergyTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
