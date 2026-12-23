package eu.teovidal.siliciumcraft.sim.cpu.cert;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Core;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Encoding;

/**
 * Programme RV32I pseudo-aléatoire, dérivé d'une graine que le joueur ne choisit pas : un circuit qui
 * réciterait la suite rv32ui échoue ici. {@link Random} est spécifié par Java : la même graine donne
 * partout le même programme.
 *
 * <pre>
 *   initialisation   x1 … x30 reçoivent une valeur, x31 = adresse des données
 *   blocs            calculs, accès mémoire, sauts en avant, petites boucles
 *   fin              les 31 registres sont écrits en mémoire, puis ECALL
 * </pre>
 *
 * Il se termine toujours : les sauts vont en avant, et les boucles comptent dans x30, qu'elles seules
 * modifient.
 */
final class RandomProgram {

    /** Longueur visée du programme, en instructions. */
    static final int LENGTH = 2_000;
    /** Début des données, en octets : loin du code. */
    static final int DATA_ADDRESS = 0x8000;
    static final int DATA_BYTES = 4_096;
    /** Marge d'exécution : les boucles répètent au plus quatre fois quelques instructions. */
    private static final int MAX_STEPS = 8 * LENGTH;

    private static final int T_JUMP = 29;
    private static final int T_COUNT = 30;
    private static final int T_BASE = 31;
    /** Milieu des données : les décalages de 12 bits signés les couvrent toutes. */
    private static final int BASE_VALUE = DATA_ADDRESS + DATA_BYTES / 2;
    /** Un saut enjambe au plus ce nombre de blocs. */
    private static final int MAX_SKIP = 3;
    private static final int[] CORNERS = {0, 1, -1, 2, Integer.MIN_VALUE, Integer.MAX_VALUE, 0x0000_FF80,
        0xFFFF_8000, 0x7F, -128};

    /** Saut en attente de l'adresse de son bloc d'arrivée. */
    private record Fixup(int at, int targetBlock, int kind, int bit) {
    }

    private static final int BRANCH = 0;
    private static final int JAL = 1;
    private static final int JALR = 2;

    private final Random random;
    private final List<Integer> code = new ArrayList<>();
    private final List<Integer> blockStarts = new ArrayList<>();
    private final List<Fixup> fixups = new ArrayList<>();

    private RandomProgram(long seed) {
        random = new Random(seed);
    }

    /** @return l'image mémoire, chargée à l'adresse 0 : le code, puis des données aléatoires */
    static byte[] generate(long seed) {
        RandomProgram program = new RandomProgram(seed);
        byte[] image = program.build();
        verify(image);
        return image;
    }

