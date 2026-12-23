package eu.teovidal.siliciumcraft.datagen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.datagen.ScreenTexts.Text;
import eu.teovidal.siliciumcraft.sim.cpu.asm.AsmError;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException;

/**
 * Erreurs d'assemblage et fichiers refusés : une phrase par code, sans le fragment fautif. L'écran l'ajoute
 * à la suite quand il y en a un.
 */
final class ProgramTexts {

    private ProgramTexts() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return les phrases, avec la fin de leur clé : {@code asm.<code>} et {@code program_file.<raison>} */
    static List<Text> all() {
        List<Text> texts = new ArrayList<>();
        for (AsmError.Code code : AsmError.Code.values()) {
            texts.add(text("asm.", code, assembly(code)));
        }
        for (ProgramFileException.Reason reason : ProgramFileException.Reason.values()) {
            texts.add(text("program_file.", reason, file(reason)));
        }
        return texts;
    }

    private record Phrase(String english, String french) {
    }

    private static Text text(String family, Enum<?> code, Phrase phrase) {
        return new Text(family + code.name().toLowerCase(Locale.ROOT), phrase.english, phrase.french);
    }

    /** Un {@code switch} sans défaut : un nouveau code sans phrase est une erreur de compilation. */
    private static Phrase assembly(AsmError.Code code) {
        return switch (code) {
            case SOURCE_TOO_LARGE -> new Phrase("Source text larger than 64 KiB", "Texte source de plus de 64 Kio");
            case UNEXPECTED_CHARACTER -> new Phrase("Unexpected character", "Caractère inattendu");
            case UNTERMINATED_COMMENT -> new Phrase("Comment never closed, */ is missing",
                    "Commentaire jamais fermé, il manque */");
            case UNTERMINATED_STRING -> new Phrase("Closing quote missing", "Guillemet fermant manquant");
            case INVALID_ESCAPE -> new Phrase("Unknown escape sequence", "Séquence d'échappement inconnue");
            case INVALID_NUMBER -> new Phrase("Invalid number", "Nombre invalide");
            case UNKNOWN_INSTRUCTION -> new Phrase("Instruction unknown in RV32I", "Instruction inconnue en RV32I");
            case UNKNOWN_DIRECTIVE -> new Phrase("Unknown directive", "Directive inconnue");
            case UNKNOWN_SECTION -> new Phrase("Unknown section; use .text, .rodata or .bss",
                    "Section inconnue ; utilisez .text, .rodata ou .bss");
            case DATA_SECTION -> new Phrase(
                    "Nothing fills the RAM at power-on: put the values in .rodata and copy them to .bss",
                    "Rien ne remplit la RAM au démarrage : placez les valeurs dans .rodata et copiez-les dans .bss");
            case UNSUPPORTED_OPTION -> new Phrase("Unsupported option", "Option non prise en charge");
            case EXPECTED_REGISTER -> new Phrase("Register expected (x0 to x31, or a0, sp…)",
                    "Registre attendu (x0 à x31, ou a0, sp…)");
            case UNEXPECTED_REGISTER -> new Phrase("Value expected here, not a register",
                    "Valeur attendue ici, et non un registre");
            case EXPECTED_COMMA -> new Phrase("Comma expected", "Virgule attendue");
            case EXPECTED_PARENTHESIS -> new Phrase("Parenthesis expected", "Parenthèse attendue");
            case EXPECTED_EXPRESSION -> new Phrase("Value or label expected", "Valeur ou étiquette attendue");
            case EXPECTED_SYMBOL -> new Phrase("Name expected (register names are reserved)",
                    "Nom attendu (les noms de registres sont réservés)");
            case EXPECTED_STRING -> new Phrase("Text in quotes expected", "Texte entre guillemets attendu");
            case EXPECTED_END -> new Phrase("Nothing more expected on this line",
                    "Rien d'autre n'est attendu sur cette ligne");
            case INVALID_FENCE_SET -> new Phrase("Invalid fence set; use letters i, o, r, w in this order",
                    "Ensemble de fence invalide ; utilisez les lettres i, o, r, w dans cet ordre");
            case INVALID_RELOCATION -> new Phrase("Misplaced or unknown address operator",
                    "Opérateur d'adresse inconnu ou mal placé");
            case EXPRESSION_TOO_DEEP -> new Phrase("Expression too complex", "Expression trop complexe");
            case DIVISION_BY_ZERO -> new Phrase("Division by zero", "Division par zéro");
            case UNDEFINED_SYMBOL -> new Phrase("Name defined nowhere", "Nom défini nulle part");
            case DUPLICATE_SYMBOL -> new Phrase("Name defined twice", "Nom défini deux fois");
            case CIRCULAR_SYMBOL -> new Phrase("Name defined from itself", "Nom défini à partir de lui-même");
            case NOT_CONSTANT -> new Phrase("Value already known at this point expected, not an address",
                    "Valeur déjà connue à cet endroit attendue, et non une adresse");
            case IMMEDIATE_OUT_OF_RANGE -> new Phrase("Constant too large for this instruction; use li",
                    "Constante trop grande pour cette instruction ; utilisez li");
            case VALUE_OUT_OF_RANGE -> new Phrase("Value out of range", "Valeur hors limites");
            case TARGET_OUT_OF_RANGE -> new Phrase("Jump target too far", "Cible du saut trop éloignée");
            case ODD_TARGET -> new Phrase("Jump target at an odd address", "Cible du saut à une adresse impaire");
            case MISALIGNED_INSTRUCTION -> new Phrase(
                    "Instruction at an address that is not a multiple of 4; add .balign 4 before it",
                    "Instruction à une adresse non multiple de 4 ; ajoutez .balign 4 avant elle");
            case INVALID_ALIGNMENT -> new Phrase("Alignment must be a power of two, up to 65536",
                    "L'alignement doit être une puissance de deux, jusqu'à 65536");
            case ORG_BACKWARDS -> new Phrase(".org cannot go backwards", ".org ne peut pas revenir en arrière");
            case IMAGE_TOO_LARGE -> new Phrase("Program larger than 1 MiB", "Programme de plus de 1 Mio");
            case DATA_IN_BSS -> new Phrase(".bss holds no values; use .space to reserve room",
                    ".bss ne contient pas de valeurs ; utilisez .space pour réserver de la place");
        };
    }

