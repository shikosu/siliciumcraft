package eu.teovidal.siliciumcraft.datagen.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.block.MachineKind;
import eu.teovidal.siliciumcraft.block.industry.AssemblyKind;
import net.minecraft.world.level.ItemLike;

/**
 * Une quête en cours d'écriture. Chaque méthode en règle un aspect et la rend, pour enchaîner les appels comme
 * avec un {@code StringBuilder}.
 */
final class Quest {

    /** Rôle d'une quête sur la carte ; sa forme le montre. */
    enum Role {
        /** Une étape ordinaire du chemin. */
        STEP("circle", 1.0, 10),
        /** Un moment fort, qui ouvre la suite. */
        MILESTONE("gear", 1.5, 50),
        /** Un détour utile, jamais obligatoire. */
        DETOUR("diamond", 1.0, 10);

        /** Nom de la forme dans FTB Quests. */
        final String shape;
        /** Côté du dessin, en cases de la carte. */
        final double size;
        /** Points d'expérience donnés, sauf pour une simple lecture. */
        final int xp;

        Role(String shape, double size, int xp) {
            this.shape = shape;
            this.size = size;
            this.xp = xp;
        }
    }

    final String name;
    final double x;
    final double y;
    final ItemLike icon;
    final List<String> after = new ArrayList<>();
    final List<Task> tasks = new ArrayList<>();
    final List<String> links = new ArrayList<>();
    Role role = Role.STEP;
    Words title = new Words("", "");
    Words text = new Words("", "");
    /** Prise de la machine présentée ; vide s'il n'y en a pas. */
    Words socket = new Words("", "");

    private Quest(String name, double x, double y, ItemLike icon) {
        this.name = name;
        this.x = x;
        this.y = y;
        this.icon = icon;
    }

    /** @param name nom interne, à ne plus changer : la progression des joueurs y est attachée */
    static Quest at(double x, double y, String name, ItemLike icon) {
        return new Quest(name, x, y, icon);
    }

    Quest title(String english, String french) {
        title = new Words(english, french);
        return this;
    }

    /**
     * Le texte de la quête. Un paragraphe finit à la première ligne vide ; un paragraphe qui commence par
     * {@code +} est une astuce, par {@code !} un danger, par {@code >} ce qui vient ensuite.
     */
    Quest text(String english, String french) {
        text = new Words(english, french);
        return this;
    }

    /** @param quests quêtes à finir avant celle-ci : « nom » dans ce chapitre, « chapitre.nom » dans un autre */
    Quest after(String... quests) {
        after.addAll(List.of(quests));
        return this;
    }

    Quest own(ItemLike item) {
        return own(item, 1);
    }

    Quest own(ItemLike item, int count) {
        tasks.add(new Task.Own(item, count));
        return this;
    }

    Quest achieve(String advancement) {
        tasks.add(new Task.Achieve(advancement));
        return this;
    }

    Quest read() {
        tasks.add(new Task.Read());
        return this;
    }

    Quest milestone() {
        role = Role.MILESTONE;
        return this;
    }

    Quest detour() {
        role = Role.DETOUR;
        return this;
    }

    /** Ajoute un lien cliquable vers une autre quête. */
    Quest linkTo(String quest) {
        links.add(quest);
        return this;
    }

    /** Tension et puissance viennent du code de la machine : le livre ne peut pas mentir. */
    Quest socket(MachineKind kind) {
        return socket(kind.nominalV(), kind.nominalW(), "Socket at the back", "Prise à l'arrière");
    }

    Quest socket(AssemblyKind kind) {
        return socket(kind.nominalV(), kind.nominalW(), "Socket behind the entry", "Prise derrière l'entrée");
    }

    Quest socket(double volts, double watts, String english, String french) {
        String values = String.format(Locale.ROOT, "%.0f V, %.0f W", volts, watts);
        socket = new Words(english + ": " + values + ".", french + " : " + values + ".");
        return this;
    }

    int xp() {
        return tasks.stream().allMatch(Task.Read.class::isInstance) ? 0 : role.xp;
    }
}
