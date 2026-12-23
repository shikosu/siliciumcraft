package eu.teovidal.siliciumcraft.design;

import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_DETAIL_LENGTH;
import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_ID_LENGTH;
import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_NAME_LENGTH;
import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_PARTS;
import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_PROBES;
import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_REF_LENGTH;
import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_VALUES;
import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_WIRES;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import eu.teovidal.siliciumcraft.sim.sheet.Orientation;
import eu.teovidal.siliciumcraft.sim.sheet.WireSegment;
import io.netty.buffer.ByteBuf;
import net.minecraft.Util;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Sérialisation d'un schéma électronique.
 *
 * <p>Notion Minecraft : un {@link Codec} décrit comment écrire un objet sur disque (NBT, JSON), un
 * {@link StreamCodec} comment l'écrire en binaire dans un paquet réseau.
 *
 * <p>Les codecs ne vérifient que la forme et les <b>tailles</b> ({@code SchematicLimits}) : un type
 * de composant inconnu est conservé tel quel, pour ne pas détruire le plan d'un joueur. Le sens du
 * schéma est vérifié par {@code DesignValidator}. Les bornes sont les mêmes sur disque et sur le
 * réseau : tout ce qui se charge peut être envoyé.
 */
public final class SchematicCodecs {

    /** Plus de défauts que cela n'apprend rien au joueur, et gonflerait le paquet. */
    public static final int MAX_ISSUES = 64;

    /** Précision d'un défaut (« R1.2 », « 130 > 128 »). */

    // ---- Disque ---------------------------------------------------------

    private static final Codec<String> ID = Codec.sizeLimitedString(MAX_ID_LENGTH);

    private static final Codec<GridPoint> POINT = Codec.INT_STREAM.comapFlatMap(
            stream -> Util.fixedSize(stream, 2).map(v -> new GridPoint(v[0], v[1])),
            point -> IntStream.of(point.x(), point.y()));

    /** {@code guarded} : un fil oblique donne une erreur de codec. */
    static final Codec<WireSegment> WIRE = CheckedCodecs.guarded(Codec.INT_STREAM.comapFlatMap(
            stream -> Util.fixedSize(stream, 4).map(v -> new WireSegment(v[0], v[1], v[2], v[3])),
            wire -> IntStream.of(wire.x1(), wire.y1(), wire.x2(), wire.y2())));

    /** Une orientation inconnue (version future) retombe sur R0 plutôt que de perdre le plan. */
    static final Codec<Orientation> ORIENTATION = Codec.STRING.xmap(
            name -> Arrays.stream(Orientation.values()).filter(o -> o.name().equals(name))
                    .findFirst().orElse(Orientation.R0),
            Orientation::name);

    private static final Codec<Map<String, Double>> VALUES = Codec.unboundedMap(ID, Codec.DOUBLE)
            .validate(values -> values.size() <= MAX_VALUES
                    ? DataResult.success(values)
                    : DataResult.error(() -> "Trop de paramètres : " + values.size()));

    private static final Codec<Part> PART = RecordCodecBuilder.create(instance -> instance.group(
            ID.fieldOf("kind").forGetter(Part::kind),
            Codec.INT.fieldOf("x").forGetter(Part::x),
            Codec.INT.fieldOf("y").forGetter(Part::y),
            ORIENTATION.optionalFieldOf("orientation", Orientation.R0).forGetter(Part::orientation),
            Codec.sizeLimitedString(MAX_REF_LENGTH).fieldOf("ref").forGetter(Part::ref),
            VALUES.optionalFieldOf("values", Map.of()).forGetter(Part::values)
    ).apply(instance, Part::new));

    public static final Codec<SchematicDesign> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.sizeLimitedString(MAX_NAME_LENGTH).fieldOf("name").forGetter(SchematicDesign::name),
            ID.fieldOf("family").forGetter(SchematicDesign::family),
            PART.listOf(0, MAX_PARTS).fieldOf("parts").forGetter(SchematicDesign::parts),
            WIRE.listOf(0, MAX_WIRES).fieldOf("wires").forGetter(SchematicDesign::wires),
            POINT.listOf(0, MAX_PROBES).optionalFieldOf("probes", List.of()).forGetter(SchematicDesign::probes)
    ).apply(instance, SchematicDesign::new));

    // ---- Réseau ---------------------------------------------------------

    private static final StreamCodec<ByteBuf, GridPoint> POINT_STREAM = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GridPoint::x,
            ByteBufCodecs.VAR_INT, GridPoint::y,
            GridPoint::new);

    static final StreamCodec<ByteBuf, WireSegment> WIRE_STREAM = CheckedCodecs.guarded(
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, WireSegment::x1,
                    ByteBufCodecs.VAR_INT, WireSegment::y1,
                    ByteBufCodecs.VAR_INT, WireSegment::x2,
                    ByteBufCodecs.VAR_INT, WireSegment::y2,
                    WireSegment::new));

    private static final StreamCodec<ByteBuf, Map<String, Double>> VALUES_STREAM = ByteBufCodecs.map(
            HashMap::new, ByteBufCodecs.stringUtf8(MAX_ID_LENGTH), ByteBufCodecs.DOUBLE, MAX_VALUES);

    /** Six champs : le maximum de {@code StreamCodec.composite}. */
    private static final StreamCodec<ByteBuf, Part> PART_STREAM = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH), Part::kind,
            ByteBufCodecs.VAR_INT, Part::x,
            ByteBufCodecs.VAR_INT, Part::y,
            CheckedCodecs.enumStream(Orientation.class), Part::orientation,
            ByteBufCodecs.stringUtf8(MAX_REF_LENGTH), Part::ref,
            VALUES_STREAM, Part::values,
            Part::new);

    public static final StreamCodec<ByteBuf, SchematicDesign> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH), SchematicDesign::name,
            ByteBufCodecs.stringUtf8(MAX_ID_LENGTH), SchematicDesign::family,
            PART_STREAM.apply(ByteBufCodecs.list(MAX_PARTS)), SchematicDesign::parts,
            WIRE_STREAM.apply(ByteBufCodecs.list(MAX_WIRES)), SchematicDesign::wires,
            POINT_STREAM.apply(ByteBufCodecs.list(MAX_PROBES)), SchematicDesign::probes,
            SchematicDesign::new);

    private static final StreamCodec<ByteBuf, ErcIssue> ISSUE_STREAM = StreamCodec.composite(
            CheckedCodecs.enumStream(ErcIssue.Code.class), ErcIssue::code,
            POINT_STREAM, ErcIssue::at,
            ByteBufCodecs.stringUtf8(MAX_DETAIL_LENGTH), ErcIssue::detail,
            ByteBufCodecs.stringUtf8(MAX_DETAIL_LENGTH), ErcIssue::path,
            ErcIssue::new);

    /** Au plus {@link #MAX_ISSUES} défauts : voir {@link #truncated}. */
    public static final StreamCodec<ByteBuf, List<ErcIssue>> ISSUES_STREAM =
            ISSUE_STREAM.apply(ByteBufCodecs.list(MAX_ISSUES));

    private SchematicCodecs() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return les premiers défauts, en nombre et en longueur transmissibles */
    public static List<ErcIssue> truncated(List<ErcIssue> issues) {
        return issues.stream().limit(MAX_ISSUES)
                .map(issue -> new ErcIssue(issue.code(), issue.at(), cut(issue.detail()), cut(issue.path())))
                .toList();
    }

    private static String cut(String text) {
        return text.length() <= MAX_DETAIL_LENGTH ? text : text.substring(0, MAX_DETAIL_LENGTH);
    }
}
