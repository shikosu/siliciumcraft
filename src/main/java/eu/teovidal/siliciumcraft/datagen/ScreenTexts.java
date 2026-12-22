package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

/** Textes des écrans : la fin de la clé, l'anglais, le français. */
final class ScreenTexts {

    static final String PREFIX = "screen.siliciumcraft.";

    record Text(String key, String english, String french) {
    }

    /** Éditeur électronique. */
    static final List<Text> EDITOR = List.of(
            new Text("editor.title", "Electronics editor", "Éditeur électronique"),
            new Text("editor.name", "Schematic name", "Nom du schéma"),
            new Text("editor.select", "Sel.", "Sél."),
            new Text("editor.wire", "Wire", "Fil"),
            new Text("editor.probe", "Probe", "Sonde"),
            new Text("editor.save", "Save", "Enregistrer"),
            new Text("editor.saving", "Saving…", "Enregistrement…"),
            new Text("editor.saved", "Schematic saved.", "Schéma enregistré."),
            new Text("editor.refused",
                    "The server refused to save.",
                    "Enregistrement refusé par le serveur."),
            new Text("editor.bad_value",
                    "Value refused: between %s and %s, and consistent with the others.",
                    "Valeur refusée : entre %s et %s, et cohérente avec les autres."),
            new Text("editor.limit",
                    "Not possible: schematic limit reached.",
                    "Impossible : limite du schéma atteinte."),
            new Text("editor.probe_refused",
                    "Probe: aim at a wire or a pin (4 at most).",
                    "Sonde : vise un fil ou une broche (4 au plus)."),
            new Text("editor.unsaved",
                    "Unsaved changes. Esc: discard; Ctrl+S: save.",
                    "Modifications non enregistrées. Échap : abandonner ; Ctrl+S : enregistrer."),
            new Text("editor.net", "Net", "Équipotentielle"),
            new Text("editor.net_volts", "Net: %s", "Équipotentielle : %s"),
            new Text("editor.ref", "Reference: %s", "Repère : %s"),
            new Text("editor.selection", "Selected: %s", "Sélection : %s"),
            new Text("editor.help", "Controls", "Commandes"),
            new Text("editor.help_text",
                    "Click: place, select\n"
                            + "Drag: move\n"
                            + "Click pin: wire\n"
                            + "W wire · P probe\n"
                            + "R rotate · F flip\n"
                            + "Del: delete\n"
                            + "Ctrl+D copy\n"
                            + "Ctrl+Z / Y: undo\n"
                            + "Wheel: zoom\n"
                            + "Right drag: pan\n"
                            + "Double click: toggle",
                    "Clic : poser, choisir\n"
                            + "Glisser : déplacer\n"
                            + "Clic broche : fil\n"
                            + "W fil · P sonde\n"
                            + "R tourner · F retourner\n"
                            + "Suppr : effacer\n"
                            + "Ctrl+D copier\n"
                            + "Ctrl+Z / Y : annuler\n"
                            + "Molette : zoom\n"
                            + "Clic droit : vue\n"
                            + "Double clic : basculer"),
            new Text("editor.open", "Open", "Ouvert"),
            new Text("editor.closed", "Closed", "Fermé"),
            new Text("editor.high", "Level 1", "Niveau 1"),
            new Text("editor.low", "Level 0", "Niveau 0"),
            new Text("editor.more", "%s (+%s)", "%s (+%s)"),
            new Text("editor.tool.select",
                    "Ready. Click a pin to draw a wire.",
                    "Prêt. Clic sur une broche pour tirer un fil."),
            new Text("editor.tool.place",
                    "Click: place · R/F: orient · Esc: done",
                    "Clic : poser · R/F : orienter · Échap : terminer"),
            new Text("editor.tool.wire",
                    "Click: start then end · F: corner · Esc: cancel",
                    "Clic : début puis fin · F : coude · Échap : annuler"),
            new Text("editor.tool.probe",
                    "Click a wire or a pin: add or remove a probe",
                    "Clic sur un fil ou une broche : poser ou retirer une sonde"),
            new Text("editor.tip.family", "Logic family (sets VCC)", "Famille logique (fixe VCC)"),
            new Text("editor.tip.select", "Select (Esc)", "Sélection (Échap)"),
            new Text("editor.tip.wire", "Draw a wire (W)", "Tracer un fil (W)"),
            new Text("editor.tip.probe", "Place a probe (P)", "Poser une sonde (P)"),
            new Text("editor.tip.undo", "Undo (Ctrl+Z)", "Annuler (Ctrl+Z)"),
            new Text("editor.tip.redo", "Redo (Ctrl+Y)", "Refaire (Ctrl+Y)"),
            new Text("editor.tip.save", "Save (Ctrl+S)", "Enregistrer (Ctrl+S)"));

    /** Oscilloscope. */
    static final List<Text> SCOPE = List.of(
            new Text("scope.value", "CH%s %s", "CH%s %s"),
            new Text("scope.range", "min %s  max %s  %s/div", "min %s  max %s  %s/div"),
            new Text("scope.empty", "Put a probe (P) on a wire", "Pose une sonde (P) sur un fil"),
            new Text("scope.selected", "CH%s", "CH%s"),
            new Text("scope.speed", "Speed ×%s", "Vitesse ×%s"),
            new Text("scope.tip.faster", "Shorter time base", "Base de temps plus courte"),
            new Text("scope.tip.slower", "Longer time base", "Base de temps plus longue"),
            new Text("scope.tip.scale_down",
                    "More sensitive range (selected channel)",
                    "Calibre plus sensible (voie choisie)"),
            new Text("scope.tip.scale_up",
                    "Less sensitive range (selected channel)",
                    "Calibre moins sensible (voie choisie)"));

    /** Fiche technique du banc. */
    static final List<Text> REPORT = List.of(
            new Text("report.title", "Datasheet", "Fiche technique"),
            new Text("report.heading", "Datasheet: %s", "Fiche technique : %s"),
            new Text("report.unnamed", "unnamed", "sans nom"),
            new Text("report.untestable",
                    "This schematic cannot be tested",
                    "Ce schéma ne peut pas être testé"),
            new Text("report.rejected", "Invention rejected", "Invention refusée"),
            new Text("report.accepted", "Gate invented!", "Porte inventée !"),
            new Text("report.gate", "Gate", "Porte"),
            new Text("report.family", "Family", "Famille"),
            new Text("report.inputs", "Inputs", "Entrées"),
            new Text("report.delay", "Propagation delay t_pd", "Temps de propagation t_pd"),
            new Text("report.energy", "Energy per switching", "Énergie par commutation"),
            new Text("report.static_power", "Static power", "Consommation au repos"),
            new Text("report.fan_out", "Fan-out", "Sortance"),
            new Text("report.noise_high", "High noise margin NM_H", "Marge de bruit haute NM_H"),
            new Text("report.noise_low", "Low noise margin NM_L", "Marge de bruit basse NM_L"));

    private ScreenTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
