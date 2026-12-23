package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.cpu.Computer;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client vers serveur : remise à zéro, marche, pause ou pas à pas. */
public record ComputerControlPayload(BlockPos pos, Computer.Control control) implements CustomPacketPayload {

    public static final Type<ComputerControlPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "computer_control"));

    /** Un numéro hors de la liste est refusé au décodage. */
    public static final StreamCodec<ByteBuf, ComputerControlPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerControlPayload::pos,
            ByteBufCodecs.VAR_INT.map(i -> Computer.Control.values()[i], Computer.Control::ordinal),
            ComputerControlPayload::control,
            ComputerControlPayload::new);

    @Override
    public Type<ComputerControlPayload> type() {
        return TYPE;
    }
}
