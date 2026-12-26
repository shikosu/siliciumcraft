package eu.teovidal.siliciumcraft.sim.audio.engine;

/**
 * Réglages d'un filtre entre deux commandes mesurées. Le gain (en décibels) et les facteurs de qualité (en logarithme)
 * suivent une droite. Une fréquence aussi, en hertz ou en octaves : un convertisseur exponentiel donne tant d'octaves
 * par volt, mais la conductance d'un MOSFET donne tant de hertz par volt.
 *
 * <p>La loi est lue sur les mesures : on devine chaque commande d'après ses deux voisines, des deux façons, et la
 * plus proche gagne.
 */
final class CommandLaw {

    /** Erreur maximale comptée pour une commande, en logarithme (une octave) : un transistor bloqué ne décide pas. */
    private static final double MAX_ERROR = Math.log(2.0);

    private final double[] commandsV;
    private final double[][] parameters;
    /** Réglages qui varient en ligne droite en hertz, et non en octaves. */
    private final boolean[] linear;

    CommandLaw(FilterFit fit) {
        this.commandsV = fit.commandsV();
        this.parameters = fit.parameters();
        this.linear = new boolean[parameters[0].length];
        for (int k = 0; k < linear.length; k++) {
            linear[k] = fit.model().isFrequency(k) && error(k, true) < error(k, false);
        }
    }

    private double error(int parameter, boolean inHertz) {
        double error = 0.0;
        for (int i = 1; i < commandsV.length - 1; i++) {
            double guess = between(parameter, i - 1, i + 1, commandsV[i], inHertz);
            error += Math.min(MAX_ERROR, Math.abs(guess - parameters[i][parameter]));
        }
        return error;
    }

    private double between(int parameter, int before, int after, double commandV, boolean inHertz) {
        double share = (commandV - commandsV[before]) / (commandsV[after] - commandsV[before]);
        double from = parameters[before][parameter];
        double to = parameters[after][parameter];
        return inHertz ? Math.log((1.0 - share) * Math.exp(from) + share * Math.exp(to)) : from + share * (to - from);
    }

    /** @return les réglages du modèle à cette commande ; hors des mesures, ceux du bord */
    double[] parametersAt(double commandV) {
        int last = commandsV.length - 1;
        if (commandV <= commandsV[0]) {
            return parameters[0].clone();
        }
        if (commandV >= commandsV[last]) {
            return parameters[last].clone();
        }
        int after = 1;
        while (commandsV[after] < commandV) {
            after++;
        }
        double[] found = new double[linear.length];
        for (int k = 0; k < found.length; k++) {
            found[k] = between(k, after - 1, after, commandV, linear[k]);
        }
        return found;
    }
}
