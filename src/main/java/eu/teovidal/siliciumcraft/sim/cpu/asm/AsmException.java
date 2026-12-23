package eu.teovidal.siliciumcraft.sim.cpu.asm;

/** Abandon de l'instruction en cours d'analyse ou d'encodage ; ne sort jamais du paquetage. */
final class AsmException extends RuntimeException {

    private final transient AsmError error;

    AsmException(int line, int column, AsmError.Code code, String detail) {
        super(code + " " + line + ":" + column, null, false, false);
        this.error = new AsmError(line, column, code, detail);
    }

    AsmError error() {
        return error;
    }
}
