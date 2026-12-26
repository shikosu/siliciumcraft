package eu.teovidal.siliciumcraft.sim.analog;

/**
 * Forme d'onde d'une source de tension : donne sa valeur à chaque instant.
 *
 * <p>En régime continu, le solveur prend la valeur à t = 0, comme SPICE.
 */
public sealed interface Waveform {

    /**
     * @param timeS instant en secondes (≥ 0)
     * @return la tension à cet instant, en volts
     */
    double voltsAt(double timeS);

    /**
     * Un solveur à pas variable doit s'arrêter sur ces instants : au repos son pas s'allonge, et il enjamberait
     * une impulsion courte sans la voir.
     *
     * @param timeS instant en secondes (≥ 0)
     * @return le délai avant le prochain changement brusque de pente, en secondes (&gt; 0) ; +inf s'il n'y en a pas
     */
    default double nextCornerS(double timeS) {
        return Double.POSITIVE_INFINITY;
    }

    /**
     * Tension constante.
     *
     * @param volts tension en volts
     */
    record Constant(double volts) implements Waveform {

        public Constant {
            requireFinite(volts, "tension");
        }

        @Override
        public double voltsAt(double timeS) {
            return volts;
        }
    }

    /**
     * Sinusoïde {@code offset + amplitude · sin(2π·f·t + φ)}, équivalent de SINE() en SPICE.
     *
     * @param offsetV     valeur moyenne, en volts
     * @param amplitudeV  amplitude (valeur crête), en volts
     * @param frequencyHz fréquence en hertz (strictement positive)
     * @param phaseRad    phase à t = 0, en radians
     */
    record Sine(double offsetV, double amplitudeV, double frequencyHz, double phaseRad) implements Waveform {

        public Sine {
            requireFinite(offsetV, "valeur moyenne");
            requireFinite(amplitudeV, "amplitude");
            requirePositive(frequencyHz, "fréquence");
            requireFinite(phaseRad, "phase");
        }

        /** Sinusoïde de phase nulle. */
        public Sine(double offsetV, double amplitudeV, double frequencyHz) {
            this(offsetV, amplitudeV, frequencyHz, 0.0);
        }

        @Override
        public double voltsAt(double timeS) {
            return offsetV + amplitudeV * Math.sin(2.0 * Math.PI * frequencyHz * timeS + phaseRad);
        }

        /**
         * Ce sinus, pris en cours de route à la place d'un autre : sa phase est choisie pour que l'angle soit
         * le même à {@code timeS}. Changer la fréquence d'un générateur ne fait ainsi aucun saut.
         */
        public Sine continuing(Sine previous, double timeS) {
            double phase = previous.phaseRad + 2.0 * Math.PI * (previous.frequencyHz - frequencyHz) * timeS;
            return new Sine(offsetV, amplitudeV, frequencyHz, phase % (2.0 * Math.PI));
        }
    }

    /**
     * Sinusoïde dont l'amplitude monte en douceur, en demi-cosinus : {@code A·sin(2π·f·t)·(1 − cos(π·t/montée))/2}.
     * Un sinus qui démarre d'un coup fait sonner un circuit résonant ; celui-ci, non.
     *
     * @param amplitudeV  amplitude finale (valeur crête), en volts
     * @param frequencyHz fréquence en hertz (strictement positive)
     * @param riseS       durée de la montée, en secondes (strictement positive)
     */
    record FadedSine(double amplitudeV, double frequencyHz, double riseS) implements Waveform {

        public FadedSine {
            requireFinite(amplitudeV, "amplitude");
            requirePositive(frequencyHz, "fréquence");
            requirePositive(riseS, "durée de la montée");
        }

        @Override
        public double voltsAt(double timeS) {
            double share = timeS < riseS ? (1.0 - Math.cos(Math.PI * timeS / riseS)) / 2.0 : 1.0;
            return share * amplitudeV * Math.sin(2.0 * Math.PI * frequencyHz * timeS);
        }
    }

    /**
     * Impulsions périodiques à fronts linéaires, équivalent de PULSE() en SPICE.
     * <pre>
     *   haut        ____________
     *              /            \
     *   bas  _____/              \_______
     *        retard ↑montée largeur ↑descente
     * </pre>
     *
     * @param lowV    niveau bas, en volts
     * @param highV   niveau haut, en volts
     * @param delayS  attente avant le premier front, en secondes (≥ 0)
     * @param riseS   durée du front montant, en secondes (&gt; 0)
     * @param fallS   durée du front descendant, en secondes (&gt; 0)
     * @param widthS  durée du palier haut, en secondes (&gt; 0)
     * @param periodS période, en secondes (au moins montée + palier + descente)
     */
    record Pulse(double lowV, double highV, double delayS, double riseS, double fallS,
                 double widthS, double periodS) implements Waveform {

        /** Écart d'arrondi accepté entre la période et la somme des durées (sans unité). */
        private static final double PERIOD_TOLERANCE_REL = 1.0e-9;
        /** Un coin plus proche que ce nombre d'arrondis de l'instant est déjà atteint (sans unité). */
        private static final int REACHED_ULPS = 8;

        public Pulse {
            requireFinite(lowV, "niveau bas");
            requireFinite(highV, "niveau haut");
            if (!(delayS >= 0.0) || Double.isInfinite(delayS)) {
                throw new IllegalArgumentException("Retard invalide (fini et ≥ 0 requis) : " + delayS);
            }
            requirePositive(riseS, "durée du front montant");
            requirePositive(fallS, "durée du front descendant");
            requirePositive(widthS, "largeur");
            requirePositive(periodS, "période");
            // Tolérance : 0,1 + 0,1 + 0,1 dépasse très légèrement 0,3 en double.
            if (periodS < (riseS + widthS + fallS) * (1.0 - PERIOD_TOLERANCE_REL)) {
                throw new IllegalArgumentException(
                        "Période trop courte pour contenir l'impulsion : " + periodS + " s");
            }
        }

        @Override
        public double voltsAt(double timeS) {
            if (timeS < delayS) {
                return lowV;
            }
            double phaseS = (timeS - delayS) % periodS;
            if (phaseS < riseS) {
                return lowV + (highV - lowV) * phaseS / riseS;
            }
            if (phaseS < riseS + widthS) {
                return highV;
            }
            double fallElapsedS = phaseS - riseS - widthS;
            if (fallElapsedS < fallS) {
                return highV - (highV - lowV) * fallElapsedS / fallS;
            }
            return lowV;
        }

        @Override
        public double nextCornerS(double timeS) {
            double reachedS = REACHED_ULPS * Math.ulp(timeS);
            if (delayS - timeS > reachedS) {
                return delayS - timeS;
            }
            double phaseS = Math.max(0.0, timeS - delayS) % periodS;
            // Coins d'une période, dans l'ordre : fin de montée, fin de palier, fin de descente, période suivante.
            double cornerS = riseS;
            if (cornerS - phaseS > reachedS) {
                return cornerS - phaseS;
            }
            cornerS += widthS;
            if (cornerS - phaseS > reachedS) {
                return cornerS - phaseS;
            }
            cornerS += fallS;
            if (cornerS - phaseS > reachedS) {
                return cornerS - phaseS;
            }
            return periodS - phaseS > reachedS ? periodS - phaseS : periodS - phaseS + riseS;
        }
    }

    private static void requireFinite(double value, String quantity) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Source invalide, " + quantity + " non finie : " + value);
        }
    }

    private static void requirePositive(double value, String quantity) {
        if (!(value > 0.0) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(
                    "Source invalide, " + quantity + " finie et > 0 requise : " + value);
        }
    }
}
