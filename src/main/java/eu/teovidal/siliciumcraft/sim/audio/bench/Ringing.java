package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.Optional;

/**
 * Fin de la réponse d'un circuit résonant : un sinus qui s'amortit. À Q = 300, il lui faut 900 périodes pour
 * s'éteindre ; quelques dizaines suffisent à le mesurer, et sa transformée jusqu'à l'infini est connue.
 *
 * <pre>
 *   dv/dt = Re( S·e^(p·(t − T)) )        p = −α + jβ        Q = β / 2α
 *
 *   ∫ de T à l'infini de (dv/dt)·e^(−jω(t−T)) dt = ½·[ S/(jω − p) + S̄/(jω − p̄) ]
 * </pre>
 *
 * <p>La pente est démodulée à la fréquence de la résonance, dans trois fenêtres de Hann de même durée. D'une fenêtre à
 * la suivante, le phaseur est multiplié par e^(p·durée) : leur rapport donne p, et deux rapports égaux prouvent qu'il
 * ne reste qu'un seul sinus.
 *
 * @param endS         instant T, en secondes
 * @param dampingPerS  α, en 1/s ; négatif si l'oscillation grandit
 * @param pulsation    β, en rad/s
 * @param slope        S, en V/s
 * @param decay        logarithme de la baisse d'amplitude d'une fenêtre à la suivante (sans unité)
 * @param disagreement écart entre les deux mesures de ce logarithme (sans unité)
 * @param residueV     ce que ce sinus n'explique pas, crête à crête dans la dernière fenêtre, en volts
 * @param centerV      tension autour de laquelle il oscille, en volts
 */
