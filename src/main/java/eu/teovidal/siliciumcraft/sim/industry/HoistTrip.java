package eu.teovidal.siliciumcraft.sim.industry;

/**
 * Trajet du chariot d'un rail de plafond : il roule, descend sa pince, la referme ou l'ouvre, puis la remonte.
 *
 * <p>Il accélère et freine à {@code a} constant, sans dépasser {@code v} : c'est le profil trapézoïdal d'un moteur
 * commandé en vitesse. Sur la distance {@code d}, si {@code d ≥ v²/a}, la durée vaut {@code d/v + v/a} ; sinon, il
 * freine avant d'avoir atteint {@code v}, et elle vaut {@code 2·√(d/a)}.
 *
 * @param distanceM longueur du trajet, en mètres (un bloc = 1 m)
 * @param dropM     descente de la pince, en mètres ; 0 pour rouler sans rien prendre
 */
public record HoistTrip(double distanceM, double dropM) {

    /** Vitesse de croisière, en m/s : l'ordre de grandeur d'un chariot réel. */
    public static final double SPEED_M_PER_S = 4.0;
    /** Accélération et freinage, en m/s². */
    public static final double ACCELERATION_M_PER_S2 = 4.0;
    /** Vitesse de la pince, en m/s. */
    public static final double HOIST_M_PER_S = 2.0;
    /** Temps pour fermer ou ouvrir la pince, en bas, en secondes. */
    public static final double GRIP_S = 0.4;

    public static final HoistTrip NONE = new HoistTrip(0, 0);

    public HoistTrip {
        if (!(distanceM >= 0) || !(dropM >= 0)) {
            throw new IllegalArgumentException("Trajet impossible : " + distanceM + " m, descente " + dropM + " m");
        }
    }

    /** @return temps pour rouler, en secondes */
    public double travelS() {
        double ramp = SPEED_M_PER_S / ACCELERATION_M_PER_S2;
        return distanceM >= SPEED_M_PER_S * ramp ? distanceM / SPEED_M_PER_S + ramp
                : 2 * Math.sqrt(distanceM / ACCELERATION_M_PER_S2);
    }

    /** @return instant où la pince saisit ou lâche, en secondes depuis le départ */
    public double gripS() {
        return travelS() + (dropM > 0 ? dropM / HOIST_M_PER_S + GRIP_S / 2 : 0);
    }

    /** @return durée de tout le trajet, en secondes */
    public double durationS() {
        return travelS() + (dropM > 0 ? 2 * dropM / HOIST_M_PER_S + GRIP_S : 0);
    }

    /** @return chemin parcouru à l'instant {@code timeS}, en mètres */
    public double travelledM(double timeS) {
        double total = travelS();
        double time = Math.clamp(timeS, 0.0, total);
        double ramp = Math.min(SPEED_M_PER_S / ACCELERATION_M_PER_S2, total / 2);
        if (time <= ramp) {
            return ACCELERATION_M_PER_S2 * time * time / 2;
        }
        double left = total - time;
        if (left <= ramp) {
            return distanceM - ACCELERATION_M_PER_S2 * left * left / 2;
        }
        return ACCELERATION_M_PER_S2 * ramp * ramp / 2 + SPEED_M_PER_S * (time - ramp);
    }

    /** @return longueur de sangle déroulée à l'instant {@code timeS}, en mètres */
    public double loweredM(double timeS) {
        double down = (timeS - travelS()) * HOIST_M_PER_S;
        double up = (durationS() - timeS) * HOIST_M_PER_S;
        return Math.clamp(Math.min(down, up), 0.0, dropM);
    }
}
