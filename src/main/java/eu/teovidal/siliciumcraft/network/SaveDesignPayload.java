package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.BoardCodecs;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/**
 * Client → serveur : enregistrer le schéma édité dans le plan tenu en main.
 *
 * @param pinout brochage choisi ; le serveur l'adapte aux ports du plan
 */
public record SaveDesignPayload(BlockPos pos, InteractionHand hand, SchematicDesign design,
                                Pinout pinout)
        implements CustomPacketPayload {

    public static final Type<SaveDesignPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "save_design"));

    public static final StreamCodec<ByteBuf, SaveDesignPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SaveDesignPayload::pos,
            OpenEditorPayload.HAND_CODEC, SaveDesignPayload::hand,
            SchematicCodecs.STREAM_CODEC, SaveDesignPayload::design,
            BoardCodecs.PINOUT_STREAM, SaveDesignPayload::pinout,
            SaveDesignPayload::new);

    @Override
    public Type<SaveDesignPayload> type() {
        return TYPE;
    }
}
