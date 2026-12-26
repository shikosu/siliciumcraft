package eu.teovidal.siliciumcraft.network;

import java.util.Optional;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.certification.CertificationCodecs;
import eu.teovidal.siliciumcraft.menu.CertificationBenchMenu;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Serveur → client : verdict du banc de certification dont l'écran est ouvert.
 *
 * @param containerId menu concerné ; le paquet est ignoré s'il est fermé
 * @param verdict     vide quand le banc n'en a plus
 */
public record CertificationVerdictPayload(int containerId, Optional<CertificationReport> verdict)
        implements CustomPacketPayload {

    public static final Type<CertificationVerdictPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SiliciumCraft.MODID, "certification_verdict"));

    public static final StreamCodec<ByteBuf, CertificationVerdictPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CertificationVerdictPayload::containerId,
            ByteBufCodecs.optional(CertificationCodecs.REPORT_STREAM), CertificationVerdictPayload::verdict,
            CertificationVerdictPayload::new);

    @Override
    public Type<CertificationVerdictPayload> type() {
        return TYPE;
    }

    /** Réception : le menu est commun aux deux côtés, aucune classe du client n'est touchée. */
    static void handle(CertificationVerdictPayload payload, IPayloadContext context) {
        if (context.player().containerMenu instanceof CertificationBenchMenu menu
                && menu.containerId == payload.containerId()) {
            menu.showVerdict(payload.verdict());
        }
    }
}
