package eu.teovidal.siliciumcraft.progression;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Inventions connues d'un joueur. Valeur immuable : on la remplace avec {@code setData}, ce qui
 * déclenche aussi sa synchronisation vers le client.
 */
public record PlayerInventions(List<Invention> list) {

    /** Nombre maximal d'inventions par joueur : borne la sauvegarde et le paquet. */
    public static final int MAX = 64;

    public static final PlayerInventions EMPTY = new PlayerInventions(List.of());

    /** Une invention illisible (porte d'une version plus récente) est écartée, pas toute la liste. */
    public static final Codec<PlayerInventions> CODEC = Invention.CODEC.listOf()
            .promotePartial(error -> SiliciumCraft.LOGGER.error("Invention illisible ignorée : {}", error))
            .xmap(list -> new PlayerInventions(list.subList(0, Math.min(list.size(), MAX))),
                    PlayerInventions::list);

    public static final StreamCodec<ByteBuf, PlayerInventions> STREAM_CODEC = Invention.STREAM_CODEC
            .apply(ByteBufCodecs.list(MAX))
            .map(PlayerInventions::new, PlayerInventions::list);

    public PlayerInventions {
        list = List.copyOf(list);
        if (list.size() > MAX) {
            throw new IllegalArgumentException("Plus de " + MAX + " inventions : " + list.size());
        }
    }

    public boolean isFull() {
        return list.size() >= MAX;
    }

    public boolean contains(UUID id) {
        return list.stream().anyMatch(invention -> invention.id().equals(id));
    }

    /** @return l'invention de même nom et de mêmes mesures, s'il y en a une */
    public Optional<Invention> findSame(String name, InventionReport.Accepted result) {
        return list.stream()
                .filter(invention -> invention.name().equals(name) && invention.result().equals(result))
                .findFirst();
    }

    /**
     * @return la liste complétée
     * @throws IllegalArgumentException si elle est pleine
     */
    public PlayerInventions with(Invention invention) {
        List<Invention> longer = new ArrayList<>(list);
        longer.add(invention);
        return new PlayerInventions(longer);
    }
}
