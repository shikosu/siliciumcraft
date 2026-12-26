package eu.teovidal.siliciumcraft.client.screen;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import eu.teovidal.siliciumcraft.client.canvas.CanvasPainter;
import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.sim.curves.CurveCalculation;
import eu.teovidal.siliciumcraft.sim.curves.CurveRequest;
import eu.teovidal.siliciumcraft.sim.curves.CurveResult;
import eu.teovidal.siliciumcraft.sim.curves.CurveSession;
import eu.teovidal.siliciumcraft.sim.curves.Range;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import eu.teovidal.siliciumcraft.sim.schematic.Part;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.sheet.GridPoint;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Ce que partagent le diagramme de Bode et les courbes, à la place de l'oscilloscope : la demande de calcul, le bandeau
 * de lecture et les messages.
 *
 * <pre>
 *   [ réglages                    ] [?] [↻] [⤒]
 *   [ réglages                                ]
 *   lecture : curseur, mesures                      jamais par-dessus la courbe
 *    20 ┌─────────────────────────┐ 0°
 *       │                         │
 *   -20 └─────────────────────────┘ -90°
 *       10        1k         100k
 * </pre>
 *
 * Rien n'est calculé quand le panneau n'est pas affiché : c'est {@link #tick} qui lance le calcul.
 */
abstract class CurvePanel {

    /** Ce que le panneau demande à l'éditeur. */
    interface Editor {

        /** @return le schéma analysé, sans les gestes en cours */
        SchematicDesign design();

        /** @return vrai si un défaut empêche de simuler ce schéma */
        boolean hasErrors();

        /** @return vrai si la simulation de ce schéma a déjà un état à montrer */
        boolean isSimulated();

        /** @return le composant sélectionné, s'il est seul */
        Optional<Part> selection();

        /** @return un calcul qui part de l'état que montre la simulation */
        CurveCalculation calculation(CurveRequest request);

        CurveSession session();

        void say(Component text, int color);

        /** @return vrai si le panneau prend presque tout l'écran */
        boolean large();

        void toggleLarge();
    }

    /** Un morceau du bandeau de lecture. */
    record Piece(Component text, int color) {
    }

    private static final Logger LOGGER = LogUtils.getLogger();

    // ---- Disposition, en pixels d'interface ------------------------------------------
    static final int ROW_HEIGHT = 12;
    static final int LINE = 10;
    /** Place des boutons de droite : recalculer et agrandir. */
    static final int RIGHT_BUTTONS = 27;
    /** Blanc entre deux morceaux du bandeau. */
    static final int PIECE_GAP = 6;
    /** Hauteur, sous les boutons, à partir de laquelle le bandeau a plusieurs lignes. */
    private static final int ROOMY_HEIGHT = 80;
    private static final int ROOMY_LINES = 3;
    /** Hauteur de tracé à partir de laquelle on met quatre intervalles, et non deux. */
    private static final int TALL_PLOT = 60;
    /** Largeur d'un intervalle dont on lit la graduation : « -500mV », et un blanc. */
    private static final int COLUMN = 45;

    static final int BACKGROUND = 0xFF0B1210;
    static final int GRATICULE = 0xFF1F3A30;
    static final int AXIS = 0xFF3D6B58;
    static final int TEXT = 0xFFC8D0D8;
    static final int DIM_TEXT = 0xFF9098A4;
    static final int NOTICE = 0xFFFF9C40;
    static final int CURSOR = 0xFFFFFFFF;

    /** Un calcul plus court ne se voit pas : l'annoncer ferait clignoter le bandeau. */
    private static final long PATIENCE_MS = 250;
    private static final int PLAIN_DIGITS = 4;

    final Editor editor;
    int x;
    int y;
    int width;
    int height;

