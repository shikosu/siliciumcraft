package eu.teovidal.siliciumcraft.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFile;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UploadFilesTest {

    private static final int CODE = 52 + 32;

    /** Un ELF d'un segment de 4 octets, gonflé à la taille voulue comme par des symboles. */
    private static byte[] elf(int size) {
        ByteBuffer elf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        elf.put(0, new byte[] {0x7F, 'E', 'L', 'F', 1, 1, 1});
        elf.putShort(16, (short) 2).putShort(18, (short) 243).putInt(20, 1);
        elf.putInt(28, 52).putShort(40, (short) 52).putShort(42, (short) 32).putShort(44, (short) 1);
        elf.putInt(52, 1).putInt(56, CODE).putInt(68, 4).putInt(72, 4);
        elf.putInt(CODE, 0x0000_0013);
        return elf.array();
    }

    @Test
    @DisplayName("Un petit ELF part tel quel, un gros est réduit à son image")
    void reducesBigElf() throws ProgramFileException {
        byte[] small = elf(2_000);
        assertArrayEquals(small, UploadFiles.binary(small));
        byte[] big = elf(BlobStore.MAX_BLOB_BYTES + 1);
        assertArrayEquals(new byte[] {0x13, 0, 0, 0}, UploadFiles.binary(big));
        assertEquals(ProgramFile.MAX_ELF_BYTES, UploadFiles.maxFileBytes(big));
        assertEquals(BlobStore.MAX_BLOB_BYTES, UploadFiles.maxFileBytes(new byte[] {0x13, 0, 0, 0}));
        assertThrows(ProgramFileException.class,
                () -> UploadFiles.binary(elf(ProgramFile.MAX_ELF_BYTES + 1)));
        assertThrows(ProgramFileException.class,
                () -> UploadFiles.binary(new byte[BlobStore.MAX_BLOB_BYTES + 1]));
    }
}
