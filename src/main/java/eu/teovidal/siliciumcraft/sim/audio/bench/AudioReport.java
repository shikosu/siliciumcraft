package eu.teovidal.siliciumcraft.sim.audio.bench;

import java.util.List;

/** Verdict du banc audio : un module et ses mesures, ou la raison du refus. */
public sealed interface AudioReport {

    /**
     * Le module remplit sa fonction, bien ou mal (décision D127).
     *
     * @param module      module reconnu et ses mesures
     * @param solverSteps nombre de pas de calcul de l'essai : son coût, sans dépendre de la machine
     */
    record Accepted(AudioModule module, int solverSteps) implements AudioReport {
    }

    /**
     * @param reason cause ; l'interface en tire une phrase traduite
     * @param values valeurs à placer dans la phrase, dans l'ordre donné par {@link Reason}. Les nombres sont en unités
     *               SI, avec un point décimal
     */
    record Rejected(Reason reason, List<String> values) implements AudioReport {

        public Rejected {
            values = List.copyOf(values);
        }
    }

    /** Causes de refus, et valeurs qui les accompagnent. */
    enum Reason {
        // ---- Le schéma ----
        /** Le schéma n'est pas de la technologie « Audio ». */
        NOT_AUDIO,
        NO_GROUND,
        /** Rails reliés entre eux ou à la masse, ou sources en court-circuit : repère, s'il est connu. */
        SHORT_CIRCUIT,
        /** Trop de nœuds, ou trop de relais : nombre et maximum, « 70 &gt; 64 ». */
        TOO_LARGE,
        /** Un tube n'est pas chauffé sur une carte audio : son repère. */
        TUBE,
        // ---- Les jacks ----
        NO_OUTPUT,
        /** Un module n'a qu'une sortie : les repères. */
        SEVERAL_OUTPUTS,
        /** Deux entrées pour le même signal : le signal ({@code JackSignal}), les repères. */
        DUPLICATE_INPUT,
        /** Un convertisseur a 8 ou 16 entrées logiques : leur nombre. */
        BUS_WIDTH,
        /** Aucun module n'a ces jacks : signaux des entrées ({@code BUS} compris), signal de la sortie. */
        UNKNOWN_JACKS,
        // ---- Le calcul ----
        FLOATING_PART,
        /** Valeurs des composants trop éloignées les unes des autres pour la matrice. */
        BAD_SCALE,
        /** Le calcul n'a pas convergé : repère du composant en cause, s'il est connu. */
        NOT_CONVERGED,
        /** L'essai demande trop de calcul. */
        TRIAL_TOO_LONG,
        /** Un composant grille : valeur, limite, unité, repère. */
        COMPONENT_BURNT,
        /** Un module qui devrait se taire oscille tout seul ; pour un filtre ou un ampli, à toutes les commandes. */
        OSCILLATES,
        // ---- Oscillateur ----
        /** Même après une petite secousse, tout revient au repos : tension de repos de la sortie. */
        NO_OSCILLATION,
        /** Il oscille, mais sa sortie est trop faible : crête, minimum, en volts. */
        TOO_QUIET,
        /** Il n'est pas encore régulier après cette durée, ou sa période est trop longue : secondes simulées. */
        TOO_SLOW,
        /** La note monte avec la tension, mais pas assez loin : octaves mesurées, minimum. */
        PITCH_RANGE,
        /** La note descend quand la tension monte : octaves perdues. */
        PITCH_FALLS,
        // ---- Filtre et ampli commandé ----
        /** Rien ne sort : plus grand gain mesuré, en décibels. */
        SILENT,
        /** Toute la bande passe presque pareil : atténuation, minimum, en décibels. */
        NOT_A_FILTER,
        /** La commande ne change ni le gain ni la coupure : décibels, octaves. */
        COMMAND_WITHOUT_EFFECT,
        /**
         * La commande agit trop peu pour un ampli commandé comme pour un filtre : décibels gagnés à toutes les
         * fréquences, minimum, octaves de coupure, minimum.
         */
        COMMAND_TOO_WEAK,
        // ---- Enveloppe ----
        /** La sortie ne monte pas assez quand la porte s'ouvre : montée, minimum, en volts. */
        NO_RISE,
        /** Elle ne revient pas au repos : tension atteinte, tension de repos. */
        NEVER_RETURNS,
        // ---- Percussion ----
        /** Le coup le plus fort est trop faible : crête, minimum, en volts. */
        HIT_TOO_QUIET,
        /** Le son dure tant que la porte est ouverte : amplitude à la fin de l'écoute, crête, en volts. */
        NEVER_FADES,
        // ---- Convertisseur ----
        /** Un bit ne change pas la sortie : son nom, ce qu'il ajoute, en volts. */
        BIT_WITHOUT_EFFECT,
        /** Un bit ne pèse pas plus que le précédent : son nom, son poids, nom et poids du précédent, en volts. */
        BIT_ORDER,
        /** Un bit fait descendre la sortie : son nom, ce qu'il ajoute, en volts (négatif). */
        BIT_FALLS,
        // ---- Le schéma, ajouté en fin : l'ordre des raisons passe sur le réseau ----
        /** Un module de rack ne mesure rien : repère du capteur. */
        SENSOR
    }
}
