package eu.teovidal.siliciumcraft.sim.cpu.asm;

import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException.Reason;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Programme importé depuis un fichier compilé hors du jeu. Le fichier vient d'un joueur : chaque champ est
 * vérifié avant usage.
 *
 * <p>Source du format : « System V Application Binary Interface », chapitres « ELF Header » et « Program
 * Header », et « RISC-V ELF psABI Specification » pour {@code e_machine} et {@code e_flags}.
 *
 * @param image contenu de la ROM à partir de l'adresse 0, de taille multiple de 4
 */
public record ProgramFile(byte[] image, Format format) {

    public enum Format { RAW, ELF32 }

    /** Taille maximale d'un fichier ELF, symboles de débogage compris. */
    public static final int MAX_ELF_BYTES = 4 * 1024 * 1024;

    /** Fin (exclue) de la plage de ROM. */
    private static final long ROM_END = 0x1000_0000L;
    private static final byte[] MAGIC = {0x7F, 'E', 'L', 'F'};
    private static final int HEADER_BYTES = 52;
    private static final int PROGRAM_HEADER_BYTES = 32;
    private static final int MAX_SEGMENTS = 64;
    private static final int CLASS_32 = 1;
    private static final int LITTLE_ENDIAN = 1;
    private static final int CURRENT_VERSION = 1;
    private static final int TYPE_EXECUTABLE = 2;
    private static final int MACHINE_RISCV = 243;
    private static final int FLAG_RVC = 0x1;
    private static final int FLAG_FLOAT_ABI = 0x6;
    private static final int SEGMENT_LOAD = 1;

    // Positions des champs, en octets, dans l'en-tête de fichier (e_…) puis dans un en-tête de segment (p_…).
    private static final int E_CLASS = 4;
    private static final int E_DATA = 5;
    private static final int E_IDENT_VERSION = 6;
    private static final int E_TYPE = 16;
    private static final int E_MACHINE = 18;
    private static final int E_VERSION = 20;
    private static final int E_ENTRY = 24;
    private static final int E_PHOFF = 28;
    private static final int E_FLAGS = 36;
    private static final int E_PHENTSIZE = 42;
    private static final int E_PHNUM = 44;
    private static final int P_TYPE = 0;
    private static final int P_OFFSET = 4;
    private static final int P_PADDR = 12;
    private static final int P_FILESZ = 16;
    private static final int P_MEMSZ = 20;

    public ProgramFile {
        image = image.clone();
    }

    /** @return une copie de l'image */
    @Override
    public byte[] image() {
        return image.clone();
    }

    /** Un fichier qui commence par la signature ELF est lu comme tel ; tout autre est un binaire brut. */
    public static ProgramFile read(byte[] file) throws ProgramFileException {
        if (file.length == 0) {
            throw new ProgramFileException(Reason.EMPTY);
        }
        if (file.length >= MAGIC.length && Arrays.equals(file, 0, MAGIC.length, MAGIC, 0, MAGIC.length)) {
            return new ProgramFile(elf(file), Format.ELF32);
        }
        if (file.length > Assembler.MAX_IMAGE_BYTES) {
            throw new ProgramFileException(Reason.TOO_LARGE);
        }
        return new ProgramFile(Arrays.copyOf(file, wordAligned(file.length)), Format.RAW);
    }

    private static int wordAligned(int length) {
        return length + 3 & ~3;
    }

    private record Segment(int offset, int address, int length) {
    }

    private static byte[] elf(byte[] file) throws ProgramFileException {
        require(file.length <= MAX_ELF_BYTES, Reason.TOO_LARGE);
        require(file.length >= HEADER_BYTES, Reason.TRUNCATED);
        require(file[E_CLASS] == CLASS_32, Reason.NOT_32_BIT);
        require(file[E_DATA] == LITTLE_ENDIAN, Reason.NOT_LITTLE_ENDIAN);
        ByteBuffer elf = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        require(file[E_IDENT_VERSION] == CURRENT_VERSION && elf.getInt(E_VERSION) == CURRENT_VERSION, Reason.BAD_HEADER);
        require(elf.getShort(E_MACHINE) == MACHINE_RISCV, Reason.NOT_RISCV);
        require(elf.getShort(E_TYPE) == TYPE_EXECUTABLE, Reason.NOT_EXECUTABLE);
        int flags = elf.getInt(E_FLAGS);
        require((flags & FLAG_RVC) == 0, Reason.COMPRESSED);
        require((flags & FLAG_FLOAT_ABI) == 0, Reason.FLOATING_POINT);
        require(elf.getInt(E_ENTRY) == 0, Reason.ENTRY_NOT_ZERO);
        return load(file, segments(file, elf));
    }

    /** Segments à charger, c'est-à-dire ceux qui ont des octets dans le fichier. */
    private static List<Segment> segments(byte[] file, ByteBuffer elf) throws ProgramFileException {
        long table = Integer.toUnsignedLong(elf.getInt(E_PHOFF));
        int entryBytes = Short.toUnsignedInt(elf.getShort(E_PHENTSIZE));
        int count = Short.toUnsignedInt(elf.getShort(E_PHNUM));
        require(count > 0, Reason.NOTHING_TO_LOAD);
        require(count <= MAX_SEGMENTS && entryBytes == PROGRAM_HEADER_BYTES, Reason.BAD_HEADER);
        require(table + (long) count * PROGRAM_HEADER_BYTES <= file.length, Reason.TRUNCATED);
        List<Segment> segments = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int header = (int) table + i * PROGRAM_HEADER_BYTES;
            long offset = Integer.toUnsignedLong(elf.getInt(header + P_OFFSET));
            // Adresse physique : des données initialisées vivent en RAM mais se chargent en ROM.
            long address = Integer.toUnsignedLong(elf.getInt(header + P_PADDR));
            long length = Integer.toUnsignedLong(elf.getInt(header + P_FILESZ));
            long memory = Integer.toUnsignedLong(elf.getInt(header + P_MEMSZ));
            if (elf.getInt(header + P_TYPE) != SEGMENT_LOAD || length == 0) {
                continue; // .bss seule : le programme la met à zéro lui-même
            }
            require(length <= memory, Reason.BAD_HEADER);
            require(offset + length <= file.length, Reason.TRUNCATED);
            require(address + length <= ROM_END, Reason.SEGMENT_OUTSIDE_ROM);
            require(address + length <= Assembler.MAX_IMAGE_BYTES, Reason.TOO_LARGE);
            segments.add(new Segment((int) offset, (int) address, (int) length));
        }
        require(!segments.isEmpty(), Reason.NOTHING_TO_LOAD);
        return segments;
    }

    private static byte[] load(byte[] file, List<Segment> segments) throws ProgramFileException {
        segments.sort((a, b) -> Integer.compare(a.address(), b.address()));
        int end = 0;
        for (Segment segment : segments) {
            require(segment.address() >= end, Reason.OVERLAPPING_SEGMENTS);
            end = segment.address() + segment.length();
        }
        byte[] image = new byte[wordAligned(end)];
        for (Segment segment : segments) {
            System.arraycopy(file, segment.offset(), image, segment.address(), segment.length());
        }
        return image;
    }

    private static void require(boolean condition, Reason reason) throws ProgramFileException {
        if (!condition) {
            throw new ProgramFileException(reason);
        }
    }
}
