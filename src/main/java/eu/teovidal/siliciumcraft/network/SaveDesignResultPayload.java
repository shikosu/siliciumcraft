package eu.teovidal.siliciumcraft.network;

import java.util.List;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → client : réponse à {@link SaveDesignPayload}.
 *
 * @param saved  le plan a été enregistré
 * @param issues défauts qui l'ont fait refuser ; vide si le refus vient d'ailleurs (plan plus en
 *               main, établi trop loin)
 */
public record SaveDesignResultPayload(boolean saved, List<ErcIssue> issues) implements CustomPacketPayload {

    public static final Type<SaveDesignResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "save_design_result"));

    public static final StreamCodec<ByteBuf, SaveDesignResultPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, SaveDesignResultPayload::saved,
            SchematicCodecs.ISSUES_STREAM, SaveDesignResultPayload::issues,
            SaveDesignResultPayload::new);

    public SaveDesignResultPayload {
        issues = SchematicCodecs.truncated(issues);
    }

    @Override
    public Type<SaveDesignResultPayload> type() {
        return TYPE;
    }
}
