package eu.teovidal.siliciumcraft.design;

import java.util.regex.Pattern;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Renvoi vers un fichier gardé par le serveur ({@code BlobStore}) : programme ou texte source. Un item n'en
 * porte que l'empreinte, car le jeu envoie sans cesse les data components aux clients.
 *
 * @param sha256 empreinte du contenu, en hexadécimal ; c'est aussi le nom du fichier
 * @param size   taille en octets
 * @param name   nom donné par le joueur
 */
public record BlobRef(String sha256, int size, String name) {

    public static final int MAX_NAME_LENGTH = 32;
    private static final int HASH_LENGTH = 64;
    /** Rien d'autre que de l'hexadécimal : une empreinte reçue du réseau ne peut pas désigner un autre dossier. */
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{" + HASH_LENGTH + "}");

    public BlobRef {
        if (!HASH.matcher(sha256).matches() || size < 0 || name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Renvoi impossible : " + sha256);
        }
    }

    public static final Codec<BlobRef> CODEC = CheckedCodecs.guarded(
            RecordCodecBuilder.<BlobRef>create(instance -> instance.group(
                    Codec.sizeLimitedString(HASH_LENGTH).fieldOf("sha256").forGetter(BlobRef::sha256),
                    Codec.INT.fieldOf("size").forGetter(BlobRef::size),
                    Codec.sizeLimitedString(MAX_NAME_LENGTH).optionalFieldOf("name", "").forGetter(BlobRef::name)
            ).apply(instance, BlobRef::new)));

    public static final StreamCodec<ByteBuf, BlobRef> STREAM_CODEC = CheckedCodecs.guarded(
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(HASH_LENGTH), BlobRef::sha256,
                    ByteBufCodecs.VAR_INT, BlobRef::size,
                    ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH), BlobRef::name,
                    BlobRef::new));
}
