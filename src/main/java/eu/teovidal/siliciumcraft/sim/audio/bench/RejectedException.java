package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Arrays;
import java.util.List;

import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport.Reason;

/** Interrompt l'essai dès qu'une étape échoue ; {@link AudioBench} la convertit en {@link AudioReport.Rejected}. */
final class RejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    /** Chiffres gardés dans une phrase. */
    private static final MathContext SHOWN = new MathContext(4);

    private final transient AudioReport.Rejected report;

    RejectedException(Reason reason, String... values) {
        super(reason + " " + Arrays.toString(values));
        this.report = new AudioReport.Rejected(reason, List.of(values));
    }

    /** @return une valeur à quatre chiffres, toujours avec un point : l'interface met la virgule s'il le faut */
    static String number(double value) {
        return Double.isFinite(value) ? new BigDecimal(value).round(SHOWN).stripTrailingZeros().toPlainString()
                : Double.toString(value);
    }

    AudioReport.Rejected report() {
        return report;
    }
}