    /** Dernière demande faite, et le schéma pour lequel elle l'a été. */
    private CurveRequest asked;
    private SchematicDesign askedDesign;
    private long startedMs;
    private boolean abandoned;
    private CurveResult result;
    private Optional<CurveRequest.Missing> missing = Optional.empty();
    private boolean dragging;
    /** Endroit du clic qui valide les saisies ; NaN si c'est une touche. */
    private double pressedX = Double.NaN;
    private double pressedY = Double.NaN;

    private final List<Runnable> updates = new ArrayList<>();
    private final List<RangeFields> ranges = new ArrayList<>();
    /** Bas du bandeau de lecture, à la dernière image. */
    private int stripBottom;

    CurvePanel(Editor editor) {
        this.editor = editor;
    }

    // ---- Ce que chaque panneau fournit ----------------------------------------------

    /** Crée les réglages, sur les deux lignes du haut. */
    abstract void addControls(Font font, Consumer<AbstractWidget> add, int left, int firstRow, int secondRow);

    abstract Optional<CurveRequest.Missing> missing(SchematicDesign design);

    abstract CurveRequest request(SchematicDesign design);

    /** Place le curseur sous la souris. */
    abstract void moveCursor(double mouseX, double mouseY);

    abstract void clearCursor();

    /** @return les morceaux du bandeau, du plus utile au moins utile */
    abstract List<Piece> readings(CurveResult result, Locale locale);

    /** @return des phrases entières à lire dans l'infobulle du bandeau */
    abstract List<Component> notes(CurveResult result);

    /** Dessine la courbe dans cette zone, graduations comprises. */
    abstract void draw(CanvasPainter painter, CurveResult result, Area area);

    /**
     * Zone laissée à la courbe et à ses graduations, en pixels physiques.
     *
     * @param scale     agrandissement du texte
     * @param thick     épaisseur d'un trait fin
     * @param rows      nombre d'intervalles lisibles de bas en haut
     * @param columns   nombre d'intervalles lisibles de gauche à droite
     */
    record Area(double left, double top, double right, double bottom, int scale, double thick, int rows, int columns) {

        /** @return cette zone, une fois retirée la place des graduations */
        Area inside(double leftGutter, double rightGutter) {
            return new Area(left + leftGutter, top, right - rightGutter, bottom - LINE * scale, scale, thick, rows,
                    columns);
        }
    }

    // ---- Boutons et champs ----------------------------------------------------------

    void setBounds(int left, int top, int newWidth, int newHeight) {
        x = left;
        y = top;
        width = newWidth;
        height = newHeight;
    }

    /** Crée les boutons. À appeler après {@link #setBounds}. */
    void init(Font font, Consumer<AbstractWidget> add) {
        updates.clear();
        ranges.clear();
        int firstRow = y + 2;
        addControls(font, add, x + 2, firstRow, firstRow + ROW_HEIGHT + 1);
        button(add, x + width - 14, firstRow, 12, () -> Component.literal(editor.large() ? "⤓" : "⤒"),
                () -> text("tip.resize"), editor::toggleLarge);
        button(add, x + width - 27, firstRow, 12, () -> Component.literal(isSlow() ? "✕" : "↻"),
                () -> text(isSlow() ? "tip.abandon" : "tip.recompute"), this::restartOrAbandon);
        update();
    }

    private void restartOrAbandon() {
        if (isSlow()) {
            editor.session().cancel();
            abandoned = true;
        } else {
            asked = null; // relancé au prochain tick
        }
    }

    /** Ajoute un bouton dont le libellé et l'infobulle suivent les réglages. */
    Button button(Consumer<AbstractWidget> add, int left, int top, int size, Supplier<Component> label,
                  Supplier<Component> tip, Runnable action) {
        Button button = Button.builder(Component.empty(), pressed -> {
            action.run();
            update();
        }).bounds(left, top, size, ROW_HEIGHT).build();
        add.accept(button);
        Component[] shown = {null};
        onUpdate(() -> {
            button.setMessage(label.get());
            Component next = tip.get();
            if (!next.equals(shown[0])) { // une infobulle neuve repart de zéro : elle ne s'afficherait jamais
                shown[0] = next;
                button.setTooltip(Tooltip.create(next));
            }
        });
        return button;
    }

