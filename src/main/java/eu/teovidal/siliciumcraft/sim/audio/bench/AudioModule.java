package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.List;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

import eu.teovidal.siliciumcraft.sim.schematic.JackSignal;

/**
 * Module de synthé reconnu par le banc audio, avec ses mesures (voir {@code docs/15-AUDIO.md} §6). Ces records sont
 * enregistrés sur un item : leurs listes ont toutes une taille maximale. L'étape 3 en tirera un modèle rapide.
 *
 * <p>Unités SI. Un gain est un rapport de tensions, sans unité : tension de sortie sur 100 kΩ, divisée par celle du
 * module voisin avant ses 1 kΩ.
 */
public sealed interface AudioModule {

    /** Points d'une courbe selon une commande ou une hauteur. */
    int MAX_COMMANDS = 16;
    /** Échantillons d'une période. */
    int WAVE_SAMPLES = 256;
    /** Fréquences d'une réponse : de {@link #LOWEST_HZ} à {@link #HIGHEST_HZ}, trois par octave environ. */
    int RESPONSE_POINTS = 31;
    /** Harmoniques mesurées, fondamental compris. */
    int MAX_HARMONICS = 8;
    /** Points d'une courbe d'enveloppe. */
    int MAX_CURVE_POINTS = 32;
    int MAX_BITS = 16;
    /** Coups mesurés d'une percussion, points de l'un d'eux, et points de tous : 48 ko au plus sur l'item. */
    int MAX_HITS = 16;
    int MAX_HIT_POINTS = 1024;
    int MAX_PERCUSSION_POINTS = 12288;

    /** Bande audible, en hertz. */
    double LOWEST_HZ = 20.0;
    double HIGHEST_HZ = 2.0e4;

    /** Centièmes de demi-ton (cents) dans une octave. */
    double CENTS_PER_OCTAVE = 1200.0;

    /** @return la puissance prise aux deux rails, en watts : la plus grande des moyennes mesurées */
    double powerW();

    /** @return la fréquence du point {@code index} d'une réponse, en hertz */
    static double responseHz(int index) {
        return LOWEST_HZ * Math.pow(HIGHEST_HZ / LOWEST_HZ, index / (RESPONSE_POINTS - 1.0));
    }

    /**
     * Harmonique mesuré avec un sinus de ±5 V à l'entrée, V·cos θ.
     *
     * @param level    amplitude divisée par celle de l'entrée ; au rang 1, c'est donc le gain à plein niveau
     * @param phaseRad phase, de −π à π. Au rang 1, celle de la sortie par rapport à l'entrée : 0 pour un module qui
     *                 suit, π pour un module qui inverse. Au rang k, l'origine des temps est au sommet du fondamental de
     *                 la sortie, ψ_k = arg Y_k − k·arg Y_1 : 0 ou π pour une distorsion sans mémoire
     */
    record Harmonic(double level, double phaseRad) {

        public Harmonic {
            require(level >= 0.0, "niveau", level);
            require(Math.abs(phaseRad) <= Math.PI, "phase", phaseRad);
        }

        /** @return l'angle ramené entre −π et π */
        public static double wrapped(double angleRad) {
            return Math.IEEEremainder(angleRad, 2.0 * Math.PI);
        }
    }

    // ---- Oscillateur ----------------------------------------------------------------------------

    /**
     * Oscillateur.
     *
     * @param notes  notes mesurées, de la plus grave à la plus aiguë : une seule sans entrée de hauteur, sinon une
     *               par volt sur toute la plage où la note monte avec la tension
     * @param wave   une période, en volts : {@link #WAVE_SAMPLES} moyennes de durées égales, à partir d'un passage
     *               montant à mi-hauteur. Mesurée à la note la plus proche de 0 V
     * @param powerW puissance prise aux rails, en watts
     */
    record Oscillator(List<Note> notes, List<Double> wave, double powerW) implements AudioModule {

        /**
         * @param pitchV      tension de hauteur, en volts
         * @param frequencyHz fréquence, en hertz
         * @param amplitudeV  moitié de l'écart entre le haut et le bas du signal, en volts
         * @param meanV       composante continue, en volts
         */
        public record Note(double pitchV, double frequencyHz, double amplitudeV, double meanV) {

            public Note {
                require(frequencyHz > 0.0, "fréquence", frequencyHz);
            }
        }

