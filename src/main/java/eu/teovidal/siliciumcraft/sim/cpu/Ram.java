package eu.teovidal.siliciumcraft.sim.cpu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Mémoire vive, par pages de 4 Kio. Une photo ({@link #pages}) ne copie rien : elle marque les pages comme
 * partagées, et la première écriture dans l'une d'elles en fait une copie. Photographier 256 Kio à chaque
 * tick ne coûte donc que les pages réellement modifiées.
 */
public final class Ram {

    public static final int PAGE_BYTES = 4096;
    static final int PAGE_WORDS = PAGE_BYTES / 4;
    private static final int PAGE_SHIFT = Integer.numberOfTrailingZeros(PAGE_WORDS);
    private static final int[] ZEROS = new int[PAGE_WORDS];
    private static final int[] NOTHING = new int[0];

    private final int bytes;
    private final int[][] pages;
    /** Faux : cette page est dans une photo, ou c'est {@link #ZEROS} ; il faut la copier avant d'écrire. */
    private final boolean[] owned;

    public Ram(int bytes) {
        this.bytes = bytes;
        pages = new int[bytes / PAGE_BYTES][];
        owned = new boolean[pages.length];
        clear();
    }

    /**
     * Reprend une photo.
     *
     * @param saved pages dans l'ordre ; une page vide ne contient que des zéros
     * @throws IllegalArgumentException si la photo est celle d'une mémoire d'une autre taille
     */
    public Ram(int bytes, List<int[]> saved) {
        this(bytes);
        if (saved.size() != pages.length) {
            throw new IllegalArgumentException(saved.size() + " pages au lieu de " + pages.length);
        }
        for (int i = 0; i < pages.length; i++) {
            int[] page = saved.get(i);
            if (page.length != 0 && page.length != PAGE_WORDS) {
                throw new IllegalArgumentException("Page de " + page.length + " mots");
            }
            pages[i] = page.length == 0 ? ZEROS : page;
        }
    }

    public int bytes() {
        return bytes;
    }

    public void clear() {
        Arrays.fill(pages, ZEROS);
        Arrays.fill(owned, false);
    }

    /** @param offset adresse dans la mémoire, multiple de 4, inférieure à {@link #bytes} */
    int read(int offset) {
        int word = offset >>> 2;
        return pages[word >>> PAGE_SHIFT][word & PAGE_WORDS - 1];
    }

    void write(int offset, int value, int byteEnable) {
        int word = offset >>> 2;
        int index = word >>> PAGE_SHIFT;
        if (!owned[index]) {
            pages[index] = pages[index].clone();
            owned[index] = true;
        }
        int[] page = pages[index];
        int cell = word & PAGE_WORDS - 1;
        int mask = SystemBus.byteMask(byteEnable);
        page[cell] = page[cell] & ~mask | value & mask;
    }

    /** @return le contenu actuel, à ne pas modifier ; une page jamais écrite est un tableau vide */
    public List<int[]> pages() {
        List<int[]> photo = new ArrayList<>(pages.length);
        for (int[] page : pages) {
            photo.add(page == ZEROS ? NOTHING : page);
        }
        Arrays.fill(owned, false);
        return List.copyOf(photo);
    }
}
