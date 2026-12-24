package eu.teovidal.siliciumcraft.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.block.ChassisStatus;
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
 * @param status  ce que fait l'ordinateur ; vide si aucun ne touche le terminal
 * @param monitor vide s'il n'y en a pas, ou s'il ne peut pas fonctionner
 */
public record ComputerStatusPayload(BlockPos pos, Optional<ChassisStatus> status, Optional<Monitor> monitor,
                                    double speed, double powerW) implements CustomPacketPayload {

    public static final Type<ComputerStatusPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "computer_status"));

    public static final StreamCodec<ByteBuf, ComputerStatusPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                BlockPos.STREAM_CODEC.encode(buffer, payload.pos);
                buffer.writeByte(payload.status.map(Enum::ordinal).orElse(-1));
                buffer.writeBoolean(payload.monitor.isPresent());
                payload.monitor.ifPresent(monitor -> write(buffer, monitor));
                buffer.writeDouble(payload.speed);
                buffer.writeDouble(payload.powerW);
            },
            buffer -> new ComputerStatusPayload(BlockPos.STREAM_CODEC.decode(buffer), readStatus(buffer),
                    buffer.readBoolean() ? Optional.of(read(buffer)) : Optional.empty(),
                    buffer.readDouble(), buffer.readDouble()));

    public boolean connected() {
        return status.isPresent();
    }

    private static Optional<ChassisStatus> readStatus(ByteBuf buffer) {
        int status = buffer.readByte();
        if (status >= ChassisStatus.values().length) {
            throw new DecoderException("État d'ordinateur inconnu : " + status);
        }
        return status < 0 ? Optional.empty() : Optional.of(ChassisStatus.values()[status]);
    }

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
