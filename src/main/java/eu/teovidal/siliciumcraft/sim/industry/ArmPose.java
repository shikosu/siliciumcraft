package eu.teovidal.siliciumcraft.sim.industry;

import java.util.Optional;

/**
 * Position d'un bras robotisé : une tourelle et deux segments, l'outil restant toujours vertical.
 *
 * <pre>
 *            coude
 *            /\        coude  = angle entre les deux segments (0 : bras tendu)
 *       L1  /  \  L2   épaule = angle du premier segment avec la verticale
 *          /    \
 *    épaule      poignet
 * </pre>
 *
 * Repère du jeu : x vers l'est, y vers le haut, z vers le sud.
 *
 * @param yawRad      angle de la tourelle ; 0 : vers le nord, π/2 : vers l'est
 * @param shoulderRad angle du premier segment avec la verticale, vers la cible
 * @param elbowRad    angle du second segment par rapport au premier
 */
public record ArmPose(double yawRad, double shoulderRad, double elbowRad) {

    /** Longueur de chaque segment, en blocs : 26 pixels, comme dans les modèles. */
    public static final double SEGMENT = 26.0 / 16.0;

    /** Bras replié, au repos. */
    public static final ArmPose REST = new ArmPose(0.0, -0.35, 2.2);

    /** Vitesse de la tourelle à pleine puissance, en rad/s (180°/s). */
    private static final double YAW_SPEED = Math.PI;
    /** Vitesse de l'épaule et du coude à pleine puissance, en rad/s (120°/s). */
    private static final double JOINT_SPEED = 2.0 * Math.PI / 3.0;
    /** Durée minimale d'un trajet : le temps de fermer ou d'ouvrir la pince, en secondes. */
    private static final double MIN_MOVE_S = 0.3;
    /** De combien l'épaule se redresse au milieu d'un trajet, pour passer au-dessus des obstacles. */
    private static final double LIFT_RAD = 0.35;

    /**
     * Cinématique inverse : la pose qui amène le poignet en un point.
     *
     * @param x décalage du poignet par rapport à l'épaule, en blocs
     * @return vide si le point est trop loin
     */
    public static Optional<ArmPose> reaching(double x, double y, double z) {
        double horizontal = Math.hypot(x, z);
        double squared = horizontal * horizontal + y * y;
        // Loi des cosinus dans le triangle épaule-coude-poignet, avec deux côtés égaux.
        double cosElbow = (squared - 2.0 * SEGMENT * SEGMENT) / (2.0 * SEGMENT * SEGMENT);
        if (cosElbow > 1.0) {
            return Optional.empty();
        }
        double elbow = Math.acos(Math.max(-1.0, cosElbow));
        double target = Math.atan2(horizontal, y);
        double shoulder = target - Math.atan2(Math.sin(elbow), 1.0 + Math.cos(elbow));
        double yaw = horizontal == 0.0 ? 0.0 : Math.atan2(x, -z);
        return Optional.of(new ArmPose(yaw, shoulder, elbow));
    }

    /** Cinématique directe. @return le décalage {x, y, z} du poignet par rapport à l'épaule, en blocs */
    public double[] wrist() {
        double horizontal = SEGMENT * (Math.sin(shoulderRad) + Math.sin(shoulderRad + elbowRad));
        double vertical = SEGMENT * (Math.cos(shoulderRad) + Math.cos(shoulderRad + elbowRad));
        return new double[] {horizontal * Math.sin(yawRad), vertical, -horizontal * Math.cos(yawRad)};
    }

    /** @return la durée du trajet à pleine puissance, en secondes : celle de l'articulation la plus lente */
    public double secondsTo(ArmPose other) {
        double yaw = Math.abs(turn(yawRad, other.yawRad)) / YAW_SPEED;
        double joints = Math.max(Math.abs(other.shoulderRad - shoulderRad),
                Math.abs(other.elbowRad - elbowRad)) / JOINT_SPEED;
        return Math.max(MIN_MOVE_S, Math.max(yaw, joints));
    }

    /** @param progress part du trajet accomplie, de 0 à 1 ; le départ et l'arrivée sont adoucis */
    public ArmPose towards(ArmPose other, double progress) {
        double t = Math.clamp(progress, 0.0, 1.0);
        double eased = t * t * (3.0 - 2.0 * t);
        double lift = LIFT_RAD * Math.sin(Math.PI * eased);
        return new ArmPose(yawRad + turn(yawRad, other.yawRad) * eased,
                shoulderRad + (other.shoulderRad - shoulderRad) * eased - lift,
                elbowRad + (other.elbowRad - elbowRad) * eased);
    }

    /** @return le plus court chemin d'un angle à l'autre, entre −π et π */
    private static double turn(double from, double to) {
        return Math.IEEEremainder(to - from, 2.0 * Math.PI);
    }
}