        public Oscillator {
            notes = bounded(notes, 1, MAX_COMMANDS);
            requireRising(notes, Note::pitchV);
            wave = bounded(wave, WAVE_SAMPLES, WAVE_SAMPLES);
        }

        /** @return la note la plus proche de 0 V : la référence de la justesse */
        public Note reference() {
            Note nearest = notes.getFirst();
            for (Note note : notes) {
                if (Math.abs(note.pitchV()) < Math.abs(nearest.pitchV())) {
                    nearest = note;
                }
            }
            return nearest;
        }

        /** @return la plage, en octaves ; 0 pour une note fixe */
        public double rangeOctaves() {
            return octaves(notes.getFirst().frequencyHz(), notes.getLast().frequencyHz());
        }

        /** @return l'écart d'une note avec 1 V par octave depuis {@link #reference}, en cents ; positif si trop aiguë */
        public double errorCents(Note note) {
            Note reference = reference();
            return CENTS_PER_OCTAVE * (octaves(reference.frequencyHz(), note.frequencyHz())
                    - (note.pitchV() - reference.pitchV()));
        }

        /** @return le plus grand écart de justesse, en cents, sans signe */
        public double worstErrorCents() {
            return notes.stream().mapToDouble(note -> Math.abs(errorCents(note))).max().orElseThrow();
        }
    }

    // ---- Filtre -----------------------------------------------------------------------------------

    /**
     * Filtre.
     *
     * @param kind      ce qu'il laisse passer
     * @param command   ce qui règle sa coupure : une hauteur ou une commande ; vide pour un filtre fixe
     * @param points    une mesure par tension de commande, dans l'ordre croissant ; une tension pour laquelle le
     *                  filtre oscille tout seul n'y est pas
     * @param harmonics harmoniques dans la bande passante, à la commande qui ouvre le plus le filtre
     * @param powerW    puissance prise aux rails, en watts
     */
    record Filter(Kind kind, Optional<JackSignal> command, List<Point> points, List<Harmonic> harmonics,
                  double powerW) implements AudioModule {

        /** Partie de la bande laissée intacte. */
        public enum Kind { LOW_PASS, HIGH_PASS, BAND_PASS, BAND_STOP }

        /**
         * @param commandV       tension de commande, en volts
         * @param cutoffHz       coupure à −3 dB, en hertz ; centre de la bande pour un passe-bande ou un coupe-bande.
         *                       Limitée à la plage de {@link #LOWEST_CUTOFF_HZ} à {@link #HIGHEST_CUTOFF_HZ} : au bord,
         *                       la vraie coupure est plus loin
         * @param passGain       gain dans la bande passante
         * @param resonance      passe-bas ou passe-haut : gain maximal divisé par {@code passGain} ; passe-bande ou
         *                       coupe-bande : facteur de qualité, centre divisé par largeur
         * @param slopeDbPerOctave pente au-delà de la coupure, en décibels par octave, positive ; 0 pour un coupe-bande
         * @param gains          gain aux fréquences {@link #responseHz}
         */
        public record Point(double commandV, double cutoffHz, double passGain, double resonance,
                            double slopeDbPerOctave, List<Double> gains) {

            /** Coupures cherchées : deux octaves de chaque côté de la bande audible, en hertz. */
            public static final double LOWEST_CUTOFF_HZ = LOWEST_HZ / 4.0;
            public static final double HIGHEST_CUTOFF_HZ = HIGHEST_HZ * 4.0;

            public Point {
                gains = bounded(gains, RESPONSE_POINTS, RESPONSE_POINTS);
            }
        }

        public Filter {
            // Une entrée de module se désigne par son signal : une commande « son » se confondrait avec l'entrée son.
            if (command.isPresent() && command.get() != JackSignal.PITCH && command.get() != JackSignal.CONTROL) {
                throw new IllegalArgumentException("Un filtre ne se commande pas par " + command.get());
            }
            points = bounded(points, 1, MAX_COMMANDS);
            requireRising(points, Point::commandV);
            harmonics = bounded(harmonics, 1, MAX_HARMONICS);
        }
    }

    // ---- Ampli commandé -----------------------------------------------------------------------------

