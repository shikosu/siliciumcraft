package eu.teovidal.siliciumcraft.sim.industry;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ArmPoseTest {

    private static final double TOLERANCE = 1.0e-9;

    /** La cinématique directe doit redonner le point demandé à la cinématique inverse. */
    @Test
    void inverseThenForward() {
        for (double x = -2.0; x <= 2.0; x += 0.5) {
            for (double y = -1.0; y <= 1.5; y += 0.5) {
                for (double z = -1.5; z <= 1.5; z += 0.5) {
                    double[] target = {x, y, z};
                    ArmPose pose = ArmPose.reaching(x, y, z).orElseThrow();
                    if (Math.hypot(x, z) > 0) {
                        assertArrayEquals(target, pose.wrist(), 1.0e-7);
                    }
                }
            }
        }
    }

    @Test
    void outOfReach() {
        assertTrue(ArmPose.reaching(3.0, 0.4, 0).isPresent(), "trois blocs plus loin");
        assertTrue(ArmPose.reaching(4.0, 0.4, 0).isEmpty(), "quatre blocs plus loin");
    }

    /** De −170° à +170°, la tourelle passe par l'arrière : 20°, et non 340°. */
    @Test
    void turnsTheShortWay() {
        ArmPose from = new ArmPose(Math.toRadians(-170), 0, 1);
        ArmPose to = new ArmPose(Math.toRadians(170), 0, 1);
        assertEquals(Math.toRadians(-180), from.towards(to, 0.5).yawRad(), TOLERANCE);
        assertTrue(from.secondsTo(to) < 0.5);
    }

    /** Un trajet commence et finit exactement aux deux poses. */
    @Test
    void startsAndEndsOnTheTargets() {
        ArmPose from = ArmPose.REST;
        ArmPose to = ArmPose.reaching(2, 0, 1).orElseThrow();
        assertEquals(from, from.towards(to, 0));
        assertArrayEquals(to.wrist(), from.towards(to, 1).wrist(), 1.0e-9);
    }
}
