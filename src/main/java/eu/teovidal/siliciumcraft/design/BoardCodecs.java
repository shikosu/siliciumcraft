package eu.teovidal.siliciumcraft.design;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.sim.board.BoardFace;
import eu.teovidal.siliciumcraft.sim.board.PinSlot;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Écriture du brochage et des références de plan, sur le disque et sur le réseau. */
public final class BoardCodecs {

    /** Un port par élément de la feuille, au plus. */
    private static final int MAX_PORTS = LogicLimits.MAX_PARTS;
    /** SHA-256 en hexadécimal. */
    private static final int FINGERPRINT_LENGTH = 64;

    private static final Codec<PinSlot> SLOT = RecordCodecBuilder.create(instance -> instance.group(
            CheckedCodecs.enumByName(BoardFace.class).fieldOf("face").forGetter(PinSlot::face),
            Codec.intRange(0, PinSlot.CONDUCTORS - 1).fieldOf("rank").forGetter(PinSlot::firstRank)
    ).apply(instance, PinSlot::new));

    public static final Codec<Pinout> PINOUT = Codec
            .unboundedMap(Codec.sizeLimitedString(LogicLimits.MAX_REF_LENGTH), SLOT)
            .xmap(Pinout::new, Pinout::slots);

    public static final Codec<DesignRef> DESIGN_REF = RecordCodecBuilder.create(instance -> instance.group(
            Codec.sizeLimitedString(LogicLimits.MAX_NAME_LENGTH).fieldOf("name").forGetter(DesignRef::name),
            Codec.sizeLimitedString(FINGERPRINT_LENGTH).fieldOf("sha256").forGetter(DesignRef::fingerprint)
    ).apply(instance, DesignRef::new));

    // ---- Réseau ---------------------------------------------------------

    private static final StreamCodec<ByteBuf, PinSlot> SLOT_STREAM = CheckedCodecs.guarded(
            StreamCodec.composite(
                    CheckedCodecs.enumStream(BoardFace.class), PinSlot::face,
                    ByteBufCodecs.VAR_INT, PinSlot::firstRank,
                    PinSlot::new));

    public static final StreamCodec<ByteBuf, Pinout> PINOUT_STREAM = ByteBufCodecs
            .<ByteBuf, String, PinSlot, Map<String, PinSlot>>map(HashMap::new,
                    ByteBufCodecs.stringUtf8(LogicLimits.MAX_REF_LENGTH), SLOT_STREAM, MAX_PORTS)
            .map(Pinout::new, Pinout::slots);

    public static final StreamCodec<ByteBuf, DesignRef> DESIGN_REF_STREAM = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(LogicLimits.MAX_NAME_LENGTH), DesignRef::name,
            ByteBufCodecs.stringUtf8(FINGERPRINT_LENGTH), DesignRef::fingerprint,
            DesignRef::new);

    private BoardCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