    /**
     * Ampli commandé en tension.
     *
     * @param law       forme du gain selon la commande
     * @param points    une mesure par tension de commande, dans l'ordre croissant
     * @param response  gain aux fréquences {@link #responseHz}, à la commande qui l'ouvre le plus
     * @param leak      fuite : plus grand gain de la bande, à la commande qui le ferme le plus
     * @param harmonics harmoniques à 1 kHz, à la commande qui l'ouvre le plus
     * @param powerW    puissance prise aux rails, en watts
     */
    record ControlledAmplifier(Law law, List<Point> points, List<Double> response, double leak,
                               List<Harmonic> harmonics, double powerW) implements AudioModule {

        /** Le gain suit la tension (volts), ou bien ses décibels la suivent. */
        public enum Law { LINEAR, EXPONENTIAL }

        /**
         * @param controlV tension de commande, en volts
         * @param gain     gain à 1 kHz
         * @param restV    tension de sortie sans son, en volts : si elle change, la commande s'entend
         */
        public record Point(double controlV, double gain, double restV) {
        }

        public ControlledAmplifier {
            points = bounded(points, 2, MAX_COMMANDS);
            requireRising(points, Point::controlV);
            response = bounded(response, RESPONSE_POINTS, RESPONSE_POINTS);
            harmonics = bounded(harmonics, 1, MAX_HARMONICS);
        }
    }

    // ---- Enveloppe ------------------------------------------------------------------------------------

    /**
     * Générateur d'enveloppe. Les durées suivent le <b>temps de réponse à 5 %</b> : une fois ce temps passé, il reste
     * moins de 5 % du chemin à faire. Pour une charge RC, c'est 3·R·C.
     *
     * @param restV    sortie au repos, porte fermée, en volts
     * @param peakV    sommet, en volts
     * @param sustainV maintien : sortie à la fin d'une longue note, en volts
     * @param attackS  de l'ouverture de la porte au sommet (à 5 %), en secondes
     * @param decayS   du sommet au maintien (à 5 %), en secondes ; 0 sans déclin
     * @param releaseS de la fermeture de la porte au repos (à 5 %), en secondes
     * @param opened   sortie après l'ouverture de la porte, en segments de droite, à partir de t = 0
     * @param closed   sortie après sa fermeture à la fin d'une longue note, de même
     * @param closedAtPeak sortie après une fermeture au sommet, de même : une note courte. Sans déclin, c'est
     *                 {@code closed}
     * @param powerW   puissance prise aux rails, en watts
     */
    record Envelope(double restV, double peakV, double sustainV, double attackS, double decayS, double releaseS,
                    List<Point> opened, List<Point> closed, List<Point> closedAtPeak, double powerW)
            implements AudioModule {

        /**
         * @param timeS instant depuis le mouvement de la porte, en secondes
         * @param volts tension de sortie, en volts
         */
        public record Point(double timeS, double volts) {
        }

        public Envelope {
            opened = bounded(opened, 2, MAX_CURVE_POINTS);
            closed = bounded(closed, 2, MAX_CURVE_POINTS);
            closedAtPeak = bounded(closedAtPeak, 2, MAX_CURVE_POINTS);
            for (List<Point> curve : List.of(opened, closed, closedAtPeak)) {
                require(curve.getFirst().timeS() == 0.0, "premier instant", curve.getFirst().timeS());
                requireRising(curve, Point::timeS);
            }
        }
    }

    // ---- Percussion --------------------------------------------------------------------------------------

    /**
     * Percussion : un front montant de la porte donne un coup, qui s'éteint seul.
     *
     * @param commands entrées en plus de la porte : hauteur, commande (l'accent), les deux ou aucune
     * @param restV    sortie au repos, en volts
     * @param hits     un coup pour chaque accent et chaque hauteur mesurés, rangés par accent puis par hauteur. Une
     *                 entrée sans effet n'a qu'une valeur
     * @param powerW   puissance prise aux rails, en watts
     */
    record Percussion(List<JackSignal> commands, double restV, List<Hit> hits, double powerW) implements AudioModule {

        /** Précision enregistrée : un point tient sur 32 bits, 16 pour la durée qui le précède et 16 pour sa tension. */
        public static final double TIME_STEP_S = 1.0e-6;
        public static final double VOLT_STEP_V = 8.0e-4;
        /** Plus grand nombre de {@link #TIME_STEP_S} entre deux points, et de {@link #VOLT_STEP_V} d'une tension. */
        public static final int MAX_TIME_STEPS = 0xFFFF;
        public static final int MAX_VOLT_STEPS = Short.MAX_VALUE;
        /** Entrées en plus de la porte. */
        public static final int MAX_INPUTS = 2;

