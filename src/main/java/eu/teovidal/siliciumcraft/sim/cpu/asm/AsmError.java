package eu.teovidal.siliciumcraft.sim.cpu.asm;

/**
 * Erreur d'assemblage. Le texte affiché au joueur est traduit ailleurs à partir de {@link #code}.
 *
 * @param line   ligne dans la source, à partir de 1
 * @param column colonne, à partir de 1, comptée en caractères (une tabulation en vaut un)
 * @param detail fragment fautif (mnémonique, symbole, valeur…), vide s'il n'y en a pas
 */
public record AsmError(int line, int column, Code code, String detail) {

    public enum Code {
        SOURCE_TOO_LARGE,
        UNEXPECTED_CHARACTER,
        UNTERMINATED_COMMENT,
        UNTERMINATED_STRING,
        INVALID_ESCAPE,
        INVALID_NUMBER,
        UNKNOWN_INSTRUCTION,
        UNKNOWN_DIRECTIVE,
        UNKNOWN_SECTION,
        DATA_SECTION,
        UNSUPPORTED_OPTION,
        EXPECTED_REGISTER,
        UNEXPECTED_REGISTER,
        EXPECTED_COMMA,
        EXPECTED_PARENTHESIS,
        EXPECTED_EXPRESSION,
        EXPECTED_SYMBOL,
        EXPECTED_STRING,
        EXPECTED_END,
        INVALID_FENCE_SET,
        INVALID_RELOCATION,
        EXPRESSION_TOO_DEEP,
        DIVISION_BY_ZERO,
        UNDEFINED_SYMBOL,
        DUPLICATE_SYMBOL,
        CIRCULAR_SYMBOL,
        NOT_CONSTANT,
        IMMEDIATE_OUT_OF_RANGE,
        VALUE_OUT_OF_RANGE,
        TARGET_OUT_OF_RANGE,
        ODD_TARGET,
        MISALIGNED_INSTRUCTION,
        INVALID_ALIGNMENT,
        ORG_BACKWARDS,
        IMAGE_TOO_LARGE,
        DATA_IN_BSS
    }
}
