package eu.teovidal.siliciumcraft.design;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Trace d'un composant parti en fumée. Il a quitté le plan de la carte (D42) : sans cette trace, le joueur ne
 * saurait pas lequel remplacer sur la suivante.
 *
 * @param kind identifiant du type, comme dans {@link Part#kind}
 * @param ref  repère sur le schéma, par exemple « R3 »
 */
public record BurntPart(String kind, String ref) {

    /** Traces gardées par carte ; au-delà, les plus anciennes, qui expliquent la suite, sont conservées. */
    public static final int MAX_KEPT = 8;
    /** Longueur maximale d'un identifiant de type transmis. */
    private static final int MAX_KIND_LENGTH = 64;

    private static final Codec<BurntPart> PART_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.string(0, MAX_KIND_LENGTH).fieldOf("kind").forGetter(BurntPart::kind),
            Codec.string(0, SchematicLimits.MAX_REF_LENGTH).fieldOf("ref").forGetter(BurntPart::ref)
    ).apply(instance, BurntPart::new));

    public static final Codec<List<BurntPart>> CODEC = PART_CODEC.listOf(0, MAX_KEPT);

    public static final StreamCodec<ByteBuf, List<BurntPart>> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_KIND_LENGTH), BurntPart::kind,
            ByteBufCodecs.stringUtf8(SchematicLimits.MAX_REF_LENGTH), BurntPart::ref,
            BurntPart::new).apply(ByteBufCodecs.list(MAX_KEPT));

    /** @return les traces déjà gardées, suivies de celles de ces composants, dans la limite de {@link #MAX_KEPT} */
    public static List<BurntPart> append(List<BurntPart> kept, List<Part> burnt) {
        List<BurntPart> all = new ArrayList<>(kept);
        burnt.forEach(part -> all.add(new BurntPart(part.kind(), part.ref())));
        return List.copyOf(all.subList(0, Math.min(all.size(), MAX_KEPT)));
    }

    /** @return « R3 (Résistance), Q1 (Transistor NPN) » */
    public static Component describe(List<BurntPart> parts) {
        var text = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            BurntPart part = parts.get(i);
            text.append(i == 0 ? "" : ", ").append(part.ref() + " (")
                    .append(Component.translatable("part.siliciumcraft." + part.kind())).append(")");
        }
        return text;
    }
}
