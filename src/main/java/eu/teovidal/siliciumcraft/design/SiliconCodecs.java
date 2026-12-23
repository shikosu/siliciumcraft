package eu.teovidal.siliciumcraft.design;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.sim.silicon.ChipKey;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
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

    /** Une puce d'avant la livraison 2 de l'industrie n'a pas de boîtier écrit : elle a le plus simple. */
    public static final Codec<SiliconChip> CHIP = RecordCodecBuilder.create(instance -> instance.group(
            CHIP_KEY.fieldOf("key").forGetter(SiliconChip::key),
            ExtraCodecs.POSITIVE_INT.fieldOf("transistors").forGetter(SiliconChip::transistors),
            ExtraCodecs.POSITIVE_INT.fieldOf("pins").forGetter(SiliconChip::pins),
            CheckedCodecs.enumByName(ChipPackage.class).optionalFieldOf("package")
                    .forGetter(chip -> Optional.of(chip.box()))
    ).apply(instance, (key, transistors, pins, box) ->
            new SiliconChip(key, transistors, pins, box.orElse(ChipPackage.simplest(pins)))));

    public static final StreamCodec<ByteBuf, SiliconChip> CHIP_STREAM = StreamCodec.composite(
            CHIP_KEY_STREAM, SiliconChip::key,
            ByteBufCodecs.VAR_INT, SiliconChip::transistors,
            ByteBufCodecs.VAR_INT, SiliconChip::pins,
            CheckedCodecs.enumStream(ChipPackage.class), SiliconChip::box,
            SiliconChip::new);

    public static final Codec<MacroKind> MACRO_KIND = CheckedCodecs.enumByName(MacroKind.class);

    public static final Codec<MacroSpec> MACRO = CheckedCodecs.guarded(
            RecordCodecBuilder.<MacroSpec>create(instance -> instance.group(
                    MACRO_KIND.fieldOf("kind").forGetter(MacroSpec::kind),
                    Codec.LONG.optionalFieldOf("gate_ps", 0L).forGetter(MacroSpec::gateDelayPs),
                    Codec.LONG.optionalFieldOf("register_ps", 0L).forGetter(MacroSpec::registerPs),
                    Codec.LONG.optionalFieldOf("gate_aj", 0L).forGetter(MacroSpec::gateEnergyAj)
            ).apply(instance, MacroSpec::new)));

    public static final StreamCodec<ByteBuf, MacroSpec> MACRO_STREAM = CheckedCodecs.guarded(
            StreamCodec.composite(
                    CheckedCodecs.enumStream(MacroKind.class), MacroSpec::kind,
                    ByteBufCodecs.VAR_LONG, MacroSpec::gateDelayPs,
                    ByteBufCodecs.VAR_LONG, MacroSpec::registerPs,
                    ByteBufCodecs.VAR_LONG, MacroSpec::gateEnergyAj,
                    MacroSpec::new));

    private SiliconCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
