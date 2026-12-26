package eu.teovidal.siliciumcraft.sim.audio.engine;

import java.util.Arrays;

/**
 * Coefficients des cellules numériques selon la commande, calculés d'avance : pendant le jeu, il ne reste qu'une
 * interpolation à faire.
 *
 * <p><b>Du circuit aux cellules numériques.</b> Un intégrateur trapézoïdal voit la fréquence f comme Ω = tan(π·f/F).
 * À 96 kHz, cela enlève 1,4 dB à 20 kHz à chaque pôle passe-bas grave. On corrige le gain au carré du modèle avant de
 * le traduire : avec x = π·f/F,
 *
 * <pre>
 *   x² ≈ Ω² / (1 + β·Ω²)          exact à 0 et à 20 kHz, à 0,01 dB près entre les deux
 *
 *   p₀ + p₁·x² + p₂·x⁴   devient, à un dénominateur commun près :
 *   q₀ = p₀     q₁ = 2β·p₀ + p₁     q₂ = β²·p₀ + β·p₁ + p₂          en Ω⁰, Ω² et Ω⁴
 *
 *   |a₂·s² + a₁·s + a₀|² pour s = jΩ :   a₀ = √q₀     a₂ = √q₂     a₁ = √(q₁ + 2·a₀·a₂)
 * </pre>
 *
 * <p>Pôles et zéros sont traduits de la même façon. Un filtre ouvert bien au-delà de 20 kHz devient ainsi plat.
 */
final class CellTable {

    /** Cadence des cellules, en hertz : le double de celle du son. */
    static final int CELL_RATE_HZ = 2 * ModuleVoice.RATE_HZ;
    /** Fréquence où la correction est exacte, en hertz : le bord de la bande audible. */
    private static final double MATCH_HZ = 2.0e4;
    private static final double BETA = beta();
    /** Cases entre la première et la dernière commande : 64 par intervalle quand les 11 commandes sont mesurées. */
    private static final int STEPS = 640;
    /** Amortissement 1/Q minimal d'une cellule : elle s'éteint toujours. */
    private static final double MIN_DAMPING = 1.0e-3;
    /** Coefficients d'une cellule : voir {@link CellBank}. */
    static final int COEFFICIENTS = 5;

    private final double fromV;
    private final double casesPerVolt;
    /** Coefficients par ligne : le gain, puis ceux de chaque cellule. */
    private final int width;
    private final int lastCase;
    private final double[] rows;

    /**
     * @param fit   modèle réglé
     * @param scale facteur appliqué au gain, sans unité
     */
    CellTable(FilterFit fit, double scale) {
        double[] commandsV = fit.commandsV();
        double rangeV = commandsV[commandsV.length - 1] - commandsV[0];
        // Des commandes aberrantes (écart infini ou presque nul) donnent un filtre fixe.
        double spanV = Double.isFinite(rangeV) && Double.isFinite(STEPS / rangeV) ? rangeV : 0.0;
        this.fromV = commandsV[0];
        this.lastCase = spanV > 0.0 ? STEPS - 1 : 0;
        this.casesPerVolt = spanV > 0.0 ? STEPS / spanV : 0.0;
        this.width = 1 + COEFFICIENTS * fit.model().cells().size();
        this.rows = new double[width * (lastCase + 2)];
        CommandLaw law = new CommandLaw(fit);
        for (int row = 0; row < lastCase + 2; row++) {
            double commandV = spanV > 0.0 ? fromV + row * spanV / STEPS : fromV;
            write(fit.model(), law.parametersAt(commandV), scale, row * width);
        }
    }

    private static double beta() {
        double x = Math.PI * MATCH_HZ / CELL_RATE_HZ;
        double omega = Math.tan(x);
        return 1.0 / (x * x) - 1.0 / (omega * omega);
    }

    int width() {
        return width;
    }

    // ---- Remplissage --------------------------------------------------------------------------------------

    private void write(ResponseModel model, double[] parameters, double scale, int at) {
        rows[at] = scale * Math.exp(parameters[0]);
        for (int cell = 0; cell < model.cells().size(); cell++) {
            CellShape shape = model.cells().get(cell);
            int offset = model.offset(cell);
            double[] coefficients = shape.order() == 1
                    ? firstOrder(shape.zeros(parameters, offset), shape.poles(parameters, offset))
                    : secondOrder(shape.zeros(parameters, offset), shape.poles(parameters, offset));
            System.arraycopy(coefficients, 0, rows, at + 1 + COEFFICIENTS * cell, COEFFICIENTS);
        }
    }

    /** @return g, 0, puis la part du passe-haut, 0, et la part du passe-bas */
    private static double[] firstOrder(double[] zeros, double[] poles) {
        double[] top = warped(zeros, 1);
        double[] bottom = warped(poles, 1);
        return new double[] {bottom[0] / bottom[1], 0.0, top[1] / bottom[1], 0.0, top[0] / bottom[0]};
    }

    /** @return g, k = 1/Q, puis les parts du passe-haut, du passe-bande et du passe-bas */
    private static double[] secondOrder(double[] zeros, double[] poles) {
        double[] top = warped(zeros, 2);
        double[] bottom = warped(poles, 2);
        double g = Math.sqrt(bottom[0] / bottom[2]);
        return new double[] {g, Math.max(MIN_DAMPING, bottom[1] / bottom[2] / g), top[2] / bottom[2],
                top[1] / bottom[2] / g, top[0] / bottom[0]};
    }

    /** @return les coefficients en s⁰, s¹ et s² du polynôme numérique dont |P|² vaut le polynôme analogique donné */
    private static double[] warped(double[] analog, int order) {
        double perHz = Math.PI / CELL_RATE_HZ;
        double unit = perHz * perHz; // x² = unit·f²
        // Divisé par unit^ordre : un facteur commun aux zéros et aux pôles, sans effet.
        double p0 = analog[0] * Math.pow(unit, order);
        double p1 = analog[1] * Math.pow(unit, order - 1);
        if (order == 1) {
            return new double[] {Math.sqrt(p0), Math.sqrt(BETA * p0 + p1), 0.0};
        }
        double a0 = Math.sqrt(p0);
        double a2 = Math.sqrt(Math.max(0.0, BETA * BETA * p0 + BETA * p1 + analog[2]));
        return new double[] {a0, Math.sqrt(Math.max(0.0, 2.0 * BETA * p0 + p1 + 2.0 * a0 * a2)), a2};
    }

    // ---- Lecture --------------------------------------------------------------------------------------------

    /**
     * Lit les coefficients d'un bloc. Hors des commandes mesurées, on garde ceux du bord.
     *
     * @param commandsV    une tension par échantillon à 48 kHz ; non finie, elle compte pour 0 V
     * @param coefficients une ligne par coefficient, une colonne par échantillon
     */
    void read(double[] commandsV, double[][] coefficients, int count) {
        for (int i = 0; i < count; i++) {
            double cases = (SampleGuard.jack(commandsV[i]) - fromV) * casesPerVolt;
            double at = Math.max(0.0, Math.min(lastCase + 1.0, cases));
            int box = Math.min(lastCase, (int) at);
            double share = at - box;
            int row = box * width;
            for (int k = 0; k < width; k++) {
                double from = rows[row + k];
                coefficients[k][i] = from + share * (rows[row + width + k] - from);
            }
        }
    }

    /** Remplit un bloc des coefficients de la première commande : ceux d'un filtre fixe. */
    void fill(double[][] coefficients) {
        for (int k = 0; k < width; k++) {
            Arrays.fill(coefficients[k], rows[k]);
        }
    }
}
