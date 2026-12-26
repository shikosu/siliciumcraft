package eu.teovidal.siliciumcraft.sim.schematic;

import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;

/**
 * Défaut trouvé dans un schéma (ERC : contrôle des règles électriques), avec sa position pour le
 * montrer à l'écran.
 *
 * @param code   nature du défaut ; l'interface en tire une phrase traduite
 * @param at     position sur la feuille
 * @param detail précision affichée telle quelle : repère, nom de paramètre… (peut être vide)
 * @param path   pièce en cause à travers les sous-circuits, « U3 › U7 » ; vide si elle est sur la feuille
 */
public record ErcIssue(Code code, GridPoint at, String detail, String path) {

    public ErcIssue(Code code, GridPoint at, String detail) {
        this(code, at, detail, "");
    }

    /** Gravité d'un défaut. */
    public enum Severity {
        /** Le schéma reste simulable. */
        WARNING,
        /** Le schéma ne peut pas être simulé, ou pas enregistré. */
        ERROR
    }

    /** Nature d'un défaut. */
    public enum Code {
        // ---- Structure : le schéma est refusé par le serveur ----
        TOO_LARGE(Severity.ERROR),
        BAD_NAME(Severity.ERROR),
        UNKNOWN_FAMILY(Severity.ERROR),
        OUT_OF_SHEET(Severity.ERROR),
        UNKNOWN_KIND(Severity.ERROR),
        BAD_REF(Severity.ERROR),
        DUPLICATE_REF(Severity.ERROR),
        BAD_VALUE(Severity.ERROR),
        // ---- Électrique : enregistrable, mais pas simulable tel quel ----
        UNCONNECTED_PIN(Severity.WARNING),
        NO_GROUND(Severity.ERROR),
        FLOATING_NODE(Severity.ERROR),
        SOURCE_LOOP(Severity.ERROR),
        SHORTED_PORTS(Severity.ERROR),
        NOT_CONVERGED(Severity.ERROR),
        NUMERICAL(Severity.ERROR),
        // ---- Banc d'invention ----
        BENCH_PINS(Severity.ERROR),
        /** Composants du schéma absents de l'inventaire. */
        MISSING_PARTS(Severity.ERROR),
        // ---- Schéma logique ----
        WIDTH_MISMATCH(Severity.ERROR),
        BAD_CIRCUIT(Severity.ERROR),
        /** Une sortie pilote plus d'entrées que sa sortance. */
        FAN_OUT(Severity.ERROR),
        /** Porte inventée avant les nomenclatures : on ne sait pas quels composants souder. */
        NO_BOM(Severity.ERROR),
        /** Porte que le joueur n'a ni inventée ni reçue avec ce plan. */
        GATE_NOT_OWNED(Severity.ERROR),
        // ---- Puce de silicium ----
        /** Porte qui n'est pas faite uniquement de NMOS et de PMOS. */
        NOT_CMOS(Severity.ERROR),
        /** Trop de broches, ou puce plus grande que le wafer. */
        DIE_TOO_LARGE(Severity.ERROR),
        // ---- Certification d'un processeur. Ajouter à la fin : les menus envoient le rang du code. ----
        /** Les ports ne sont pas ceux imposés à un processeur. */
        CPU_PORTS(Severity.ERROR),
        /** « clk » ne va pas directement, et seulement, à l'horloge des bascules. */
        CPU_CLOCK(Severity.ERROR),
        /** Verrou D ou SR : seules les bascules D peuvent mémoriser. */
        CPU_LATCH(Severity.ERROR),
        /** Boucle sans bascule qui passe par une mémoire. */
        CPU_LOOP(Severity.ERROR),
        /** Entrée d'une porte ou sortie du circuit reliée à un fil que rien ne pilote. */
        UNDRIVEN(Severity.ERROR),
        // ---- Relais et tubes ----
        /** Le banc n'invente que des portes à transistors. */
        TRANSISTORS_REQUIRED(Severity.ERROR),
        /** Tube sur un schéma qui n'est pas de la technologie « tubes » : rien ne chauffe son filament. */
        NO_HEATER(Severity.ERROR),
        // ---- Audio ----
        /** Rail négatif sur un schéma qui n'est pas de la technologie « audio » : la carte n'en fabrique pas. */
        NO_NEGATIVE_RAIL(Severity.ERROR),
        // ---- Capteurs ----
        /** Le banc ne mesure pas l'ambiance : une porte ne peut pas contenir de capteur. */
        SENSOR_ON_BENCH(Severity.ERROR);

        private final Severity severity;

        Code(Severity severity) {
            this.severity = severity;
        }

        public Severity severity() {
            return severity;
        }
    }
}