    private byte[] build() {
        for (int rd = 1; rd < T_BASE; rd++) {
            loadConstant(rd, random.nextBoolean() ? CORNERS[random.nextInt(CORNERS.length)] : random.nextInt());
        }
        loadConstant(T_BASE, BASE_VALUE);
        int epilogue = 32; // 31 écritures et ECALL
        while (code.size() < LENGTH - epilogue) {
            blockStarts.add(code.size());
            block();
        }
        blockStarts.add(code.size());
        for (int register = 1; register < 32; register++) {
            code.add(sType(2, T_BASE, register, 4 * register));
        }
        code.add(Rv32Encoding.ECALL_WORD);
        fixups.forEach(this::resolve);

        ByteBuffer image = ByteBuffer.allocate(DATA_ADDRESS + DATA_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        code.forEach(image::putInt);
        for (int address = DATA_ADDRESS; address < DATA_ADDRESS + DATA_BYTES; address += 4) {
            image.putInt(address, random.nextInt());
        }
        return image.array();
    }

    private void block() {
        int choice = random.nextInt(100);
        if (choice < 72) {
            simple();
        } else if (choice < 86) {
            int[] funct3 = {0, 1, 4, 5, 6, 7};
            fixups.add(new Fixup(code.size(), target(), BRANCH, 0));
            int rs1 = source();
            // Des branchements pris et non pris : une fois sur quatre, les deux opérandes sont égaux.
            code.add(Rv32Encoding.BRANCH | funct3[random.nextInt(funct3.length)] << 12 | rs1 << 15
                    | (random.nextInt(4) == 0 ? rs1 : source()) << 20);
        } else if (choice < 90) {
            fixups.add(new Fixup(code.size(), target(), JAL, 0));
            code.add(Rv32Encoding.JAL | destination() << 7);
        } else if (choice < 94) {
            // Le bit 0 de la cible doit être ignoré par JALR : on le met à 1 une fois sur deux.
            code.add(Rv32Encoding.AUIPC | T_JUMP << 7);
            fixups.add(new Fixup(code.size(), target(), JALR, random.nextInt(2)));
            code.add(Rv32Encoding.JALR | destination() << 7 | T_JUMP << 15);
        } else {
            code.add(iType(Rv32Encoding.OP_IMM, T_COUNT, 0, 0, 2 + random.nextInt(3)));
            int start = code.size();
            for (int i = 2 + random.nextInt(3); i > 0; i--) {
                simple();
            }
            code.add(iType(Rv32Encoding.OP_IMM, T_COUNT, 0, T_COUNT, -1));
            code.add(bType(start - code.size()) | 1 << 12 | T_COUNT << 15); // bne x30, x0
        }
    }

    /** Une instruction qui continue à la suivante. */
    private void simple() {
        int choice = random.nextInt(100);
        if (choice < 32) {
            int funct3 = random.nextInt(8);
            boolean alternate = (funct3 == 0 || funct3 == 5) && random.nextBoolean();
            code.add(Rv32Encoding.OP | destination() << 7 | funct3 << 12 | source() << 15 | source() << 20
                    | (alternate ? Rv32Encoding.FUNCT7_ALTERNATE << 25 : 0));
        } else if (choice < 60) {
            int funct3 = random.nextInt(8);
            int immediate = random.nextInt(4096) - 2048;
            if (funct3 == 1 || funct3 == 5) {
                immediate = random.nextInt(32)
                        | (funct3 == 5 && random.nextBoolean() ? Rv32Encoding.FUNCT7_ALTERNATE << 5 : 0);
            }
            code.add(iType(Rv32Encoding.OP_IMM, destination(), funct3, source(), immediate));
        } else if (choice < 66) {
            int opcode = random.nextBoolean() ? Rv32Encoding.LUI : Rv32Encoding.AUIPC;
            code.add(opcode | destination() << 7 | random.nextInt() & 0xFFFF_F000);
        } else if (choice < 68) {
            code.add(Rv32Encoding.MISC_MEM);
        } else if (choice < 85) {
            int[] funct3 = {0, 1, 2, 4, 5};
            int kind = funct3[random.nextInt(funct3.length)];
            code.add(iType(Rv32Encoding.LOAD, destination(), kind, T_BASE, offset(kind & 3)));
        } else {
            int kind = random.nextInt(3);
            code.add(sType(kind, T_BASE, source(), offset(kind)));
        }
    }

    /** Décalage aligné dans la zone de données ; souvent près de la base, pour relire ce qu'on a écrit. */
    private int offset(int log2Bytes) {
        int offset = random.nextInt(2) == 0 ? random.nextInt(64) - 32 : random.nextInt(4096) - 2048;
        return offset >> log2Bytes << log2Bytes;
    }

    private int destination() {
        return random.nextInt(T_JUMP);
    }

    private int source() {
        return random.nextInt(32);
    }

    private int target() {
        return blockStarts.size() + random.nextInt(MAX_SKIP + 1);
    }

    private void loadConstant(int rd, int value) {
        // ADDI étend son signe : la partie haute compense quand le bit 11 vaut 1.
        code.add(Rv32Encoding.LUI | rd << 7 | value + 0x800 & 0xFFFF_F000);
        code.add(iType(Rv32Encoding.OP_IMM, rd, 0, rd, value << 20 >> 20));
    }

    private void resolve(Fixup fixup) {
        int target = blockStarts.get(Math.min(fixup.targetBlock(), blockStarts.size() - 1));
        int at = fixup.at();
        int word = code.get(at);
        code.set(at, word | switch (fixup.kind()) {
            case BRANCH -> bType(target - at) & ~0x7F;
            case JAL -> jType(target - at);
            default -> (4 * (target - at + 1) + fixup.bit()) << 20; // depuis l'AUIPC qui précède
        });
    }

    private static int iType(int opcode, int rd, int funct3, int rs1, int immediate) {
        return opcode | rd << 7 | funct3 << 12 | rs1 << 15 | immediate << 20;
    }

    private static int sType(int funct3, int rs1, int rs2, int immediate) {
        return Rv32Encoding.STORE | (immediate & 31) << 7 | funct3 << 12 | rs1 << 15 | rs2 << 20
                | (immediate >> 5) << 25;
    }

    /** @return un branchement BEQ x0, x0 à cette distance, en instructions */
    private static int bType(int words) {
        int offset = 4 * words;
        return Rv32Encoding.BRANCH | (offset >> 11 & 1) << 7 | (offset >> 1 & 0xF) << 8
                | (offset >> 5 & 0x3F) << 25 | (offset >> 12 & 1) << 31;
    }

    private static int jType(int words) {
        int offset = 4 * words;
        return offset & 0xF_F000 | (offset >> 11 & 1) << 20 | (offset >> 1 & 0x3FF) << 21
                | (offset >> 20 & 1) << 31;
    }

    /** Le programme doit s'exécuter entièrement sur le processeur de référence : sinon c'est un bug du mod. */
    private static void verify(byte[] image) {
        Rv32Core core = new Rv32Core();
        WordMemory memory = new WordMemory(image);
        for (int step = 0; step < MAX_STEPS; step++) {
            try {
                core.step(memory);
            } catch (CpuTrap trap) {
                if (trap.reason() == CpuTrap.Cause.ECALL) {
                    return;
                }
                throw new IllegalStateException("Programme aléatoire impossible", trap);
            }
        }
        throw new IllegalStateException("Programme aléatoire sans fin");
    }
}
