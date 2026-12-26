package eu.teovidal.siliciumcraft.sim.computer;

import java.util.List;
import java.util.Objects;

/** Une carte et ses puces, sans rien du jeu. */
public record CardContent(CardKind kind, List<CardChip> chips) {

    public CardContent {
        Objects.requireNonNull(kind, "kind");
        chips = List.copyOf(chips);
    }
}
