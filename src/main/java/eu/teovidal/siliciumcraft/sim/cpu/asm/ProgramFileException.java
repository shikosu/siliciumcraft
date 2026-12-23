package eu.teovidal.siliciumcraft.sim.cpu.asm;

/** Fichier de programme refusé. Le texte affiché au joueur est traduit ailleurs à partir de {@link Reason}. */
public final class ProgramFileException extends Exception {

    public enum Reason {
        /** Fichier vide. */
        EMPTY,
        /** Fichier, ou image qu'il décrit, trop grand. */
        TOO_LARGE,
        /** En-têtes ou segment qui dépassent la fin du fichier. */
        TRUNCATED,
        /** Champ d'en-tête ELF incohérent, ou trop de segments. */
        BAD_HEADER,
        /** ELF64 (ou classe inconnue) : compiler pour {@code rv32i}. */
        NOT_32_BIT,
        NOT_LITTLE_ENDIAN,
        /** ELF d'une autre machine que RISC-V. */
        NOT_RISCV,
        /** Objet, bibliothèque ou PIE : seul un exécutable lié à adresse fixe convient. */
        NOT_EXECUTABLE,
        /** Instructions compressées (extension C) : compiler avec {@code -march=rv32i}. */
        COMPRESSED,
        /** ABI à virgule flottante : compiler avec {@code -mabi=ilp32}. */
        FLOATING_POINT,
        /** Le processeur démarre à l'adresse 0. */
        ENTRY_NOT_ZERO,
        /** Des octets à charger hors de la ROM : données initialisées sans adresse de chargement en ROM. */
        SEGMENT_OUTSIDE_ROM,
        OVERLAPPING_SEGMENTS,
        /** Aucun segment n'apporte d'octets. */
        NOTHING_TO_LOAD
    }

    private final Reason reason;

    public ProgramFileException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
