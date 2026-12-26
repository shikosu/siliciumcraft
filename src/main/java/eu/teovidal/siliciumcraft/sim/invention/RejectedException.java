package eu.teovidal.siliciumcraft.sim.invention;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Interrompt le banc dès qu'une étape échoue. Interne au paquetage : {@link InventionBench}
 * l'attrape et la convertit en {@link InventionReport.Rejected}.
 */
class RejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient InventionReport.Rejected report;

    RejectedException(InventionReport.Reason reason, String... values) {
        super(reason + " " + Arrays.toString(values));
        this.report = new InventionReport.Rejected(reason, List.of(values));
    }

    /** @return une tension en volts, toujours avec un point : l'interface met la virgule s'il le faut */
    static String volts(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    InventionReport.Rejected report() {
        return report;
    }
}