    /** Ajoute une action à refaire quand un réglage ou le schéma change. */
    void onUpdate(Runnable update) {
        updates.add(update);
    }

    private void update() {
        updates.forEach(Runnable::run);
        ranges.forEach(RangeFields::show);
    }

    /** Deux champs « de … à … » liés à une plage. */
    final class RangeFields {
        private final EditBox from;
        private final EditBox to;
        private final Supplier<Optional<Range>> value;
        private final Supplier<Range> limits;
        private final Predicate<Range> store;
        private final Supplier<String> unit;
        private String shownFrom = "";
        private String shownTo = "";

        /**
         * @param size   largeur de chaque champ
         * @param value  plage actuelle ; vide si elle n'a pas de sens pour l'instant
         * @param limits bornes, à citer quand une saisie est refusée
         * @param store  enregistre une plage ; faux si elle est refusée
         */
        RangeFields(Font font, Consumer<AbstractWidget> add, int left, int top, int size,
                    Supplier<Optional<Range>> value, Supplier<Range> limits, Predicate<Range> store,
                    Supplier<String> unit) {
            this.value = value;
            this.limits = limits;
            this.store = store;
            this.unit = unit;
            from = field(font, left, top, size, "from");
            to = field(font, left + size + ARROW_WIDTH, top, size, "to");
            add.accept(from);
            add.accept(to);
            ranges.add(this);
        }

        private EditBox field(Font font, int left, int top, int size, String name) {
            EditBox box = new EditBox(font, left, top, size, ROW_HEIGHT, text(name));
            box.setTooltip(Tooltip.create(text("tip." + name)));
            return box;
        }

        private void show() {
            Optional<Range> range = value.get();
            shownFrom = write(from, shownFrom, range.map(Range::from));
            shownTo = write(to, shownTo, range.map(Range::to));
        }

        /** Un champ où le joueur a tapé quelque chose n'est pas réécrit. */
        private String write(EditBox box, String shown, Optional<Double> now) {
            String next = now.map(this::typed).orElse("");
            if (next.equals(shown) || !box.getValue().equals(shown)) {
                return shown;
            }
            box.setValue(next);
            box.moveCursorToStart(false);
            return next;
        }

        /** Une proportion s'écrit « 0.5 », pas « 500m ». */
        private String typed(double number) {
            return unit.get().isEmpty() ? plain(number) : SiValue.format(number);
        }

        private void commit() {
            boolean fromTyped = !from.getValue().equals(shownFrom);
            boolean toTyped = !to.getValue().equals(shownTo);
            Optional<Range> now = value.get();
            if (now.isEmpty() || !fromTyped && !toTyped) {
                return;
            }
            // De 10 Hz – 1 MHz à 2 – 20 MHz, il faut changer les deux bornes avant de juger la plage.
            if (fromTyped != toTyped && (fromTyped ? to : from).isMouseOver(pressedX, pressedY)) {
                return;
            }
            // Un champ laissé tel quel garde sa valeur exacte, et non ses quatre chiffres affichés.
            OptionalDouble start = fromTyped ? SiValue.parse(from.getValue(), unit.get())
                    : OptionalDouble.of(now.get().from());
            OptionalDouble stop = toTyped ? SiValue.parse(to.getValue(), unit.get())
                    : OptionalDouble.of(now.get().to());
            if (start.isEmpty() || stop.isEmpty()
                    || !store.test(new Range(start.getAsDouble(), stop.getAsDouble()))) {
                Range allowed = limits.get();
                Locale locale = InventionReportScreen.locale();
                editor.say(text("bad_range", quantity(allowed.from(), unit.get(), locale),
                        quantity(allowed.to(), unit.get(), locale)), SheetEditorScreen.ERROR);
            }
            revert();
        }

