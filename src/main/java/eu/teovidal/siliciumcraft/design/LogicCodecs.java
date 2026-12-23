package eu.teovidal.siliciumcraft.design;

import static eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits.MAX_CHIPS;
import static eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits.MAX_GATE_MODELS;
import static eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits.MAX_NAME_LENGTH;
import static eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits.MAX_PARTS;
import static eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits.MAX_REF_LENGTH;
import static eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits.MAX_WIDTH;
import static eu.teovidal.siliciumcraft.sim.logicsheet.LogicLimits.MAX_WIRES;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.progression.InventionCodecs;
import eu.teovidal.siliciumcraft.sim.invention.GateUnderTest;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicElement;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicPart;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicSheet;
import eu.teovidal.siliciumcraft.sim.logicsheet.Repeat;
import eu.teovidal.siliciumcraft.sim.logicsheet.Slice;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Sérialisation d'un plan logique, sur les mêmes principes que {@link SchematicCodecs} : seules la
 * forme et les tailles ({@code LogicLimits}) sont vérifiées ici, à l'identique sur disque et sur le
 * réseau. Le sens du plan est vérifié par {@code LogicValidator}.
 */
public final class LogicCodecs {

    /** Valeur de la clé « type » d'un élément. */
    private enum Kind {
        GATE, INPUT, OUTPUT, CONSTANT, CLOCK, SPLITTER, CHIP, LABEL, SLICER;

        static Kind of(LogicElement element) {
            return switch (element) {
                case LogicElement.Gate gate -> GATE;
                case LogicElement.Input input -> INPUT;
                case LogicElement.Output output -> OUTPUT;
                case LogicElement.Constant constant -> CONSTANT;
                case LogicElement.Clock clock -> CLOCK;
                case LogicElement.Splitter splitter -> SPLITTER;
                case LogicElement.Chip chip -> CHIP;
                case LogicElement.Label label -> LABEL;
                case LogicElement.Slicer slicer -> SLICER;
            };
        }
    }

    private static final Codec<String> NAME = Codec.sizeLimitedString(MAX_NAME_LENGTH);
    private static final Codec<Integer> WIDTH = Codec.intRange(1, MAX_WIDTH);

    private static final Codec<Integer> BIT = Codec.intRange(0, MAX_WIDTH - 1);

    // ---- Disque ---------------------------------------------------------

    /** Absents d'un élément non répété : les plans d'avant la répétition s'écrivent comme avant. */
    private static final MapCodec<Integer> COPIES =
            Codec.intRange(1, Repeat.MAX_COPIES).optionalFieldOf("copies", 1);
    private static final MapCodec<List<String>> COMMON = Codec.sizeLimitedString(MAX_REF_LENGTH)
            .listOf(0, MAX_PARTS).optionalFieldOf("common", List.of());

    private static final Codec<Slice> SLICE = RecordCodecBuilder.create(instance -> instance.group(
            BIT.fieldOf("high").forGetter(Slice::high),
            BIT.fieldOf("low").forGetter(Slice::low),
            Codec.BOOL.optionalFieldOf("tied", false).forGetter(Slice::tied)
    ).apply(instance, Slice::new));

    private static MapCodec<? extends LogicElement> codecOf(Kind kind) {
        return switch (kind) {
            case GATE -> RecordCodecBuilder.<LogicElement.Gate>mapCodec(instance -> instance.group(
                    UUIDUtil.CODEC.fieldOf("model").forGetter(LogicElement.Gate::modelId),
                    COPIES.forGetter(gate -> gate.repeat().copies()),
                    COMMON.forGetter(gate -> gate.repeat().common())
            ).apply(instance, (model, copies, common) ->
                    new LogicElement.Gate(model, new Repeat(copies, common))));
            case INPUT -> WIDTH.fieldOf("width").xmap(LogicElement.Input::new, LogicElement.Input::width);
            case OUTPUT -> WIDTH.fieldOf("width").xmap(LogicElement.Output::new, LogicElement.Output::width);
            case CONSTANT -> RecordCodecBuilder.<LogicElement.Constant>mapCodec(instance -> instance.group(
                    WIDTH.fieldOf("width").forGetter(LogicElement.Constant::width),
                    Codec.INT.fieldOf("value").forGetter(LogicElement.Constant::value)
            ).apply(instance, LogicElement.Constant::new));
            case CLOCK -> RecordCodecBuilder.<LogicElement.Clock>mapCodec(instance -> instance.group(
                    Codec.LONG.fieldOf("half_period_ps").forGetter(LogicElement.Clock::halfPeriodPs),
                    Codec.BOOL.optionalFieldOf("quartz", false).forGetter(LogicElement.Clock::quartz)
            ).apply(instance, LogicElement.Clock::new));
            case SPLITTER -> WIDTH.fieldOf("width")
                    .xmap(LogicElement.Splitter::new, LogicElement.Splitter::width);
            case CHIP -> RecordCodecBuilder.<LogicElement.Chip>mapCodec(instance -> instance.group(
                    NAME.fieldOf("sheet").forGetter(LogicElement.Chip::sheetName),
                    COPIES.forGetter(chip -> chip.repeat().copies()),
                    COMMON.forGetter(chip -> chip.repeat().common())
            ).apply(instance, (sheet, copies, common) ->
                    new LogicElement.Chip(sheet, new Repeat(copies, common))));
            case LABEL -> RecordCodecBuilder.<LogicElement.Label>mapCodec(instance -> instance.group(
                    NAME.fieldOf("name").forGetter(LogicElement.Label::name),
                    WIDTH.fieldOf("width").forGetter(LogicElement.Label::width)
            ).apply(instance, LogicElement.Label::new));
            case SLICER -> RecordCodecBuilder.<LogicElement.Slicer>mapCodec(instance -> instance.group(
                    WIDTH.fieldOf("width").forGetter(LogicElement.Slicer::width),
                    SLICE.listOf(1, Slice.MAX_SLICES).fieldOf("slices").forGetter(LogicElement.Slicer::slices)
            ).apply(instance, LogicElement.Slicer::new));
        };
    }

