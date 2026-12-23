package eu.teovidal.siliciumcraft.sim.silicon;

/** Propreté de l'air, d'après la norme ISO 14644-1 : particules d'au moins 0,5 µm par mètre cube. */
public final class CleanAir {

    /** Classe de l'air libre : la plus sale de la norme. */
    public static final int OPEN_AIR_ISO = 9;
    /** Classe la plus propre distinguée par le jeu. */
    public static final int BEST_ISO = 3;
    /** Limite de la classe 9, en particules par m³ ; chaque classe en dessous en a dix fois moins. */
    public static final double OPEN_AIR_PER_M3 = 35_200_000.0;

    private CleanAir() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return la classe ISO de cet air, entre {@link #BEST_ISO} et {@link #OPEN_AIR_ISO} */
    public static int isoClass(double particlesPerM3) {
        double exact = OPEN_AIR_ISO + Math.log10(Math.max(1.0, particlesPerM3) / OPEN_AIR_PER_M3);
        // La marge évite qu'un air exactement à la limite d'une classe tombe dans la suivante.
        return (int) Math.clamp((long) Math.ceil(exact - 1.0e-9), BEST_ISO, OPEN_AIR_ISO);
    }
}
