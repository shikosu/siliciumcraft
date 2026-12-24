package eu.teovidal.siliciumcraft.sim.cpu.asm;

/**
 * Lexème de la source.
 *
 * @param text  texte du nom ou du signe ; contenu décodé d'une chaîne (un caractère par octet)
 * @param value valeur d'un nombre ou d'un caractère, ou numéro d'une référence {@code 1f}/{@code 1b}
 */
record Token(Kind kind, String text, long value, int line, int column) {

    enum Kind { NAME, NUMBER, LOCAL_REFERENCE, STRING, SYMBOL, END_OF_STATEMENT }

    boolean is(String symbol) {
        return kind == Kind.SYMBOL && text.equals(symbol);
    }
}