    private static final Codec<LogicElement> ELEMENT = CheckedCodecs.enumByName(Kind.class)
            .dispatch("type", Kind::of, LogicCodecs::codecOf);

    private static final Codec<LogicPart> PART = RecordCodecBuilder.create(instance -> instance.group(
            ELEMENT.fieldOf("element").forGetter(LogicPart::element),
            Codec.INT.fieldOf("x").forGetter(LogicPart::x),
            Codec.INT.fieldOf("y").forGetter(LogicPart::y),
            SchematicCodecs.ORIENTATION.optionalFieldOf("orientation", Orientation.R0)
                    .forGetter(LogicPart::orientation),
            Codec.sizeLimitedString(MAX_REF_LENGTH).fieldOf("ref").forGetter(LogicPart::ref)
    ).apply(instance, LogicPart::new));

    private static final Codec<LogicSheet> SHEET = RecordCodecBuilder.create(instance -> instance.group(
            NAME.fieldOf("name").forGetter(LogicSheet::name),
            PART.listOf(0, MAX_PARTS).fieldOf("parts").forGetter(LogicSheet::parts),
            SchematicCodecs.WIRE.listOf(0, MAX_WIRES).fieldOf("wires").forGetter(LogicSheet::wires)
    ).apply(instance, LogicSheet::new));