        private void revert() {
            from.setFocused(false);
            to.setFocused(false);
            shownFrom = shownTo = "";
            from.setValue("");
            to.setValue("");
            show();
        }

        void setVisible(boolean visible) {
            from.visible = visible;
            to.visible = visible;
        }

        /** Flèche entre les deux champs, puis l'unité. */
        void drawLabels(GuiGraphics graphics, Font font) {
            if (from.visible) {
                int row = from.getY() + 2;
                graphics.drawString(font, "→", from.getX() + from.getWidth() + 1, row, DIM_TEXT, false);
                graphics.drawString(font, unit.get(), to.getX() + to.getWidth() + 3, row, TEXT, false);
            }
        }
    }

    /** Place de la flèche entre deux champs. */
    static final int ARROW_WIDTH = 9;

    /** À appeler avant {@link #commit} quand c'est un clic qui valide les saisies. */
    void pressed(double mouseX, double mouseY) {
        pressedX = mouseX;
        pressedY = mouseY;
    }

    /** Applique les plages saisies. */
    void commit() {
        ranges.forEach(RangeFields::commit);
        pressedX = pressedY = Double.NaN;
    }

    /** Oublie les saisies en cours. */
    void revert() {
        ranges.forEach(RangeFields::revert);
    }

    // ---- Calcul -----------------------------------------------------------------------

    /** Vingt fois par seconde, tant que le panneau est affiché : relance le calcul si quelque chose a changé. */
    void tick() {
        SchematicDesign design = editor.design();
        CurveSession session = editor.session();
        missing = editor.hasErrors() ? Optional.empty() : missing(design);
        if (editor.hasErrors() || missing.isPresent()) {
            session.cancel();
            asked = null;
            result = null;
            update();
            return;
        }
        CurveRequest request = request(design);
        // Un dessin tout juste modifié attend la première photo : la courbe part de l'état qu'elle montre.
        if ((!request.equals(asked) || !sameCurve(design)) && editor.isSimulated()) {
            asked = request;
            askedDesign = design;
            abandoned = false;
            startedMs = Util.getMillis();
            session.start(editor.calculation(request));
        }
        try {
            session.poll().ifPresent(found -> result = found);
        } catch (IllegalStateException bug) {
            // Une erreur du mod ne doit pas fermer le jeu : le joueur perdrait son schéma.
            LOGGER.error("Tracé d'une courbe interrompu", bug);
            result = new CurveResult.Refused(CurveResult.Reason.DEFECT, Double.NaN,
                    Optional.of(new ErcIssue(ErcIssue.Code.NUMERICAL, new GridPoint(0, 0), "")));
        }
        update();
    }

    /** Le nom et les autres sondes ne changent pas la courbe. */
    private boolean sameCurve(SchematicDesign design) {
        return design == askedDesign || design.family().equals(askedDesign.family())
                && design.parts().equals(askedDesign.parts()) && design.wires().equals(askedDesign.wires());
    }

    /** Le panneau disparaît : un calcul inachevé est abandonné, et sera refait au retour. */
    void suspend() {
        if (editor.session() != null && editor.session().isRunning()) {
            editor.session().cancel();
            asked = null;
        }
        dragging = false;
    }

    private boolean isSlow() {
        return editor.session().isRunning() && Util.getMillis() - startedMs > PATIENCE_MS;
    }

    // ---- Souris -----------------------------------------------------------------------

