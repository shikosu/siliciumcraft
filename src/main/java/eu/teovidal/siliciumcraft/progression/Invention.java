package eu.teovidal.siliciumcraft.progression;

import static eu.teovidal.siliciumcraft.sim.schematic.SchematicLimits.MAX_NAME_LENGTH;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.logicsheet.GateModel;
import eu.teovidal.siliciumcraft.sim.schematic.Bom;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Porte inventée par un joueur : ce que porte une fiche d'invention et ce que retient le joueur.
 *
 * @param id       identifiant de cette invention ; une fiche recopiée garde le même
 * @param name     nom du plan testé (peut être vide)
 * @param inventor nom du joueur qui l'a faite
 * @param result   porte reconnue et caractéristiques mesurées
 * @param bom      composants du circuit testé ; vide si l'invention date d'avant la nomenclature
 */
public record Invention(UUID id, String name, String inventor, InventionReport.Accepted result,
                        Bom bom) {

    public static final Codec<Invention> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Invention::id),
            Codec.sizeLimitedString(MAX_NAME_LENGTH).fieldOf("name").forGetter(Invention::name),
            Codec.sizeLimitedString(MAX_NAME_LENGTH).fieldOf("inventor").forGetter(Invention::inventor),
            InventionCodecs.ACCEPTED.fieldOf("result").forGetter(Invention::result),
            InventionCodecs.BOM.optionalFieldOf("bom", Bom.EMPTY).forGetter(Invention::bom)
    ).apply(instance, Invention::new));

    public static final StreamCodec<ByteBuf, Invention> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Invention::id,
            ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH), Invention::name,
            ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH), Invention::inventor,
            InventionCodecs.ACCEPTED_STREAM, Invention::result,
            InventionCodecs.BOM_STREAM, Invention::bom,
            Invention::new);

    /** @return la porte telle qu'un plan logique la garde */
    public GateModel gateModel() {
        return new GateModel(id, name, result.type(), result.inputCount(), result.specs(), bom);
    }
}
