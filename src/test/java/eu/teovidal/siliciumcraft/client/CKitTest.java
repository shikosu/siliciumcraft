package eu.teovidal.siliciumcraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import eu.teovidal.siliciumcraft.sim.cpu.ComputerSpec;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Programs;
import eu.teovidal.siliciumcraft.sim.cpu.RomImage;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFile;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Le kit C. {@code ckit/main.elf} est l'exemple compilé par Clang 22 et lld avec le Makefile du kit
 * ({@code make CLANG=1}) ; {@code ckit/sources.sha256} retient de quelles sources il vient.
 */
class CKitTest {

    private static final long TICK_PS = 50_000_000_000L;
    private static final int PLENTY = 10_000_000;

    private static byte[] resource(String name) throws IOException {
        try (InputStream stream = CKitTest.class.getResourceAsStream("/ckit/" + name)) {
            return stream.readAllBytes();
        }
    }

    @Test
    @DisplayName("Le binaire de test vient bien des sources livrées")
    void binaryMatchesTheSources() throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (String name : CKit.FILES) {
            if (!name.endsWith(".md")) {
                digest.update(CKit.original(name));
            }
        }
        assertEquals(new String(resource("sources.sha256"), StandardCharsets.UTF_8).strip(),
                HexFormat.of().formatHex(digest.digest()),
                "Les sources du kit ont changé : recompilez src/test/resources/ckit/main.elf");
    }

    @Test
    @DisplayName("L'exemple compilé démarre : .data copiée, .bss nulle, calculs justes, lignes relues")
    void compiledExampleRuns() throws IOException, ProgramFileException {
        byte[] image = ProgramFile.read(resource("main.elf")).image();
        // Cartes de tier 1, comme dans link.ld.
        Computer computer = new Computer(new ComputerSpec(Programs.CPU, RomImage.of(image), 16 * 1024, 4 * 1024,
                0, 0, true));
        String greeting = run(computer);
        assertEquals("Bonjour depuis le C ! / Hello from C!\nstart = 42\n7 x 6 = 42\n1000 / 7 = 142\n"
                + "-1000 % 7 = -6\n", greeting);
        computer.devices().receive("abc\n".getBytes(StandardCharsets.UTF_8));
        assertEquals("abc : 3\n", run(computer));
        assertEquals(3, computer.devices().redstone(0));
    }

    private static String run(Computer computer) {
        StringBuilder sent = new StringBuilder();
        for (int tick = 0; tick < 5; tick++) {
            computer.run(TICK_PS, PLENTY);
            sent.append(new String(computer.devices().takeSent(), StandardCharsets.UTF_8));
        }
        assertEquals(Optional.<CpuTrap.Cause>empty(), computer.stop());
        return sent.toString();
    }

    @Test
    @DisplayName("Le kit s'écrit une fois ; un fichier modifié par le joueur n'est jamais écrasé")
    void neverOverwritesThePlayersFiles(@TempDir Path programs) throws IOException {
        assertEquals(new CKit.Result(CKit.FILES.size(), 0), CKit.write(programs));
        Path main = programs.resolve(CKit.FOLDER).resolve("main.c");
        Files.writeString(main, "int main(void) { return 1; }");
        Files.delete(programs.resolve(CKit.FOLDER).resolve("crt0.s"));
        assertEquals(new CKit.Result(1, 1), CKit.write(programs));
        assertTrue(Files.readString(main).contains("return 1"));
    }
}
