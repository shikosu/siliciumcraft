package eu.teovidal.siliciumcraft.client;

import java.util.Arrays;

import eu.teovidal.siliciumcraft.network.ChunkAssembler;
import eu.teovidal.siliciumcraft.network.UploadChunkPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;

/** Envoie un fichier au serveur, un morceau par tick. */
public final class UploadSender {

    private final BlockPos pos;
    private final InteractionHand hand;
    private final String name;
    private final boolean source;
    private final byte[] data;
    private int offset;

    public UploadSender(BlockPos pos, InteractionHand hand, String name, boolean source, byte[] data) {
        this.pos = pos;
        this.hand = hand;
        this.name = name;
        this.source = source;
        this.data = data;
    }

    /** Envoie le morceau suivant, s'il en reste. */
    public void pump() {
        if (offset < data.length) {
            int end = Math.min(data.length, offset + ChunkAssembler.CHUNK_BYTES);
            PacketDistributor.sendToServer(new UploadChunkPayload(pos, hand, name, source, data.length, offset,
                    Arrays.copyOfRange(data, offset, end)));
            offset = end;
        }
    }

    public boolean sent() {
        return offset >= data.length;
    }

    public int percent() {
        return (int) (100L * offset / Math.max(1, data.length));
    }
}
