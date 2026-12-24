package eu.teovidal.siliciumcraft.progression;

import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_NAME_LENGTH;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioModule;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Module de synthé inventé par un joueur : ce que porte une fiche d'invention audio.
 *
 * @param id       identifiant de cet essai réussi
 * @param inventor nom du joueur qui l'a fait
 * @param module   module reconnu et ses mesures, potentiomètres à leur position dessinée
 * @param design   schéma testé. Il dit quoi fabriquer, et permet de remesurer le module quand on tourne un bouton
 */
public record AudioInvention(UUID id, String inventor, AudioModule module, SchematicDesign design) {

    public static final Codec<AudioInvention> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(AudioInvention::id),
            Codec.sizeLimitedString(MAX_NAME_LENGTH).fieldOf("inventor").forGetter(AudioInvention::inventor),
            AudioCodecs.MODULE.fieldOf("module").forGetter(AudioInvention::module),
            SchematicCodecs.CODEC.fieldOf("design").forGetter(AudioInvention::design)
    ).apply(instance, AudioInvention::new));

    public static final StreamCodec<ByteBuf, AudioInvention> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, AudioInvention::id,
            ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH), AudioInvention::inventor,
            AudioCodecs.MODULE_STREAM, AudioInvention::module,
            SchematicCodecs.STREAM_CODEC, AudioInvention::design,
            AudioInvention::new);

    /** @return le nom du plan testé, qui peut être vide */
    public String name() {
        return design.name();
    }
}
