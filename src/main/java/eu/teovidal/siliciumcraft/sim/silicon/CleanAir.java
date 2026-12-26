package eu.teovidal.siliciumcraft.sim.silicon;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;

/** Propreté de l'air, d'après la norme ISO 14644-1 : particules d'au moins 0,5 µm par mètre cube. */
public final class CleanAir {

    /** Classe de l'air libre : la plus sale de la norme. */
    public static final int OPEN_AIR_ISO = 9;
    /** Classe la plus propre distinguée par le jeu. */
    public static final int BEST_ISO = 3;
    /** Limite de la classe 9, en particules par m³ ; chaque classe en dessous en a dix fois moins. */
    public static final double OPEN_AIR_PER_M3 = 35_200_000.0;

    // Débits et émissions réels, multipliés par dix environ pour qu'une salle se purge en minutes et non
    // en heures : les concentrations d'équilibre, qui sont des rapports, restent réalistes.

    /**
     * Débit d'un bloc filtrant à sa puissance nominale, en m³/s. Un ventilateur-filtre réel de
     * 1,2 m × 0,6 m souffle à 0,45 m/s environ (90 pieds par minute, vitesse de réglage courante chez les
     * constructeurs, par exemple Terra Universal WhisperFlow), soit 0,33 m³/s. Avec 3 m³/s, une pièce de
     * 75 m³ a une constante de temps V/Q de 25 s : elle passe de l'air libre à ISO 7 en 2 minutes environ.
     * Un filtre HEPA H14 retient 99,995 % : son air est compté propre.
     */
    public static final double FILTER_FLOW_M3_PER_S = 3.0;
    /**
     * Particules d'au moins 0,5 µm émises par une personne en tenue de ville, par seconde. Mesure sur 55
     * personnes : 2,13·10⁶ par minute, soit 3,5·10⁴ /s (Whyte et Hejab, <i>Particle and microbial airborne
     * dispersion from people</i>).
     */
    public static final double PERSON_PARTICLES_PER_S = 3.5e5;
    /**
     * Part des particules qui traverse la combinaison complète. Même étude, particules d'au moins 5 µm :
     * 37 300 par minute au lieu de 332 000. (À 0,5 µm, une vraie combinaison n'en retient que la moitié :
     * on prend la mesure des grosses poussières, celles qui tuent une puce.)
     */
    public static final double SUIT_PASS_FRACTION = 0.11;
    /** Particules détachées par les parois et le matériel, par m³ de salle et par seconde (valeur de jeu). */
    public static final double ROOM_PARTICLES_PER_M3_S = 100.0;
    /** Air échangé avec l'extérieur par une traversée de câble, en m³/s : une fente de quelques cm². */
    public static final double LEAK_FLOW_M3_PER_S = 0.002;
    /** Air échangé par une case de porte ouverte (1 m²), en m³/s : brassage à 0,5 m/s. */
    public static final double DOOR_CELL_FLOW_M3_PER_S = 0.5;

    private CleanAir() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return la classe ISO de cet air, entre {@link #BEST_ISO} et {@link #OPEN_AIR_ISO} */
    public static int isoClass(double particlesPerM3) {
        double exact = OPEN_AIR_ISO + Math.log10(Math.max(1.0, particlesPerM3) / OPEN_AIR_PER_M3);
        // La marge évite qu'un air exactement à la limite d'une classe tombe dans la suivante.
        return (int) Math.clamp((long) Math.ceil(exact - 1.0e-9), BEST_ISO, OPEN_AIR_ISO);
    }

    /**
     * @return la concentration à trois chiffres significatifs, par tranches de trois : « 20 500 000 ». Les
     *         chiffres suivants changent chaque seconde et n'apprennent rien.
     */
    public static String readable(double particlesPerM3) {
        long value = new BigDecimal(particlesPerM3).round(new MathContext(3)).longValue();
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    /**
     * Concentration après {@code dtS} secondes, solution exacte de V·dC/dt = S − Q·C à S et Q constants :
     * C(t) = C·e<sup>−Q·t/V</sup> + (S/Q)·(1 − e<sup>−Q·t/V</sup>). Jamais instable, quel que soit le pas.
     * L'air qui vient d'ailleurs (fuite, porte) compte q dans Q et q·C<sub>ailleurs</sub> dans S.
     *
     * @param particlesPerM3 concentration de départ C
     * @param volumeM3       volume V de la pièce, strictement positif
     * @param sourcePerS     particules qui entrent ou naissent par seconde, S
     * @param flowM3PerS     débit d'air sortant de la pièce (filtré, fui, échangé), Q
     * @param dtS            durée en secondes
     */
    public static double evolve(double particlesPerM3, double volumeM3, double sourcePerS, double flowM3PerS,
                                double dtS) {
        double x = flowM3PerS * dtS / volumeM3;
        // (1 − e^−x)/x tend vers 1 quand x tend vers 0 ; expm1 garde la précision pour x petit.
        double share = x > 0 ? -Math.expm1(-x) / x : 1.0;
        return particlesPerM3 * Math.exp(-x) + sourcePerS / volumeM3 * dtS * share;
    }
}
