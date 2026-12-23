package eu.teovidal.siliciumcraft.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.cpu.CpuTrap;
import eu.teovidal.siliciumcraft.sim.cpu.Monitor;
import eu.teovidal.siliciumcraft.sim.cpu.Rv32Core;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur vers client : état de l'ordinateur accolé.
 *
 * @param connected un ordinateur touche le terminal
 * @param monitor   vide s'il n'y en a pas, ou s'il ne peut pas fonctionner
 */
public record ComputerStatusPayload(BlockPos pos, boolean connected, Optional<Monitor> monitor, double speed,
                                    double powerW) implements CustomPacketPayload {

    public static final Type<ComputerStatusPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "computer_status"));

    public static final StreamCodec<ByteBuf, ComputerStatusPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, status) -> {
                BlockPos.STREAM_CODEC.encode(buffer, status.pos);
                buffer.writeBoolean(status.connected);
                buffer.writeBoolean(status.monitor.isPresent());
                status.monitor.ifPresent(monitor -> write(buffer, monitor));
                buffer.writeDouble(status.speed);
                buffer.writeDouble(status.powerW);
            },
            buffer -> new ComputerStatusPayload(BlockPos.STREAM_CODEC.decode(buffer), buffer.readBoolean(),
                    buffer.readBoolean() ? Optional.of(read(buffer)) : Optional.empty(),
                    buffer.readDouble(), buffer.readDouble()));

    private static void write(ByteBuf buffer, Monitor monitor) {
        buffer.writeInt(monitor.pc());
        monitor.registers().forEach(buffer::writeInt);
        buffer.writeByte(monitor.stop().map(Enum::ordinal).orElse(-1));
        buffer.writeInt(monitor.stopValue());
        buffer.writeBoolean(monitor.paused());
        buffer.writeDouble(monitor.frequencyHz());
    }

    private static Monitor read(ByteBuf buffer) {
        int pc = buffer.readInt();
        List<Integer> registers = new ArrayList<>(Rv32Core.REGISTER_COUNT);
        for (int i = 0; i < Rv32Core.REGISTER_COUNT; i++) {
            registers.add(buffer.readInt());
        }
        int stop = buffer.readByte();
        if (stop >= CpuTrap.Cause.values().length) {
            throw new DecoderException("Cause d'arrêt inconnue : " + stop);
        }
        return new Monitor(pc, registers, stop < 0 ? Optional.empty() : Optional.of(CpuTrap.Cause.values()[stop]),
                buffer.readInt(), buffer.readBoolean(), buffer.readDouble());
    }

    @Override
    public Type<ComputerStatusPayload> type() {
        return TYPE;
    }
}