        /**
         * Un coup, porte tenue ouverte. Entre ses points, la courbe est lisse ({@link HitTrace}).
         *
         * @param accentV tension de commande, en volts ; 0 sans cette entrée
         * @param pitchV  tension de hauteur, en volts ; 0 sans cette entrée
         * @param points  sortie depuis l'ouverture de la porte, repos retiré
         * @param tail    ce qui suit le dernier point
         */
        public record Hit(double accentV, double pitchV, List<Point> points, Tail tail) {

            public Hit {
                require(Double.isFinite(accentV), "accent", accentV);
                require(Double.isFinite(pitchV), "hauteur", pitchV);
                points = bounded(points, 2, MAX_HIT_POINTS);
                require(points.getFirst().timeS() == 0.0, "premier instant", points.getFirst().timeS());
                requireRising(points, Point::timeS);
                for (int i = 1; i < points.size(); i++) {
                    double gapS = points.get(i).timeS() - points.get(i - 1).timeS();
                    require(gapS < (MAX_TIME_STEPS + 0.5) * TIME_STEP_S, "écart entre deux points", gapS);
                }
            }
        }

        /**
         * Les deux valeurs sont arrondies à la précision enregistrée : relire un item redonne le même coup.
         *
         * @param timeS instant depuis l'ouverture de la porte, en secondes
         * @param volts tension de sortie moins celle de repos, en volts
         */
        public record Point(double timeS, double volts) {

            public Point {
                require(Double.isFinite(timeS), "instant", timeS);
                require(Math.abs(volts) <= MAX_VOLT_STEPS * VOLT_STEP_V, "tension", volts);
                timeS = Math.rint(timeS / TIME_STEP_S) * TIME_STEP_S;
                volts = Math.rint(volts / VOLT_STEP_V) * VOLT_STEP_V + 0.0; // jamais −0, que equals distingue de 0
            }
        }

        /**
         * Fin d'un coup : son dernier cycle se répète, de plus en plus faible.
         *
         * @param frequencyHz fréquence de ces cycles, en hertz ; 0 si la fin n'oscille pas
         * @param dampingPerS amortissement α de e^(−α·t), en 1/s, de {@link #MIN_DAMPING_PER_S} à {@link #MAX_DAMPING_PER_S}
         */
        public record Tail(double frequencyHz, double dampingPerS) {

            /** Une fin plus lente durerait des heures. */
            public static final double MIN_DAMPING_PER_S = 1.0e-3;
            /** Une fin plus rapide tiendrait dans un pas de temps ({@link #TIME_STEP_S}). */
            public static final double MAX_DAMPING_PER_S = 1.0e6;

            public Tail {
                require(frequencyHz >= 0.0 && frequencyHz <= HIGHEST_HZ, "fréquence", frequencyHz);
                require(dampingPerS >= MIN_DAMPING_PER_S && dampingPerS <= MAX_DAMPING_PER_S, "amortissement",
                        dampingPerS);
            }
        }

        public Percussion {
            commands = bounded(commands, 0, MAX_INPUTS);
            if (!COMMANDS.containsAll(commands) || commands.stream().distinct().count() < commands.size()) {
                throw new IllegalArgumentException("Une percussion ne se commande pas par " + commands);
            }
            require(Double.isFinite(restV), "repos", restV);
            hits = bounded(hits, 1, MAX_HITS);
            int points = hits.stream().mapToInt(hit -> hit.points().size()).sum();
            require(points <= MAX_PERCUSSION_POINTS, "nombre de points", points);
            List<Double> accentsV = distinct(hits, Hit::accentV);
            List<Double> pitchesV = distinct(hits, Hit::pitchV);
            require(hits.size() == accentsV.size() * pitchesV.size(), "nombre de coups", hits.size());
            for (int i = 0; i < hits.size(); i++) {
                require(hits.get(i).accentV() == accentsV.get(i / pitchesV.size()), "accent", hits.get(i).accentV());
                require(hits.get(i).pitchV() == pitchesV.get(i % pitchesV.size()), "hauteur", hits.get(i).pitchV());
            }
        }

