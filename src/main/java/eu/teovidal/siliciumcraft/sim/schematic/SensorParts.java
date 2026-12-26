package eu.teovidal.siliciumcraft.sim.schematic;

import java.util.List;
import java.util.OptionalDouble;

import eu.teovidal.siliciumcraft.sim.analog.Ratings;
import eu.teovidal.siliciumcraft.sim.analog.Resistor;

/**
 * Lois des capteurs résistifs. Pour le solveur, un capteur est une résistance : la carte la remplace quand
 * l'{@link Ambient ambiance} change.
 *
 * <pre>
 *   photorésistance (LDR) : R = min(R_obs, R10 · (E / 10 lx)^(−γ))
 *   thermistance CTN      : R = R25 · exp(B · (1/T − 1/298,15 K))
 * </pre>
 *
 * <p>Les réglages « éclairement » et « température » d'un composant ne servent qu'à l'aperçu de l'éditeur : une
 * carte posée les remplace par ce qu'elle mesure dans le monde.
 */
public final class SensorParts {

    /** Identifiant de la photorésistance dans les schémas. */
    public static final String LDR = "ldr";
    /** Identifiant de la thermistance CTN dans les schémas. */
    public static final String THERMISTOR = "thermistor";

    /*
     * Photorésistance : Senba GL5528 (fiche « GL55 Series CdS Photoresistor Manual », p. 1 et 2) : 10 à 20 kΩ
     * à 10 lux, 1 MΩ dans le noir, γ = lg(R10/R100) = 0,6, 150 V et 100 mW au plus.
     */
    /** γ : la résistance est divisée par 10^γ quand l'éclairement est multiplié par 10 (sans unité). */
    private static final double LDR_GAMMA = 0.6;
    /** Éclairement de référence, en lux. */
    private static final double LDR_REFERENCE_LX = 10.0;
    /** Résistance d'obscurité rapportée à R10 (sans unité) : 1 MΩ pour 10 kΩ. */
    private static final double LDR_DARK_RATIO = 100.0;

    /*
     * Thermistance : série MF52, MF52-103 3950 (fiche générique « NTC MF52 ») : 10 kΩ à 25 °C, B25/50 = 3950 K,
     * 50 mW au plus, de −40 à +125 °C.
     */
    /** Coefficient B de la loi exponentielle, en kelvins. */
    private static final double NTC_B_K = 3950.0;
    /** 25 °C, la température de référence, en kelvins. */
    private static final double NTC_REFERENCE_K = 298.15;
    /** 0 °C en kelvins. */
    private static final double ZERO_CELSIUS_K = 273.15;

    /** Résistance de la photorésistance sous 10 lux, en ohms. */
    public static final ParamSpec R10 = new ParamSpec("r10", "Ω", 1.0e4, 100.0, 1.0e6);
    /** Résistance de la thermistance à 25 °C, en ohms. */
    public static final ParamSpec R25 = new ParamSpec("r25", "Ω", 1.0e4, 100.0, 1.0e6);
    /** Éclairement appliqué dans l'aperçu, en lux ; 120 000 lx est le plein soleil. */
    public static final ParamSpec LUX = new ParamSpec("lux", "lx", 100.0, 0.0, 1.2e5);
    /** Température appliquée dans l'aperçu, en degrés Celsius, sur la plage de la pièce. */
    public static final ParamSpec CELSIUS = new ParamSpec("celsius", "°C", 25.0, -40.0, 125.0);

    static final Ratings LDR_RATINGS = new Ratings(0.1, Double.POSITIVE_INFINITY, 150.0,
            Double.POSITIVE_INFINITY, 5.0);
    static final Ratings THERMISTOR_RATINGS = new Ratings(0.05, Double.POSITIVE_INFINITY,
            Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 5.0);

    static final ComponentKind.SimModel LDR_MODEL = (part, pins) -> List.of(new Resistor(pins.get(0), pins.get(1),
            ldrOhm(part.value(R10), part.value(LUX))));
    static final ComponentKind.SimModel THERMISTOR_MODEL = (part, pins) -> List.of(new Resistor(pins.get(0),
            pins.get(1), thermistorOhm(part.value(R25), part.value(CELSIUS))));

    private SensorParts() {
        // Classe utilitaire : pas d'instance.
    }

    /**
     * @param r10Ohm résistance sous 10 lux, en ohms
     * @param lux    éclairement, en lux ; 0 ou moins : le noir
     * @return la résistance de la photorésistance, en ohms, au plus sa résistance d'obscurité
     */
    public static double ldrOhm(double r10Ohm, double lux) {
        double darkOhm = LDR_DARK_RATIO * r10Ohm;
        return lux > 0.0 ? Math.min(darkOhm, r10Ohm * Math.pow(lux / LDR_REFERENCE_LX, -LDR_GAMMA)) : darkOhm;
    }

    /**
     * @param r25Ohm  résistance à 25 °C, en ohms
     * @param celsius température, ramenée sur la plage de la pièce
     * @return la résistance de la thermistance CTN, en ohms
     */
    public static double thermistorOhm(double r25Ohm, double celsius) {
        double kelvin = Math.clamp(celsius, CELSIUS.min(), CELSIUS.max()) + ZERO_CELSIUS_K;
        return r25Ohm * Math.exp(NTC_B_K * (1.0 / kelvin - 1.0 / NTC_REFERENCE_K));
    }

    /** @return la résistance de ce composant dans cette ambiance, en ohms ; vide si ce n'est pas un capteur */
    public static OptionalDouble ohm(Part part, Ambient ambient) {
        return switch (part.kind()) {
            case LDR -> OptionalDouble.of(ldrOhm(part.value(R10), ambient.lux()));
            case THERMISTOR -> OptionalDouble.of(thermistorOhm(part.value(R25), ambient.celsius()));
            default -> OptionalDouble.empty();
        };
    }

    /**
     * Créneau de lecture d'une carte : il change une fois par période, à un tick qui dépend de sa place, pour que
     * des cartes chargées ensemble ne lisent pas le monde au même tick.
     *
     * @param positionHash un nombre propre à la position de la carte
     */
    public static long readingSlot(long gameTime, int positionHash, int periodTicks) {
        return Math.floorDiv(gameTime + Math.floorMod(positionHash, periodTicks), periodTicks);
    }

    /** @return vrai pour un composant dont la résistance dépend de l'ambiance */
    public static boolean isSensor(String kindId) {
        return kindId.equals(LDR) || kindId.equals(THERMISTOR);
    }
}
