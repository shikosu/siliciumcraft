package eu.teovidal.siliciumcraft.client;

import java.util.Arrays;

import eu.teovidal.siliciumcraft.design.BlobStore;
import eu.teovidal.siliciumcraft.network.TerminalPayloadHandlers;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFile;
import eu.teovidal.siliciumcraft.sim.cpu.asm.ProgramFileException;

/** Ce que le client envoie pour un programme compilé. */
public final class UploadFiles {

    private static final byte[] ELF_MAGIC = {0x7F, 'E', 'L', 'F'};

    private UploadFiles() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return la plus grosse taille de fichier qui mérite d'être lue, d'après son début */
    public static int maxFileBytes(byte[] start) {
        return isElf(start) ? ProgramFile.MAX_ELF_BYTES : BlobStore.MAX_BLOB_BYTES;
    }

    private static boolean isElf(byte[] start) {
        return start.length >= ELF_MAGIC.length
                && Arrays.equals(start, 0, ELF_MAGIC.length, ELF_MAGIC, 0, ELF_MAGIC.length);
    }

    /**
     * Un ELF compilé avec ses symboles dépasse souvent la limite d'un envoi alors que son programme est petit :
     * le client en tire alors l'image à plat, que le serveur contrôle comme tout binaire brut. Tout autre
     * fichier part tel quel, et le serveur l'analyse.
     *
     * @return ce qu'il faut envoyer ; jamais plus de {@link BlobStore#MAX_BLOB_BYTES} octets
     * @throws ProgramFileException si le fichier n'est pas un programme acceptable
     */
    public static byte[] binary(byte[] file) throws ProgramFileException {
        byte[] image = ProgramFile.read(file).image();
        if (file.length <= BlobStore.MAX_BLOB_BYTES) {
            return file;
        }
        if (image.length > TerminalPayloadHandlers.MAX_PROGRAM_BYTES) {
            throw new ProgramFileException(ProgramFileException.Reason.TOO_LARGE);
        }
        return image;
    }
}
