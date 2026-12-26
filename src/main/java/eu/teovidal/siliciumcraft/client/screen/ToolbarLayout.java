package eu.teovidal.siliciumcraft.client.screen;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Places des boutons de la barre du haut d'un éditeur, en pixels d'interface. Le jeu garantit 320 pixels de large ; en
 * dessous de {@link #isCompact}, le champ du nom rétrécit et « Broches » et « Enregistrer » prennent un libellé court.
 * Sans import Minecraft : un test vérifie que rien ne se recouvre.
 */
final class ToolbarLayout {

    /** Un élément de la barre. */
    enum Slot { NAME, FAMILY, SELECT, WIRE, PROBE, UNDO, REDO, UP, PINOUT, SAVE }

    /** Un élément posé : son bord gauche et sa largeur. */
    record Place(int left, int width) {

        int right() {
            return left + width;
        }
    }

    private static final int MARGIN = 4;
    /** Entre deux groupes de boutons ; dans un groupe, ils se touchent presque. */
    private static final int GROUP_GAP = 4;
    private static final int GAP = 1;
    private static final int AFTER_HISTORY_GAP = GAP + GROUP_GAP;
    private static final int NAME_WIDTH = 84;
    private static final int PINOUT_WIDTH = 48;
    private static final int SAVE_WIDTH = 72;
    private static final int SHORT_PINOUT_WIDTH = 30;
    private static final int SHORT_SAVE_WIDTH = 32;

    /** Un bouton entre le nom et « Broches ». */
    private record Item(Slot slot, int width, int gapBefore) {
    }

    private final Map<Slot, Place> places = new EnumMap<>(Slot.class);
    private final boolean compact;

    /** Barre de l'éditeur électronique. */
    static ToolbarLayout electronic(int screenWidth) {
        return new ToolbarLayout(screenWidth, List.of(new Item(Slot.FAMILY, 36, GROUP_GAP),
                new Item(Slot.SELECT, 30, GROUP_GAP), new Item(Slot.WIRE, 30, GAP), new Item(Slot.PROBE, 38, GAP),
                new Item(Slot.UNDO, 16, GROUP_GAP), new Item(Slot.REDO, 16, GAP)),
                AFTER_HISTORY_GAP);
    }

    /** Barre de l'éditeur logique. */
    static ToolbarLayout logic(int screenWidth) {
        return new ToolbarLayout(screenWidth, List.of(new Item(Slot.SELECT, 30, GROUP_GAP),
                new Item(Slot.WIRE, 30, GAP), new Item(Slot.UNDO, 16, GAP), new Item(Slot.REDO, 16, GAP),
                new Item(Slot.UP, 16, AFTER_HISTORY_GAP)), GROUP_GAP);
    }

    private ToolbarLayout(int screenWidth, List<Item> items, int pinoutGap) {
        int middle = items.stream().mapToInt(item -> item.gapBefore + item.width).sum();
        int fixed = MARGIN + middle + pinoutGap + GROUP_GAP + MARGIN;
        this.compact = fixed + NAME_WIDTH + PINOUT_WIDTH + SAVE_WIDTH > screenWidth;
        int pinoutWidth = compact ? SHORT_PINOUT_WIDTH : PINOUT_WIDTH;
        int saveWidth = compact ? SHORT_SAVE_WIDTH : SAVE_WIDTH;
        int x = MARGIN + place(Slot.NAME, MARGIN, Math.min(NAME_WIDTH,
                screenWidth - fixed - pinoutWidth - saveWidth));
        for (Item item : items) {
            x += item.gapBefore + place(item.slot, x + item.gapBefore, item.width);
        }
        place(Slot.PINOUT, x + pinoutGap, pinoutWidth);
        place(Slot.SAVE, screenWidth - MARGIN - saveWidth, saveWidth);
    }

    private int place(Slot slot, int left, int width) {
        places.put(slot, new Place(left, width));
        return width;
    }

    /** @return la place d'un élément de cette barre */
    Place at(Slot slot) {
        return places.get(slot);
    }

    /** @return tous les éléments posés, dans l'ordre de {@link Slot}, qui va de gauche à droite */
    Map<Slot, Place> places() {
        return places;
    }

    /** @return vrai si l'écran est trop étroit pour les libellés entiers */
    boolean isCompact() {
        return compact;
    }
}