        private static final List<JackSignal> COMMANDS = List.of(JackSignal.PITCH, JackSignal.CONTROL);

        private static List<Double> distinct(List<Hit> hits, ToDoubleFunction<Hit> axis) {
            return hits.stream().mapToDouble(axis).sorted().distinct().boxed().toList();
        }

        /** @return les accents mesurés, en volts, du plus faible au plus fort */
        public List<Double> accentsV() {
            return distinct(hits, Hit::accentV);
        }

        /** @return les hauteurs mesurées, en volts, de la plus basse à la plus haute */
        public List<Double> pitchesV() {
            return distinct(hits, Hit::pitchV);
        }

        /** @return le coup mesuré le plus proche de ces tensions */
        public Hit nearest(double accentV, double pitchV) {
            Hit nearest = hits.getFirst();
            for (Hit hit : hits) {
                if (distanceV(hit, accentV, pitchV) < distanceV(nearest, accentV, pitchV)) {
                    nearest = hit;
                }
            }
            return nearest;
        }

        private static double distanceV(Hit hit, double accentV, double pitchV) {
            return Math.abs(hit.accentV() - accentV) + Math.abs(hit.pitchV() - pitchV);
        }
    }

    // ---- Convertisseur ----------------------------------------------------------------------------------

    /**
     * Convertisseur numérique-analogique.
     *
     * @param output            ce que transporte la sortie : une hauteur ou une commande
     * @param zeroV             sortie pour le code 0, en volts
     * @param bitV              ce que chaque bit ajoute, en volts, à partir du bit de poids faible
     * @param fullV             sortie quand tous les bits sont à 1, en volts
     * @param integralErrorLsb  INL : plus grand écart avec la droite qui va du code 0 au dernier, en pas
     * @param differentialErrorLsb DNL : plus grand écart entre une marche et un pas, en pas. Au-delà de 1, la sortie
     *                          peut descendre quand le code monte
     * @param settlingS         temps pour rester à moins d'un demi-pas de la fin, du code 0 au dernier, en secondes
     * @param powerW            puissance prise aux rails, en watts
     */
    record Converter(JackSignal output, double zeroV, List<Double> bitV, double fullV, double integralErrorLsb,
                     double differentialErrorLsb, double settlingS, double powerW) implements AudioModule {

        public Converter {
            bitV = bounded(bitV, 1, MAX_BITS);
            require(fullV > zeroV, "pleine échelle", fullV);
        }

        /** @return le pas moyen, en volts */
        public double stepV() {
            return (fullV - zeroV) / ((1 << bitV.size()) - 1);
        }
    }

    // ---- Outils -------------------------------------------------------------------------------------------

    /** @return le taux de distorsion harmonique, sans unité ; le premier harmonique de la liste est le fondamental */
    static double distortion(List<Harmonic> harmonics) {
        double squares = 0.0;
        for (Harmonic harmonic : harmonics.subList(1, harmonics.size())) {
            squares += harmonic.level() * harmonic.level();
        }
        return Math.sqrt(squares) / harmonics.getFirst().level();
    }

    /** @return le nombre d'octaves de {@code fromHz} à {@code toHz} */
    static double octaves(double fromHz, double toHz) {
        return Math.log(toHz / fromHz) / Math.log(2.0);
    }

    /** Un item peut venir d'un client modifié : une liste trop longue est refusée. */
    private static <T> List<T> bounded(List<T> values, int min, int max) {
        if (values.size() < min || values.size() > max) {
            throw new IllegalArgumentException(values.size() + " valeurs, de " + min + " à " + max + " attendues");
        }
        return List.copyOf(values);
    }

    /** Lève aussi une exception pour NaN : aucune comparaison n'est vraie avec lui. */
    private static void require(boolean valid, String what, double value) {
        if (!valid) {
            throw new IllegalArgumentException(what + " impossible : " + value);
        }
    }

    /** Vérifie que l'axe d'une courbe est rangé, sans deux fois la même valeur. */
    private static <T> void requireRising(List<T> points, ToDoubleFunction<T> axis) {
        for (int i = 1; i < points.size(); i++) {
            double value = axis.applyAsDouble(points.get(i));
            require(value > axis.applyAsDouble(points.get(i - 1)), "ordre des points", value);
        }
    }
}
