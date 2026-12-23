package eu.teovidal.siliciumcraft.datagen;

import java.util.List;

/** Textes du banc de certification : le bloc et son écran. */
final class CertificationTexts {

    /** @param key clé de traduction complète */
    record Text(String key, String english, String french) {
    }

    private static final String SCREEN = "screen.siliciumcraft.certification.";

    static final List<Text> ALL = List.of(
            new Text("block.siliciumcraft.certification_bench", "Certification Bench", "Banc de certification"),

            screen("status.empty", "Insert a logic chip, or a logic plan (tried as T1)",
                    "Placez une puce logique, ou un plan (essayé en T1)"),
            screen("status.no_power", "Suspended: 24 V at the back",
                    "Suspendu : 24 V à l'arrière"),
            screen("status.testing", "Testing…", "Essai en cours…"),
            screen("status.certified", "Certified", "Certifié"),
            screen("status.refused", "Refused: cannot be tried", "Refusé : essai impossible"),
            screen("status.failed", "Test failed", "Essai échoué"),
            screen("status.crashed", "Bench error: take it out and back in",
                    "Erreur du banc : retirez puis remettez"),
            screen("intro", "The bench runs your RV32I processor gate by gate, compares every instruction with the reference processor, then measures its speed.",
                    "Le banc fait tourner votre processeur RV32I porte par porte, compare chaque instruction au processeur de référence, puis mesure sa vitesse."),
            screen("progress", "Test %s of %s: %s", "Test %s sur %s : %s"),
            screen("random", "random program", "programme aléatoire"),

            screen("name", "Name: %s", "Nom : %s"),
            screen("tier", "Engraving: %s", "Gravure : %s"),
            screen("frequency", "f_max: %s", "f_max : %s"),
            screen("power", "Power at f_max: %s", "Puissance à f_max : %s"),
            screen("cpi", "CPI (cycles per instruction):", "CPI (cycles par instruction) :"),
            screen("family.alu", "ALU: %s", "Calculs : %s"),
            screen("family.load", "Loads: %s", "Lectures : %s"),
            screen("family.store", "Stores: %s", "Écritures : %s"),
            screen("family.branch_taken", "Taken: %s", "Saut pris : %s"),
            screen("family.branch_not_taken", "Not taken: %s", "Non pris : %s"),
            screen("family.jump", "Jumps: %s", "Sauts : %s"),
            screen("plan_only", "Tried from the plan: valid for its T1 chip.",
                    "Essayé sur plan : vaut pour sa puce T1."),

            screen("test", "Test: %s", "Test : %s"),
            screen("instruction", "Instruction no. %s at %s", "Instruction n° %s à l'adresse %s"),
            screen("expected", "Expected %s, got %s", "Attendu %s, obtenu %s"),
            screen("expected_undefined", "Expected %s, got X or Z", "Attendu %s, obtenu X ou Z"),
            screen("field.rd", "Wrong register written (debug_rd)", "Mauvais registre écrit (debug_rd)"),
            screen("field.value", "Wrong value written (debug_data)", "Mauvaise valeur écrite (debug_data)"),
            screen("field.store_address", "Wrong store address", "Mauvaise adresse d'écriture"),
            screen("field.store_data", "Wrong data stored", "Mauvaise donnée écrite"),
            screen("field.store_enable", "Wrong bytes written (dmem_be)", "Mauvais octets écrits (dmem_be)"),
            screen("field.halt", "Wrong halt (debug_halt)", "Arrêt incorrect (debug_halt)"),
            screen("field.undefined", "Undefined output", "Sortie indéfinie"),
            screen("field.stuck", "No instruction completes", "Aucune instruction ne se termine"),
            screen("late", "The write arrived too late before the edge", "Écriture arrivée trop tard avant le front"),
            screen("too_long", "The computation took too long", "Le calcul a été trop long"),
            screen("cycles", "Cycles allowed: %s", "Cycles permis : %s"),
            screen("help.rd", "Check how rd is decoded: 0 for branches, stores and FENCE.",
                    "Vérifiez le décodage de rd : 0 pour les branchements, les écritures et FENCE."),
            screen("help.value", "Check the ALU, the immediate and the register write multiplexer.",
                    "Vérifiez l'UAL, l'immédiat et le multiplexeur d'écriture des registres."),
            screen("help.store_address", "dmem_addr is rs1 + immediate, with its two low bits at 0.",
                    "dmem_addr vaut rs1 + immédiat, avec ses deux bits de poids faible à 0."),
            screen("help.store_data", "Copy the byte or halfword onto the right lanes of dmem_wdata.",
                    "Recopiez l'octet ou le demi-mot sur les bonnes voies de dmem_wdata."),
            screen("help.store_enable", "Exactly one write per store instruction (dmem_we, dmem_be), none otherwise.",
                    "Une seule écriture par instruction de stockage (dmem_we, dmem_be), aucune sinon."),
            screen("help.halt", "debug_halt is 1 only for ECALL, EBREAK and illegal instructions.",
                    "debug_halt ne vaut 1 que pour ECALL, EBREAK et les instructions illégales."),
            screen("help.undefined", "Look for a register read before written, a floating wire or an undriven bus.",
                    "Cherchez un registre lu avant d'être écrit, un fil en l'air ou un bus non piloté."),
            screen("help.stuck", "debug_retire must be 1 when each instruction completes.",
                    "debug_retire doit valoir 1 quand chaque instruction se termine."),
            screen("help.late", "The memory needs stable signals one access time before the clock edge.",
                    "La mémoire exige des signaux stables un temps d'accès avant le front d'horloge."),
            screen("help.too_long", "Does the circuit oscillate, or switch far more than it should?",
                    "Le circuit oscille-t-il, ou commute-t-il beaucoup trop ?"));

    private static Text screen(String key, String english, String french) {
        return new Text(SCREEN + key, english, french);
    }

    private CertificationTexts() {
        // Classe utilitaire : pas d'instance.
    }
}