    private static final Codec<GateModel> GATE_MODEL = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(GateModel::id),
            NAME.fieldOf("name").forGetter(GateModel::name),
            CheckedCodecs.enumByName(GateType.class).fieldOf("gate").forGetter(GateModel::type),
            Codec.intRange(1, GateUnderTest.MAX_INPUTS).fieldOf("inputs").forGetter(GateModel::inputCount),
            InventionCodecs.SPECS.fieldOf("specs").forGetter(GateModel::specs),
            InventionCodecs.BOM.optionalFieldOf("bom", Bom.EMPTY).forGetter(GateModel::bom)
    ).apply(instance, GateModel::new));

    /** {@code guarded} : des mesures impossibles donnent une erreur de codec. */
    public static final Codec<LogicDesign> CODEC = CheckedCodecs.guarded(
            RecordCodecBuilder.create(instance -> instance.group(
                    SHEET.fieldOf("sheet").forGetter(LogicDesign::sheet),
                    SHEET.listOf(0, MAX_CHIPS).fieldOf("chips").forGetter(LogicDesign::chips),
                    GATE_MODEL.listOf(0, MAX_GATE_MODELS).fieldOf("gate_models")
                            .forGetter(LogicDesign::gateModels),
                    Codec.unboundedMap(NAME, SiliconCodecs.TIER).optionalFieldOf("silicon", Map.of())
                            .forGetter(LogicDesign::silicon)
            ).apply(instance, LogicDesign::new)));

    // ---- Réseau ---------------------------------------------------------

    private static final StreamCodec<ByteBuf, String> NAME_STREAM = ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH);

    /** Comme {@link #WIDTH} : un éclateur d'un milliard de bits ne doit pas même être décodé. */
    private static final StreamCodec<ByteBuf, Integer> WIDTH_STREAM = CheckedCodecs.guarded(
            ByteBufCodecs.VAR_INT.map(LogicCodecs::checkWidth, width -> width));

    private static int checkWidth(int width) {
        if (width < 1 || width > MAX_WIDTH) {
            throw new IllegalArgumentException("Largeur de bus hors limites : " + width);
        }
        return width;
    }

    private static final StreamCodec<ByteBuf, Slice> SLICE_STREAM = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Slice::high,
            ByteBufCodecs.VAR_INT, Slice::low,
            ByteBufCodecs.BOOL, Slice::tied,
            Slice::new);

    private static final StreamCodec<ByteBuf, Repeat> REPEAT_STREAM = StreamCodec.composite(
            CheckedCodecs.guarded(ByteBufCodecs.VAR_INT.map(LogicCodecs::checkCopies, copies -> copies)),
            Repeat::copies,
            ByteBufCodecs.stringUtf8(MAX_REF_LENGTH).apply(ByteBufCodecs.list(MAX_PARTS)), Repeat::common,
            Repeat::new);

    private static int checkCopies(int copies) {
        if (copies < 1 || copies > Repeat.MAX_COPIES) {
            throw new IllegalArgumentException("Nombre de copies hors limites : " + copies);
        }
        return copies;
    }

    private static StreamCodec<ByteBuf, ? extends LogicElement> streamOf(Kind kind) {
        return switch (kind) {
            case GATE -> StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC, LogicElement.Gate::modelId,
                    REPEAT_STREAM, LogicElement.Gate::repeat,
                    LogicElement.Gate::new);
            case INPUT -> WIDTH_STREAM.map(LogicElement.Input::new, LogicElement.Input::width);
            case OUTPUT -> WIDTH_STREAM.map(LogicElement.Output::new, LogicElement.Output::width);
            case CONSTANT -> StreamCodec.composite(
                    WIDTH_STREAM, LogicElement.Constant::width,
                    ByteBufCodecs.VAR_INT, LogicElement.Constant::value,
                    LogicElement.Constant::new);
            case CLOCK -> StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG, LogicElement.Clock::halfPeriodPs,
                    ByteBufCodecs.BOOL, LogicElement.Clock::quartz,
                    LogicElement.Clock::new);
            case SPLITTER -> WIDTH_STREAM.map(LogicElement.Splitter::new, LogicElement.Splitter::width);
            case CHIP -> StreamCodec.composite(
                    NAME_STREAM, LogicElement.Chip::sheetName,
                    REPEAT_STREAM, LogicElement.Chip::repeat,
                    LogicElement.Chip::new);
            case LABEL -> StreamCodec.composite(
                    NAME_STREAM, LogicElement.Label::name,
                    WIDTH_STREAM, LogicElement.Label::width,
                    LogicElement.Label::new);
            case SLICER -> StreamCodec.composite(
                    WIDTH_STREAM, LogicElement.Slicer::width,
                    SLICE_STREAM.apply(ByteBufCodecs.list(Slice.MAX_SLICES)), LogicElement.Slicer::slices,
                    LogicElement.Slicer::new);
        };
    }

    private static final StreamCodec<ByteBuf, LogicElement> ELEMENT_STREAM = CheckedCodecs.enumStream(Kind.class)
            .dispatch(Kind::of, LogicCodecs::streamOf);

    private static final StreamCodec<ByteBuf, LogicPart> PART_STREAM = StreamCodec.composite(
            ELEMENT_STREAM, LogicPart::element,
            ByteBufCodecs.VAR_INT, LogicPart::x,
            ByteBufCodecs.VAR_INT, LogicPart::y,
            CheckedCodecs.enumStream(Orientation.class), LogicPart::orientation,
            ByteBufCodecs.stringUtf8(MAX_REF_LENGTH), LogicPart::ref,
            LogicPart::new);

    private static final StreamCodec<ByteBuf, LogicSheet> SHEET_STREAM = StreamCodec.composite(
            NAME_STREAM, LogicSheet::name,
            PART_STREAM.apply(ByteBufCodecs.list(MAX_PARTS)), LogicSheet::parts,
            SchematicCodecs.WIRE_STREAM.apply(ByteBufCodecs.list(MAX_WIRES)), LogicSheet::wires,
            LogicSheet::new);

    private static final StreamCodec<ByteBuf, GateModel> GATE_MODEL_STREAM = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, GateModel::id,
            NAME_STREAM, GateModel::name,
            CheckedCodecs.enumStream(GateType.class), GateModel::type,
            ByteBufCodecs.VAR_INT, GateModel::inputCount,
            InventionCodecs.SPECS_STREAM, GateModel::specs,
            InventionCodecs.BOM_STREAM, GateModel::bom,
            GateModel::new);

    public static final StreamCodec<ByteBuf, LogicDesign> STREAM_CODEC = StreamCodec.composite(
            SHEET_STREAM, LogicDesign::sheet,
            SHEET_STREAM.apply(ByteBufCodecs.list(MAX_CHIPS)), LogicDesign::chips,
            GATE_MODEL_STREAM.apply(ByteBufCodecs.list(MAX_GATE_MODELS)), LogicDesign::gateModels,
            ByteBufCodecs.map(HashMap::new, NAME_STREAM, SiliconCodecs.TIER_STREAM, MAX_CHIPS),
            LogicDesign::silicon,
            LogicDesign::new);

    private LogicCodecs() {
        // Classe utilitaire : pas d'instance.
    }
}