    /** Un clic sur la courbe pose le curseur, un clic sur le bandeau l'enlève. */
    void click(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + width || mouseY < y + ScopePanel.HEADER || mouseY >= y + height
                || result == null) {
            return;
        }
        if (mouseY < stripBottom) {
            clearCursor();
        } else {
            dragging = true;
            moveCursor(mouseX, mouseY);
        }
    }

    /** @return {@code true} si la souris tient le curseur */
    boolean drag(double mouseX, double mouseY) {
        if (dragging) {
            moveCursor(mouseX, mouseY);
        }
        return dragging;
    }

    void release() {
        dragging = false;
    }

    // ---- Dessin -----------------------------------------------------------------------

    void render(GuiGraphics graphics, Font font, CanvasPainter painter, double guiScale, Locale locale) {
        int left = x + 2;
        int right = x + width - 2;
        int top = y + ScopePanel.HEADER;
        int bottom = y + height - 2;
        graphics.fill(left, top, right, bottom, BACKGROUND);
        ranges.forEach(range -> range.drawLabels(graphics, font));

        stripBottom = top;
        Optional<Component> message = message(locale);
        if (message.isPresent()) {
            drawMessage(graphics, font, message.get(), left + 2, top, right - 2, bottom);
        } else if (result != null) {
            boolean roomy = bottom - top >= ROOMY_HEIGHT;
            List<List<Piece>> lines = pack(strip(locale), right - left - 4, roomy ? ROOMY_LINES : 1,
                    piece -> font.width(piece.text()));
            for (int i = 0; i < lines.size(); i++) {
                int column = left + 2;
                for (Piece piece : lines.get(i)) {
                    graphics.drawString(font, piece.text(), column, top + 1 + LINE * i, piece.color(), false);
                    column += font.width(piece.text()) + PIECE_GAP;
                }
            }
            stripBottom = top + 2 + LINE * lines.size();
            int plotTop = stripBottom;
            painter.draw(() -> draw(painter, result, new Area(left * guiScale, plotTop * guiScale, right * guiScale,
                    bottom * guiScale, (int) Math.max(1, guiScale), Math.max(1, Math.round(guiScale / 2)),
                    bottom - plotTop - LINE >= TALL_PLOT ? 4 : 2, Math.clamp((right - left) / COLUMN, 2, 8))));
        }
        if (isSlow()) {
            int share = (int) ((right - left) * editor.session().progress());
            graphics.fill(left, top - 1, left + Math.max(2, share), top, NOTICE);
        }
    }

    /** @return ce qu'il faut dire à la place de la courbe, s'il n'y en a pas */
    private Optional<Component> message(Locale locale) {
        if (editor.hasErrors()) {
            return Optional.of(text("drawing_error"));
        }
        if (missing.isPresent()) {
            return Optional.of(text("missing." + missing.get().name().toLowerCase(Locale.ROOT)));
        }
        if (result instanceof CurveResult.Refused refused && !isSlow()) {
            return Optional.of(refusal(refused, locale));
        }
        if (result == null || result instanceof CurveResult.Refused) {
            return abandoned ? Optional.of(text("abandoned")) : isSlow() ? Optional.of(progressText())
                    : result == null ? Optional.of(Component.empty()) : Optional.empty();
        }
        return Optional.empty();
    }

    private static Component refusal(CurveResult.Refused refused, Locale locale) {
        String key = "refused." + refused.reason().name().toLowerCase(Locale.ROOT);
        return switch (refused.reason()) {
            case OSCILLATES -> Double.isNaN(refused.hertz()) ? text(key)
                    : text(key + "_at", EngineeringFormat.format(refused.hertz(), "Hz", locale));
            case DEFECT -> text(key, InventionReportScreen.issueText(refused.issue().orElseThrow()));
            case UNSTABLE, NO_SIGNAL, LOOSE_PROBE -> text(key);
        };
    }

    private Component progressText() {
        return text("computing", Math.round(editor.session().progress() * 100));
    }

    private void drawMessage(GuiGraphics graphics, Font font, Component message, int left, int top, int right,
                             int bottom) {
        List<FormattedCharSequence> lines = font.split(message, right - left);
        int shown = Math.min(lines.size(), (bottom - top - 2) / 9);
        int row = (top + bottom - 9 * shown) / 2 + 1;
        for (int i = 0; i < shown; i++) {
            graphics.drawCenteredString(font, lines.get(i), (left + right) / 2, row + 9 * i, TEXT);
        }
    }

    private List<Piece> strip(Locale locale) {
        if (isSlow()) {
            return List.of(new Piece(progressText(), NOTICE));
        }
        List<Piece> pieces = new ArrayList<>();
        if (abandoned) {
            pieces.add(new Piece(text("abandoned_short"), NOTICE));
        }
        pieces.addAll(readings(result, locale));
        return pieces;
    }

    /** @return l'infobulle du bandeau : toutes les lectures, et les explications */
    List<Component> tooltip(double mouseX, double mouseY, Locale locale) {
        if (result == null || result instanceof CurveResult.Refused || mouseX < x + 2 || mouseX >= x + width - 2
                || mouseY < y + ScopePanel.HEADER || mouseY >= stripBottom) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        strip(locale).forEach(piece -> lines.add(piece.text().copy().withColor(piece.color() & 0xFFFFFF)));
        lines.addAll(notes(result));
        return lines;
    }

    /**
     * Répartit des morceaux sur quelques lignes, sans en couper aucun. Ceux qui ne tiennent pas sont remplacés par
     * « … » : l'infobulle les montre.
     */
    static List<List<Piece>> pack(List<Piece> pieces, int width, int maxLines, ToIntFunction<Piece> measure) {
        Piece more = new Piece(Component.literal("…"), DIM_TEXT);
        int moreWidth = PIECE_GAP + measure.applyAsInt(more);
        List<List<Piece>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        int used = 0;
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            int wide = measure.applyAsInt(piece) + (used > 0 ? PIECE_GAP : 0);
            // Sur la dernière ligne, on garde la place des points de suspension s'il reste des morceaux.
            int kept = lines.size() == maxLines && i < pieces.size() - 1 ? moreWidth : 0;
            if (used + wide + kept > width && used > 0) {
                if (lines.size() == maxLines) {
                    lines.getLast().add(more);
                    return lines;
                }
                lines.add(new ArrayList<>());
                wide = measure.applyAsInt(piece);
                used = 0;
            }
            lines.getLast().add(piece);
            used += wide;
        }
        return lines;
    }

    // ---- Textes -------------------------------------------------------------------------

    static Component text(String key, Object... arguments) {
        return Component.translatable("screen.siliciumcraft.curve." + key, arguments);
    }

    /** @return « CH2 », comme à l'oscilloscope */
    static String channelName(SchematicDesign design, GridPoint probe) {
        return Component.translatable("screen.siliciumcraft.scope.selected", design.probes().indexOf(probe) + 1)
                .getString();
    }

    static int channelColor(SchematicDesign design, GridPoint probe) {
        return ScopePanel.CHANNEL_COLORS[Math.max(0, design.probes().indexOf(probe))
                % ScopePanel.CHANNEL_COLORS.length];
    }

    /** @return la valeur et son unité ; les courants descendent jusqu'au pico, comme les fuites d'une jonction */
    static String quantity(double value, String unit, Locale locale) {
        if (unit.isEmpty()) {
            return String.format(locale, "%.2f", value);
        }
        return unit.equals("A") ? EngineeringFormat.formatFine(value, unit, locale)
                : EngineeringFormat.format(value, unit, locale);
    }

    /** @return une graduation, courte : « 20m », ou « 0.5 » pour une proportion */
    static String tick(double value, String unit) {
        return unit.isEmpty() ? plain(value) : SiValue.format(value) + unit;
    }

    private static String plain(double value) {
        return value == 0.0 ? "0" : BigDecimal.valueOf(value).round(new MathContext(PLAIN_DIGITS)).stripTrailingZeros()
                .toPlainString();
    }
}