record Ringing(double endS, double dampingPerS, double pulsation, Phasor slope, double decay, double disagreement,
               double residueV, double centerV) {

    /**
     * Périodes dans une fenêtre, au moins. Sur deux périodes entières ou plus, la fenêtre de Hann annule une dérive
     * lente et l'image du sinus à la fréquence opposée.
     */
    private static final int MIN_WINDOW_PERIODS = 2;
    private static final int WINDOWS = 3;
    /** Part du début de la courbe laissée aux autres mouvements, plus brefs. */
    private static final double SETTLING_SHARE = 0.25;
    /** La première passe corrige la période, dont dépendent les fenêtres de la seconde. */
    private static final int PASSES = 2;
    /** Écart admis entre les deux mesures de l'amortissement, en fraction : 0,09 dB à la résonance. */
    private static final double SAME_DAMPING_REL = 1.0e-2;
    /**
     * En dessous de cette baisse d'une fenêtre à la suivante (sans unité), l'oscillation s'entretient. Un filtre qui
     * s'éteint si lentement aurait Q &gt; 6 000.
     */
    private static final double SUSTAINED_DECAY = 1.0e-3;

    /** @return le sinus qui termine cette courbe ; vide si on n'y voit pas assez de périodes */
    static Optional<Ringing> find(Curve curve) {
        double endS = curve.endS();
        double periodS = Rhythm.find(curve, SETTLING_SHARE * endS).map(Rhythm::periodS).orElse(Double.NaN);
        Optional<Ringing> found = Optional.empty();
        for (int pass = 0; pass < PASSES; pass++) {
            double periods = Math.floor((1.0 - SETTLING_SHARE) * endS / WINDOWS / periodS);
            if (!(periods >= MIN_WINDOW_PERIODS)) { // vrai aussi pour NaN : pas de rythme
                return Optional.empty();
            }
            found = measure(curve, 2.0 * Math.PI / periodS, periods * periodS);
            if (found.isEmpty() || !(found.get().pulsation > 0.0)) {
                return Optional.empty();
            }
            periodS = 2.0 * Math.PI / found.get().pulsation;
        }
        return found;
    }

    /**
     * @param guess   fréquence supposée, en rad/s
     * @param windowS durée d'une fenêtre : un nombre entier de périodes supposées
     */
    private static Optional<Ringing> measure(Curve curve, double guess, double windowS) {
        double endS = curve.endS();
        Phasor first = curve.demodulatedSlope(guess, endS - 3.0 * windowS, windowS);
        Phasor second = curve.demodulatedSlope(guess, endS - 2.0 * windowS, windowS);
        Phasor third = curve.demodulatedSlope(guess, endS - windowS, windowS);
        if (!(first.magnitude() > 0.0 && second.magnitude() > 0.0 && third.magnitude() > 0.0)) {
            return Optional.empty();
        }
        double early = -Math.log(second.magnitude() / first.magnitude());
        double late = -Math.log(third.magnitude() / second.magnitude());
        double decay = (early + late) / 2.0;
        // La phase gagnée d'une fenêtre à la suivante corrige la fréquence supposée.
        double turn = (second.dividedBy(first).angle() + third.dividedBy(second).angle()) / 2.0;
        double damping = decay / windowS;
        double pulsation = guess + turn / windowS;

        Phasor atWindow = amplitude(third, -damping, pulsation, guess, windowS);
        Phasor atEnd = atWindow.times(Phasor.exp(-decay, pulsation * windowS));
        Residue residue = residue(curve, new Phasor(-damping, pulsation), atEnd, endS, windowS);
        return Optional.of(new Ringing(endS, damping, pulsation, atEnd, decay, Math.abs(late - early),
                residue.highestV() - residue.lowestV(), (residue.highestV() + residue.lowestV()) / 2.0));
    }

    /**
     * Remonte de la mesure d'une fenêtre à S, au début de cette fenêtre. La démodulation y a ajouté l'image du sinus
     * à la fréquence opposée, presque effacée par la fenêtre de Hann : on la retire en deux passes.
     */
    private static Phasor amplitude(Phasor measured, double growthPerS, double pulsation, double guess, double windowS) {
        Phasor direct = hann(new Phasor(growthPerS, pulsation - guess), windowS);
        Phasor image = hann(new Phasor(growthPerS, -pulsation - guess), windowS);
        Phasor slope = measured.times(2.0).dividedBy(direct);
        for (int pass = 0; pass < 2; pass++) {
            Phasor leak = slope.conjugate().times(image).times(-1.0);
            slope = measured.times(2.0).plus(leak).dividedBy(direct);
        }
        return slope;
    }

    /** @return ∫ de 0 à L de hann(u)·e^(q·u) du */
    private static Phasor hann(Phasor q, double windowS) {
        double turn = 2.0 * Math.PI / windowS;
        return integral(q, windowS).times(0.5)
                .plus(integral(new Phasor(q.re(), q.im() + turn), windowS).times(-0.25))
                .plus(integral(new Phasor(q.re(), q.im() - turn), windowS).times(-0.25));
    }

    /** @return ∫ de 0 à L de e^(q·u) du */
    private static Phasor integral(Phasor q, double windowS) {
        if (q.magnitude() * windowS < 1.0e-6) {
            return new Phasor(windowS, 0.0); // (e^(qL) − 1)/q perdrait ses chiffres
        }
        return Phasor.exp(q.re() * windowS, q.im() * windowS).plus(new Phasor(-1.0, 0.0)).dividedBy(q);
    }

    /** Ce que le sinus laisse de la courbe dans la dernière fenêtre, en volts. */
    private record Residue(double lowestV, double highestV) {
    }

    private static Residue residue(Curve curve, Phasor p, Phasor atEnd, double endS, double windowS) {
        Phasor swing = atEnd.dividedBy(p); // volts
        double highest = Double.NEGATIVE_INFINITY;
        double lowest = Double.POSITIVE_INFINITY;
        for (int i = curve.indexAt(endS - windowS); i < curve.size(); i++) {
            double t = curve.timeS(i) - endS;
            double residue = curve.value(i) - swing.times(Phasor.exp(p.re() * t, p.im() * t)).re();
            highest = Math.max(highest, residue);
            lowest = Math.min(lowest, residue);
        }
        return new Residue(lowest, highest);
    }

    /** @return vrai si l'oscillation ne faiblit pas du tout : le module siffle */
    boolean isSustained() {
        return Math.abs(decay) + disagreement < SUSTAINED_DECAY;
    }

    boolean isFading() {
        return decay > disagreement;
    }

    /**
     * @param toleranceV ce que le sinus peut laisser inexpliqué, en volts
     * @return vrai si ce sinus termine la réponse à lui seul, et que son amortissement est bien mesuré
     */
    boolean explains(double toleranceV) {
        return disagreement <= SAME_DAMPING_REL * decay && residueV <= toleranceV;
    }

    /** @return ∫ de T à l'infini de (dv/dt)·e^(−jωt) dt, en volts, t compté depuis le début de la courbe */
    Phasor transform(double hz) {
        double omega = 2.0 * Math.PI * hz;
        Phasor direct = slope.dividedBy(new Phasor(dampingPerS, omega - pulsation));
        Phasor image = slope.conjugate().dividedBy(new Phasor(dampingPerS, omega + pulsation));
        return direct.plus(image).times(0.5).times(Phasor.exp(0.0, -omega * endS));
    }
}
