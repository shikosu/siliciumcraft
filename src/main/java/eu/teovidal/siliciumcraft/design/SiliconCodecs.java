package eu.teovidal.siliciumcraft.design;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;

/** Écriture des masques, des wafers et des puces, sur le disque et sur le réseau. */
public final class SiliconCodecs {

    /** SHA-256 en hexadécimal. */
    private static final int FINGERPRINT_LENGTH = 64;

    public static final Codec<Lithography> TIER = CheckedCodecs.enumByName(Lithography.class);
    public static final StreamCodec<ByteBuf, Lithography> TIER_STREAM = CheckedCodecs.enumStream(Lithography.class);

    public static final Codec<MaskSet> MASKS = RecordCodecBuilder.create(instance -> instance.group(
            BoardCodecs.DESIGN_REF.fieldOf("design").forGetter(MaskSet::design),
            TIER.fieldOf("tier").forGetter(MaskSet::tier)
    ).apply(instance, MaskSet::new));

    public static final StreamCodec<ByteBuf, MaskSet> MASKS_STREAM = StreamCodec.composite(
            BoardCodecs.DESIGN_REF_STREAM, MaskSet::design,
            TIER_STREAM, MaskSet::tier,
            MaskSet::new);

    public static final Codec<WaferState> WAFER = CheckedCodecs.guarded(
            RecordCodecBuilder.<WaferState>create(instance -> instance.group(
                    MASKS.optionalFieldOf("masks").forGetter(WaferState::masks),
                    ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("steps", 0).forGetter(WaferState::stepsDone),
                    Codec.BOOL.optionalFieldOf("exposed", false).forGetter(WaferState::exposed),
                    ExtraCodecs.NON_NEGATIVE_INT.fieldOf("defects").forGetter(WaferState::defects)
            ).apply(instance, WaferState::new)));

    public static final StreamCodec<ByteBuf, WaferState> WAFER_STREAM = CheckedCodecs.guarded(
            StreamCodec.composite(
                    ByteBufCodecs.optional(MASKS_STREAM), WaferState::masks,
                    ByteBufCodecs.VAR_INT, WaferState::stepsDone,
                    ByteBufCodecs.BOOL, WaferState::exposed,
                    ByteBufCodecs.VAR_INT, WaferState::defects,
                    WaferState::new));

    public static final Codec<ChipKey> CHIP_KEY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.sizeLimitedString(FINGERPRINT_LENGTH).fieldOf("sha256").forGetter(ChipKey::fingerprint),
            TIER.fieldOf("tier").forGetter(ChipKey::tier)
    ).apply(instance, ChipKey::new));

    public static final StreamCodec<ByteBuf, ChipKey> CHIP_KEY_STREAM = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(FINGERPRINT_LENGTH), ChipKey::fingerprint,
            TIER_STREAM, ChipKey::tier,
            ChipKey::new);

    public static final Codec<SiliconChip> CHIP = RecordCodecBuilder.create(instance -> instance.group(
            CHIP_KEY.fieldOf("key").forGetter(SiliconChip::key),
            ExtraCodecs.POSITIVE_INT.fieldOf("transistors").forGetter(SiliconChip::transistors),
            ExtraCodecs.POSITIVE_INT.fieldOf("pins").forGetter(SiliconChip::pins)
    ).apply(instance, SiliconChip::new));

    public static final StreamCodec<ByteBuf, SiliconChip> CHIP_STREAM = StreamCodec.composite(
            CHIP_KEY_STREAM, SiliconChip::key,
            ByteBufCodecs.VAR_INT, SiliconChip::transistors,
            ByteBufCodecs.VAR_INT, SiliconChip::pins,
            SiliconChip::new);

    private SiliconCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
