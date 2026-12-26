package eu.teovidal.siliciumcraft.design;

import java.util.function.Function;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Aides pour les codecs. Les {@code record} de {@code sim} vérifient leurs arguments et lèvent une
 * {@link IllegalArgumentException} ; au décodage, elle doit devenir une erreur de codec ordinaire.
 */
public final class CheckedCodecs {

    private CheckedCodecs() {
        // Classe utilitaire : pas d'instance.
    }

    /** @return le même codec, dont le décodage renvoie une erreur au lieu de lever une exception */
    public static <A> Codec<A> guarded(Codec<A> codec) {
        return Codec.of(codec, new Decoder<A>() {
            @Override
            public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
                try {
                    return codec.decode(ops, input);
                } catch (IllegalArgumentException invalid) {
                    return DataResult.error(invalid::getMessage);
                }
            }
        });
    }

    /** Version réseau : l'exception devient une {@link DecoderException}. */
    public static <B, V> StreamCodec<B, V> guarded(StreamCodec<B, V> codec) {
        return new StreamCodec<>() {
            @Override
            public V decode(B buffer) {
                try {
                    return codec.decode(buffer);
                } catch (IllegalArgumentException invalid) {
                    throw new DecoderException(invalid.getMessage(), invalid);
                }
            }

            @Override
            public void encode(B buffer, V value) {
                codec.encode(buffer, value);
            }
        };
    }

    /** Valeur d'énumération écrite par son nom : insensible à l'ordre des constantes. */
    public static <E extends Enum<E>> Codec<E> enumByName(Class<E> type) {
        Function<String, E> parse = name -> Enum.valueOf(type, name);
        return guarded(Codec.STRING.xmap(parse, Enum::name));
    }

    public static <E extends Enum<E>> StreamCodec<ByteBuf, E> enumStream(Class<E> type) {
        return guarded(ByteBufCodecs.stringUtf8(64).map(name -> Enum.valueOf(type, name), Enum::name));
    }
}
