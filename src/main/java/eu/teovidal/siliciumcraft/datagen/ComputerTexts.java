package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

/** Textes de l'ordinateur : châssis, cartes, puces mémoire et processeur, graveur de ROM. */
final class ComputerTexts {

    /** @param key clé de traduction complète */
    record Text(String key, String english, String french) {
    }

    private static final String MOD = "siliciumcraft.";
    private static final String CHASSIS = "screen.siliciumcraft.chassis.";
    private static final String TOOLTIP = "tooltip.siliciumcraft.";
    private static final String STATUS = "screen.siliciumcraft.machine.status.";

    static final List<Text> ALL = List.of(
            new Text("block." + MOD + "chassis", "Computer Chassis", "Châssis d'ordinateur"),
            new Text("block." + MOD + "rom_burner", "ROM Burner", "Graveur de ROM"),
            new Text("item." + MOD + "power_card", "Power Card", "Carte d'alimentation"),
            new Text("item." + MOD + "cpu_card", "CPU Card", "Carte processeur"),
            new Text("item." + MOD + "ram_card", "RAM Card", "Carte RAM"),
            new Text("item." + MOD + "rom_card", "ROM Card", "Carte ROM"),
            new Text("item." + MOD + "io_card", "I/O Card", "Carte d'entrées-sorties"),
            new Text("item." + MOD + "program_tape", "Program Tape", "Bande programme"),
            new Text("item." + MOD + "macro_plan", "Chip Plan", "Plan de puce"),
            new Text("item." + MOD + "chip.ram", "RAM Chip", "Puce RAM"),
            new Text("item." + MOD + "chip.rom", "ROM Chip", "Puce ROM"),
            new Text("item." + MOD + "chip.cpu", "RV32I Processor", "Processeur RV32I"),
            new Text("macro." + MOD + "ram", "Static RAM, 8 bits", "RAM statique 8 bits"),
            new Text("macro." + MOD + "rom", "EPROM, 8 bits", "EPROM 8 bits"),
            new Text("macro." + MOD + "cpu", "RV32I reference processor", "Processeur RV32I de référence"),
            new Text("macro." + MOD + "regulator", "5 V regulator (7805)", "Régulateur 5 V (7805)"),
            new Text("macro." + MOD + "op_amp", "Operational amplifier (LM321)", "Amplificateur opérationnel (LM321)"),
            new Text("macro." + MOD + "op_amp_audio", "Audio op-amp (TL072 type)", "AOP audio (type TL072)"),
            new Text("macro." + MOD + "ota", "Transconductance amplifier (LM13700 type)",
                    "Amplificateur à transconductance (type LM13700)"),

            new Text("message." + MOD + "macro_plan.written",
                    "Plan written: %s. Click again for another chip.",
                    "Plan écrit : %s. Cliquez à nouveau pour une autre puce."),
            new Text("message." + MOD + "macro_plan.locked",
                    "Nothing to draw yet. RAM: invent a CMOS latch or flip-flop. ROM: NAND or NOR. CPU: NAND, XOR and D flip-flop. Regulator, op amps and OTA: any gate with bipolar transistors.",
                    "Rien à dessiner pour l'instant. RAM : inventez un verrou ou une bascule CMOS. ROM : NAND ou NOR. CPU : NAND, XOR et bascule D. Régulateur, AOP et OTA : une porte à transistors bipolaires."),

            new Text(TOOLTIP + "macro_plan.blank", "Blank: use it on the logic workbench",
                    "Vierge : utilisez-le sur l'établi logique"),
            new Text(TOOLTIP + "macro_plan.gate", "NAND delay: %s", "Retard de votre NAND : %s"),
            new Text(TOOLTIP + "chip.access", "Access time: %s", "Temps d'accès : %s"),
            new Text(TOOLTIP + "chip.clock", "Clock without memory: up to %s", "Horloge hors mémoires : %s au plus"),
            new Text(TOOLTIP + "card.blank", "Blank: craft it with %s identical chips, one per grid slot",
                    "Vierge : à monter avec %s puce(s) identique(s), une par case de la grille"),
            new Text(TOOLTIP + "card.chips", "%s × %s", "%s × %s"),
            new Text(TOOLTIP + "card.capacity", "Capacity: %s", "Capacité : %s"),
            new Text(TOOLTIP + "card.dismount", "Alone in the crafting grid: the chips come off",
                    "Seule dans la grille : les puces se démontent"),
            new Text(TOOLTIP + "program_tape.blank", "Blank tape", "Bande vierge"),
            new Text(TOOLTIP + "program_tape.source", "Source: %s", "Source : %s"),
            new Text(TOOLTIP + "program.name", "Program: %s (%s)", "Programme : %s (%s)"),
            new Text(TOOLTIP + "size.bytes", "%s B", "%s o"),
            new Text(TOOLTIP + "size.kib", "%s KiB", "%s Kio"),
            new Text(TOOLTIP + "size.mib", "%s MiB", "%s Mio"),

            new Text(STATUS + "blank_tape", "This tape holds no program", "Cette bande n'a pas de programme"),
            new Text(STATUS + "empty_card", "Mount four chips on the ROM card first",
                    "Montez d'abord quatre puces sur la carte ROM"),
            new Text(STATUS + "program_missing", "This program is no longer on the server: save it again",
                    "Ce programme n'est plus sur le serveur : réenregistrez-le"),
            new Text(STATUS + "program_too_large", "The program does not fit in this card",
                    "Le programme ne tient pas dans cette carte"),

            new Text(CHASSIS + "status.incomplete", "The computer cannot start:",
                    "L'ordinateur ne peut pas démarrer :"),
            new Text(CHASSIS + "status.broken", "Computing error: pull a card to restart",
                    "Erreur de calcul : retirez une carte pour relancer"),
            new Text(CHASSIS + "status.no_power", "Not enough power (back face)",
                    "Alimentation insuffisante (face arrière)"),
            new Text(CHASSIS + "status.starting", "Starting…", "Démarrage…"),
            new Text(CHASSIS + "status.waiting", "Waiting for a linked board or bus",
                    "En attente d'une carte ou d'un bus relié"),
            new Text(CHASSIS + "status.stopped", "Processor stopped", "Processeur arrêté"),
            new Text(CHASSIS + "status.paused", "Paused", "En pause"),
            new Text(CHASSIS + "status.running", "Running", "En marche"),
            new Text(CHASSIS + "issue.no_power_card", "No power card", "Il manque la carte d'alimentation"),
            new Text(CHASSIS + "issue.no_cpu_card", "No CPU card", "Il manque la carte processeur"),
            new Text(CHASSIS + "issue.duplicate_card", "Two cards of the same kind", "Deux cartes de la même sorte"),
            new Text(CHASSIS + "issue.empty_cpu_card", "The CPU card has no processor",
                    "La carte processeur n'a pas de processeur"),
            new Text(CHASSIS + "issue.not_certified", "This processor is not certified",
                    "Ce processeur n'est pas certifié"),
            new Text(CHASSIS + "issue.bad_ram_card", "The RAM card needs 4 identical chips",
                    "La carte RAM demande 4 puces identiques"),
            new Text(CHASSIS + "issue.bad_rom_card", "The ROM card needs 4 identical chips",
                    "La carte ROM demande 4 puces identiques"),
            new Text(CHASSIS + "stop.illegal_instruction", "Illegal instruction", "Instruction illégale"),
            new Text(CHASSIS + "stop.misaligned_jump", "Jump to a misaligned address", "Saut vers une adresse non alignée"),
            new Text(CHASSIS + "stop.misaligned_load", "Misaligned read", "Lecture non alignée"),
            new Text(CHASSIS + "stop.misaligned_store", "Misaligned write", "Écriture non alignée"),
            new Text(CHASSIS + "stop.fetch_fault", "No instruction at this address", "Pas d'instruction à cette adresse"),
            new Text(CHASSIS + "stop.load_fault", "Read from an unmapped address", "Lecture hors des mémoires"),
            new Text(CHASSIS + "stop.store_fault", "Write to an unwritable address", "Écriture impossible à cette adresse"),
            new Text(CHASSIS + "stop.ecall", "ECALL: program ended", "ECALL : programme terminé"),
            new Text(CHASSIS + "stop.ebreak", "EBREAK: breakpoint", "EBREAK : point d'arrêt"),
            new Text(CHASSIS + "stop.breakpoint", "Debugger breakpoint", "Point d'arrêt du débogueur"),
            new Text(CHASSIS + "pc", "pc = %s", "pc = %s"),
            new Text(CHASSIS + "clock", "Clock: %s", "Horloge : %s"),
            new Text(CHASSIS + "memory", "ROM: %s · RAM: %s", "ROM : %s · RAM : %s"),
            new Text(CHASSIS + "none", "none", "aucune"),
            new Text(CHASSIS + "program.blank", "ROM never programmed", "ROM jamais gravée"),
            new Text(CHASSIS + "program.loaded", "Program: %s", "Programme : %s"),
            new Text(CHASSIS + "program.missing", "Program file missing: burn the ROM again",
                    "Programme introuvable : regravez la ROM"),
            new Text(CHASSIS + "program.too_large", "Program too large for this ROM",
                    "Programme trop gros pour cette ROM"),
            new Text(CHASSIS + "load", "Speed: %s%% · %s", "Vitesse : %s %% · %s"));

    private ComputerTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