    private static Phrase file(ProgramFileException.Reason reason) {
        return switch (reason) {
            case EMPTY -> new Phrase("Empty file", "Fichier vide");
            case TOO_LARGE -> new Phrase("Program larger than 1 MiB", "Programme de plus de 1 Mio");
            case TRUNCATED -> new Phrase("Truncated ELF file", "Fichier ELF tronqué");
            case BAD_HEADER -> new Phrase("Damaged ELF header", "En-tête ELF abîmé");
            case NOT_32_BIT -> new Phrase("64-bit program; compile with -march=rv32i -mabi=ilp32",
                    "Programme 64 bits ; compilez avec -march=rv32i -mabi=ilp32");
            case NOT_LITTLE_ENDIAN -> new Phrase("Big-endian program", "Programme gros-boutiste (big-endian)");
            case NOT_RISCV -> new Phrase("Program for another processor than RISC-V",
                    "Programme pour un autre processeur que RISC-V");
            case NOT_EXECUTABLE -> new Phrase("Not linked at a fixed address; link it with -static -no-pie",
                    "Programme non lié à une adresse fixe ; liez-le avec -static -no-pie");
            case COMPRESSED -> new Phrase("Compressed instructions; compile with -march=rv32i",
                    "Instructions compressées ; compilez avec -march=rv32i");
            case FLOATING_POINT -> new Phrase("Floating-point registers; compile with -mabi=ilp32",
                    "Registres à virgule flottante ; compilez avec -mabi=ilp32");
            case ENTRY_NOT_ZERO -> new Phrase("The program must start at address 0",
                    "Le programme doit commencer à l'adresse 0");
            case SEGMENT_OUTSIDE_ROM -> new Phrase(
                    "Data to load outside the ROM; give initialised data a load address in ROM",
                    "Données à charger hors de la ROM ; donnez aux données initialisées une adresse de chargement en ROM");
            case OVERLAPPING_SEGMENTS -> new Phrase("Overlapping parts in the program",
                    "Des parties du programme se chevauchent");
            case NOTHING_TO_LOAD -> new Phrase("The file holds no program", "Le fichier ne contient aucun programme");
        };
    }
}
