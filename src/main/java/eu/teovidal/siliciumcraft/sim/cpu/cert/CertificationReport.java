package eu.teovidal.siliciumcraft.sim.cpu.cert;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;

/** Verdict du banc de certification. */
public sealed interface CertificationReport {

    record Certified(CpuCertificate certificate) implements CertificationReport {
    }

    /** Le plan ne peut pas être essayé. */
    record Refused(ErcIssue issue) implements CertificationReport {
    }

    /**
     * Première différence avec le processeur de référence.
     *
     * @param test     nom du test rv32ui, ou {@code random}
     * @param index    rang de l'instruction exécutée dans le test, à partir de 0
     * @param pc       adresse de cette instruction
     * @param word     son code
     * @param expected valeur du processeur de référence ; pour {@code STUCK}, le nombre de
     *                 cycles permis, ou 0 si c'est le calcul qui était trop long
     * @param actual   valeur du processeur essayé ; 0 pour {@code UNDEFINED}
     */
    record Failed(String test, int index, int pc, int word, Field field, int expected, int actual)
            implements CertificationReport {
    }

    /** Le banc lui-même a échoué (défaut du mod, mémoire épuisée) : le plan n'a pas été jugé. */
    record Crashed() implements CertificationReport {
    }
}
