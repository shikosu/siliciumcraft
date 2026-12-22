package eu.teovidal.siliciumcraft.sim.analog;

import java.util.Objects;

/**
 * Paramètres d'un transistor bipolaire (Ebers-Moll simplifié, sans effet Early).
 *
 * @param polarity           NPN ou PNP
 * @param saturationCurrentA courant de saturation I_S, en ampères (&gt; 0)
 * @param forwardGain        β_F, gain en courant en régime normal (&gt; 0, sans unité)
 * @param reverseGain        β_R, gain quand collecteur et émetteur sont inversés (&gt; 0)
 */
public record BjtModel(Polarity polarity, double saturationCurrentA, double forwardGain,
                       double reverseGain) {

    /** Type de transistor, avec le signe qui ramène ses tensions au cas du NPN. */
    public enum Polarity {
        NPN(1.0), PNP(-1.0);

        private final double sign;

        Polarity(double sign) {
            this.sign = sign;
        }

        double sign() {
            return sign;
        }
    }

    public BjtModel {
        Objects.requireNonNull(polarity, "polarity");
        requirePositive(saturationCurrentA, "courant de saturation");
        requirePositive(forwardGain, "gain β_F");
        requirePositive(reverseGain, "gain β_R");
    }

    private static void requirePositive(double value, String quantity) {
        if (!(value > 0.0) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(
                    "Transistor invalide, " + quantity + " fini et > 0 requis : " + value);
        }
    }
}
