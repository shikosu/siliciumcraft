package eu.teovidal.siliciumcraft.sim.industry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Un segment de convoyeur « à accumulation » : quand la sortie est bouchée, la pièce de tête attend au
 * bout et les suivantes se rangent derrière elle.
 *
 * <p>Il ne connaît que des positions, de 0 (entrée) à {@link #END} (sortie), en blocs. Le bout d'un
 * segment est le début du suivant : une pièce qui attend à {@code END} occupe donc la place 0 d'après.
 *
 * @param <T> ce qui est transporté
 */
public final class Belt<T> {

    /** Côté par lequel une pièce est entrée ; il décide de son trajet dans le segment. */
    public enum Entry { BACK, LEFT, RIGHT }

    /**
     * Une pièce en route.
     *
     * @param load     ce qu'elle est
     * @param entry    par où elle est entrée
     * @param position distance parcourue dans le segment, en blocs
     */
    public record Piece<T>(T load, Entry entry, double position) {
    }

    /** Longueur d'un segment, en blocs. */
    public static final double END = 1.0;
    /** Milieu du segment : là où un bras ou une main dépose. */
    public static final double MIDDLE = 0.5;
    /** Écart minimal entre deux pièces, en blocs. */
    public static final double SPACING = 0.5;
    /** Pièces par segment : avec cet écart, la place 0 appartient déjà au segment précédent. */
    public static final int CAPACITY = 2;

    /** Tolérance d'arrondi, en blocs. */
    private static final double EPSILON = 1.0e-6;

    private final double spacing;
    private final int capacity;
    /** De la plus avancée à la plus en arrière. */
    private final List<Piece<T>> pieces = new ArrayList<>();

    /** Segment de convoyeur ordinaire. */
    public Belt() {
        this(SPACING, CAPACITY);
    }

    /**
     * Tapis d'une machine : sa longueur entière compte pour {@link #END}.
     *
     * @param spacing  écart minimal entre deux pièces, en part de la longueur
     * @param capacity nombre de pièces, au plus
     */
    public Belt(double spacing, int capacity) {
        this.spacing = spacing;
        this.capacity = capacity;
    }

    /** @return les pièces, de la plus avancée à la plus en arrière */
    public List<Piece<T>> pieces() {
        return Collections.unmodifiableList(pieces);
    }

    public boolean isEmpty() {
        return pieces.isEmpty();
    }

    /** @return vrai si une pièce peut entrer à cette position sans en toucher une autre */
    public boolean hasRoom(double position) {
        return pieces.size() < capacity && pieces.stream()
                .allMatch(piece -> Math.abs(piece.position() - position) >= spacing - EPSILON);
    }

    /** Ajoute une pièce. @return faux s'il n'y a pas la place ; rien n'a alors changé */
    public boolean add(T load, Entry entry, double position) {
        if (!hasRoom(position)) {
            return false;
        }
        int index = 0;
        while (index < pieces.size() && pieces.get(index).position() > position) {
            index++;
        }
        pieces.add(index, new Piece<>(load, entry, position));
        return true;
    }

    /** Fait avancer toutes les pièces ; chacune s'arrête derrière la précédente, la première au bout. */
    public void advance(double distance) {
        advance(distance, END);
    }

    /** @param stop position que la pièce de tête ne dépasse pas */
    public void advance(double distance, double stop) {
        double limit = stop;
        for (int i = 0; i < pieces.size(); i++) {
            Piece<T> piece = pieces.get(i);
            // max : une pièce déjà trop avancée attend, elle ne recule pas.
            double position = Math.max(piece.position(), Math.min(limit, piece.position() + distance));
            pieces.set(i, new Piece<>(piece.load(), piece.entry(), position));
            limit = position - spacing;
        }
    }

    /** @return vrai si la pièce de tête attend au bout du segment */
    public boolean hasArrived() {
        return hasReached(END);
    }

    /** @return vrai si la pièce de tête est à cette position, ou plus loin */
    public boolean hasReached(double position) {
        return !pieces.isEmpty() && pieces.getFirst().position() >= position - EPSILON;
    }

    /** Remplace le contenu d'une pièce : il n'en est parti qu'une partie. */
    public void replace(int index, T load) {
        Piece<T> piece = pieces.get(index);
        pieces.set(index, new Piece<>(load, piece.entry(), piece.position()));
    }

    public T remove(int index) {
        return pieces.remove(index).load();
    }

    public void clear() {
        pieces.clear();
    }

    /** Remet des pièces enregistrées. Ce qui dépasse la capacité est ignoré. */
    public void restore(List<Piece<T>> saved) {
        pieces.clear();
        saved.stream().limit(capacity).forEach(pieces::add);
    }
}
