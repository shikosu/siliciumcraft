package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

import eu.teovidal.siliciumcraft.datagen.ScreenTexts.Text;

/** Textes du diagramme de Bode et des courbes, dans l'éditeur électronique. */
final class CurveTexts {

    static final List<Text> ALL = List.of(
            // ---- Choix de l'instrument ----
            new Text("curve.instrument.scope", "Scope", "Oscillo"),
            new Text("curve.instrument.bode", "Bode", "Bode"),
            new Text("curve.instrument.sweep", "Curves", "Courbes"),
            new Text("curve.tip.instrument.scope", "Voltages over time", "Les tensions au cours du temps"),
            new Text("curve.tip.instrument.bode", "Gain and phase against frequency, for a small signal",
                    "Gain et phase selon la fréquence, pour un petit signal"),
            new Text("curve.tip.instrument.sweep", "DC curves: one value varies, the circuit follows",
                    "Courbes en continu : une grandeur varie, le circuit suit"),

            // ---- Boutons communs ----
            new Text("curve.tip.resize", "Enlarge or shrink", "Agrandir ou réduire"),
            new Text("curve.tip.recompute", "Compute again, from the state shown on the sheet",
                    "Recalculer, à partir de l'état affiché sur la feuille"),
            new Text("curve.tip.abandon", "Abandon this computation", "Abandonner ce calcul"),
            new Text("curve.from", "From", "De"),
            new Text("curve.to", "To", "À"),
            new Text("curve.tip.from", "First value. Prefixes work: 10k, 50u. Enter confirms",
                    "Première valeur. Les préfixes marchent : 10k, 50u. Entrée valide"),
            new Text("curve.tip.to", "Last value. Prefixes work: 10k, 50u. Enter confirms",
                    "Dernière valeur. Les préfixes marchent : 10k, 50u. Entrée valide"),
            new Text("curve.bad_range", "Refused: two values far enough apart, %s to %s.",
                    "Refusé : deux valeurs assez écartées, de %s à %s."),

            // ---- À la place de la courbe : cinq lignes de 150 pixels au plus ----
            new Text("curve.computing", "Computing… %s%%", "Calcul… %s %%"),
            new Text("curve.abandoned", "Computation abandoned. ↻ starts it again.",
                    "Calcul abandonné. ↻ le relance."),
            new Text("curve.abandoned_short", "Abandoned", "Abandonné"),
            new Text("curve.drawing_error", "The drawing has a fault, described at the bottom. Fix it first.",
                    "Le schéma a un défaut, décrit tout en bas. Corrigez-le d'abord."),
            new Text("curve.missing.input", "Nothing drives this circuit. Add a source, an input or an input jack.",
                    "Rien n'attaque ce circuit. Ajoutez une source, une entrée ou un jack d'entrée."),
            new Text("curve.missing.variable", "Nothing can vary. Add a source, a resistor or a potentiometer.",
                    "Rien ne peut varier. Ajoutez une source, une résistance ou un potentiomètre."),
            new Text("curve.missing.probe", "Put a probe (P) on the point to measure.",
                    "Posez une sonde (P) sur le point à mesurer."),
            new Text("curve.refused.oscillates",
                    "This circuit oscillates: it has no rest point. Damp it, or watch it on the scope.",
                    "Ce circuit oscille : il n'a pas de point de repos. Amortissez-le, ou voyez l'oscillo."),
            new Text("curve.refused.oscillates_at",
                    "This circuit oscillates near %s: it has no rest point. Damp it, or watch it on the scope.",
                    "Ce circuit oscille vers %s : il n'a pas de point de repos. Amortissez-le, ou voyez l'oscillo."),
            new Text("curve.refused.unstable",
                    "The balance of this circuit does not hold. The scope shows where it goes.",
                    "L'équilibre de ce circuit ne tient pas. L'oscillo montre où il va."),
            new Text("curve.refused.defect", "No solution. %s", "Pas de solution. %s"),
            new Text("curve.refused.no_signal",
                    "Nothing of the input reaches the output. Choose another input or probe, or check for a "
                            + "saturated stage.",
                    "Rien de l'entrée n'arrive en sortie. Changez d'entrée ou de sonde, ou cherchez un étage saturé."),
            new Text("curve.refused.loose_probe", "This probe touches no component. Put it on a connected wire.",
                    "Cette sonde ne touche aucun composant. Posez-la sur un fil relié."),

            // ---- Bode ----
            new Text("curve.input", "In: %s", "E : %s"),
            new Text("curve.loop", "Loop %s", "Boucle %s"),
            new Text("curve.output", "Out: %s", "S : %s"),
            new Text("curve.tip.input",
                    "Input: the source that is wiggled. Select a component, then click here, or click for the next "
                            + "one. An ammeter in a feedback path gives the loop gain",
                    "Entrée : la source qu'on fait varier. Sélectionnez un composant puis cliquez ici, ou cliquez "
                            + "pour la suivante. Un ampèremètre dans une contre-réaction donne le gain de boucle"),
            new Text("curve.tip.output", "Output: the probe to measure", "Sortie : la sonde à mesurer"),
            new Text("curve.model.title", "Simplified models:", "Modèles simplifiés :"),
            new Text("curve.model.transistor",
                    "- transistor: no Miller effect, a real stage cuts off lower",
                    "- transistor : pas d'effet Miller, un vrai étage coupe plus bas"),
            new Text("curve.model.op_amp",
                    "- op-amp: a single pole, a real one has less phase margin",
                    "- AOP : un seul pôle, un vrai a moins de marge de phase"),
            new Text("curve.margin", "margin %s", "marge %s"),
            new Text("curve.cutoff", "fc %s", "fc %s"),
            new Text("curve.no_plateau", "flat part out of range", "plateau hors plage"),
            new Text("curve.no_output", "no signal", "signal nul"),
            new Text("curve.maximum", "max %s", "max %s"),
            new Text("curve.bandwidth", "band %s", "bande %s"),
            new Text("curve.unity", "0 dB at %s", "0 dB à %s"),
            new Text("curve.end_slope", "ends %s dB/dec", "fin %s dB/déc"),
            new Text("curve.start_slope", "starts %s dB/dec", "début %s dB/déc"),
            new Text("curve.several_states", "2 states", "2 états"),
            new Text("curve.note.several_states",
                    "This circuit has another stable state. The curve is that of the state shown: switch it, then ↻",
                    "Ce circuit a un autre état stable. La courbe est celle de l'état affiché : basculez-le, puis ↻"),
            new Text("curve.note.no_plateau",
                    "The gain still rises at the edge of the range, and no cutoff falls inside. Widen it on that side",
                    "Le gain monte encore au bord de la plage, et aucune coupure n'y tombe. Élargissez-la de ce côté"),
            new Text("curve.note.reversed_meter",
                    "The ammeter is backwards, + on the feedback side: the curve accounts for it",
                    "L'ampèremètre est à l'envers, + du côté du retour : la courbe en tient compte"),
            new Text("curve.note.loop",
                    "Loop gain, without opening the loop. Phase margin: what is left before oscillation at 0 dB",
                    "Gain de boucle, sans ouvrir la boucle. Marge de phase : ce qui reste avant l'oscillation à 0 dB"),

            // ---- Courbes ----
            new Text("curve.tab.variable", "Vary", "Varier"),
            new Text("curve.tab.family", "Family", "Famille"),
            new Text("curve.tab.axes", "Axes", "Axes"),
            new Text("curve.tip.tab.variable", "What varies along a curve", "Ce qui varie le long d'une courbe"),
            new Text("curve.tip.tab.family", "What changes from one curve to the next",
                    "Ce qui change d'une courbe à l'autre"),
            new Text("curve.tip.tab.axes", "What the curves show", "Ce que montrent les courbes"),
            new Text("curve.tip.variable",
                    "What varies: a source, a resistor, a potentiometer. Select it, then click here, or click for the "
                            + "next one",
                    "Ce qui varie : une source, une résistance, un potentiomètre. Sélectionnez-le puis cliquez ici, ou "
                            + "cliquez pour le suivant"),
            new Text("curve.tip.family",
                    "One curve per value of a second quantity. Select it, then click here, or click for the next one",
                    "Une courbe par valeur d'une deuxième grandeur. Sélectionnez-la puis cliquez ici, ou cliquez pour "
                            + "la suivante"),
            new Text("curve.no_family", "none", "aucune"),
            new Text("curve.tip.count", "Number of curves", "Nombre de courbes"),
            new Text("curve.axis_y", "Y: %s", "Y : %s"),
            new Text("curve.axis_x", "X: %s", "X : %s"),
            new Text("curve.tip.axis_y",
                    "Vertical axis: a probe, or the current of a component. Select the component, then click here",
                    "Axe vertical : une sonde, ou le courant d'un composant. Sélectionnez le composant puis cliquez "
                            + "ici"),
            new Text("curve.tip.axis_x", "Horizontal axis: what varies, or a probe",
                    "Axe horizontal : ce qui varie, ou une sonde"),
            new Text("curve.tip.round_trip", "There and back: shows a hysteresis. Click for one way only",
                    "Aller et retour : montre une hystérésis. Cliquez pour l'aller seul"),
            new Text("curve.tip.one_way", "One way only. Click for there and back",
                    "Aller seul. Cliquez pour l'aller et retour"),
            new Text("curve.extremes", "%s: %s to %s", "%s : %s à %s"),
            new Text("curve.way_back", "way back", "retour"),
            new Text("curve.hysteresis", "hysteresis", "hystérésis"),
            new Text("curve.note.hysteresis", "The way back, darker, does not follow the same path",
                    "Le retour, plus sombre, ne suit pas le même chemin"),
            new Text("curve.missing_points", "%s gaps", "%s trous"),
            new Text("curve.note.missing_points", "Where the curve stops, the circuit has no steady state",
                    "Là où la courbe s'arrête, le circuit n'a pas d'état stable"),
            new Text("curve.truncated", "cut short", "coupé"),
            new Text("curve.note.truncated", "Too long to compute: the end is missing. Ask for fewer curves",
                    "Calcul trop long : la fin manque. Demandez moins de courbes"));

    private CurveTexts() {
    }
}
