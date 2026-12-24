package eu.teovidal.siliciumcraft.network;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.BoardCodecs;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

/**
 * Client → serveur : enregistrer le plan logique édité dans le plan tenu en main. La réponse est un
 * {@link SaveDesignResultPayload}. Un gros plan est découpé par NeoForge, dans les deux sens.
 *
 * @param pinout brochage choisi ; le serveur l'adapte aux ports du plan
 */
public record SaveLogicPayload(BlockPos pos, InteractionHand hand, LogicDesign design,
                               Pinout pinout)
        implements CustomPacketPayload {

    public static final Type<SaveLogicPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "save_logic"));

    public static final StreamCodec<ByteBuf, SaveLogicPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SaveLogicPayload::pos,
            OpenEditorPayload.HAND_CODEC, SaveLogicPayload::hand,
            LogicCodecs.STREAM_CODEC, SaveLogicPayload::design,
            BoardCodecs.PINOUT_STREAM, SaveLogicPayload::pinout,
            SaveLogicPayload::new);

    @Override
    public Type<SaveLogicPayload> type() {
        return TYPE;
    }
}
