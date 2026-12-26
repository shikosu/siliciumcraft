package eu.teovidal.siliciumcraft.sim.cpu.asm;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Les programmes livrés avec le mod, que l'éditeur de programme sait ouvrir. */
public enum ExampleProgram {
    HELLO("hello.s"),
    BLINK("blink.s"),
    CHASER("chaser.s"),
    INPUT("input.s"),
    CHESS("chess_rv32.s"),
    CUBE("cube_rv32.s");

    private static final String FOLDER = "/assets/siliciumcraft/programs/";

    private final String fileName;

    ExampleProgram(String fileName) {
        this.fileName = fileName;
    }

    /** @return le nom donné à la bande */
    public String fileName() {
        return fileName;
    }

    /** @return le texte source, fins de ligne Unix */
    public String source() {
        try (InputStream stream = ExampleProgram.class.getResourceAsStream(FOLDER + fileName)) {
            if (stream == null) {
                throw new IllegalStateException("Exemple absent du mod : " + fileName);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
