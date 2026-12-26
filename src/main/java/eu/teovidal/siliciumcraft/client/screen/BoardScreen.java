package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.design.BurntPart;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.network.BoardStatusPayload;
import eu.teovidal.siliciumcraft.network.SetSlowdownPayload;
import eu.teovidal.siliciumcraft.network.WatchBoardPayload;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.board.BoardStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Écran d'une carte posée : alimentation, état, vitesse, ralenti et valeur de chaque port. Il n'y a
 * pas de Menu : l'écran redemande l'état au serveur toutes les {@link #REFRESH_TICKS} ticks.
 */
public class BoardScreen extends Screen {

    private static final int REFRESH_TICKS = 10;
    /** Marge au-delà de la portée du joueur, en blocs : la même que celle du serveur. */
    private static final double REACH_MARGIN = 4.0;

    // ---- Disposition, en pixels d'interface (pensée pour 427 × 240) ------------------
    /** Largeur voulue ; un écran de 320 pixels en laisse un peu moins. */
    private static final int MAX_PANEL_WIDTH = 344;
    private static final int PANEL_HEIGHT = 228;
    private static final int PADDING = 8;
    private static final int LINE = 11;
    private static final int PORT_ROW = 10;
    private static final int STATE_Y = 20;
    private static final int SUPPLY_Y = 44;
    private static final int SPEED_Y = SUPPLY_Y + 2 * LINE;
    private static final int SLOWDOWN_Y = SPEED_Y + LINE + 2;
    private static final int HEADER_Y = SLOWDOWN_Y + 20;
    /** Du titre des colonnes à la première ligne du tableau. */
    private static final int HEADER_HEIGHT = LINE + 2;
    /** Colonnes du tableau des ports, depuis le bord gauche du panneau. */
    private static final int NAME_X = PADDING;
    private static final int DIRECTION_X = 88;
    private static final int FACE_X = 112;
    private static final int RANK_X = 164;
    private static final int VALUE_X = 204;
    private static final int MINUS_X = PADDING + 46;
    private static final int PLUS_X = MINUS_X + 104;
    private static final int BUTTON = 14;

    // ---- Couleurs ---------------------------------------------------------------
    private static final int PANEL = 0xF023272F;
    private static final int EDGE = 0xFF3A414D;
    private static final int TITLE = 0xFFFFD54A;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int OK = 0xFF7FD08A;
    private static final int WARNING = 0xFFFFA726;
    private static final int ERROR = 0xFFFF5A52;

    private final BlockPos pos;
    /** {@code null} tant que le serveur n'a pas répondu. */
    private BoardStatusPayload status;
    /** Ralenti demandé et pas encore confirmé par le serveur ; 0 s'il n'y en a pas. */
    private long requested;
    private int ticks;
    private int scroll;
    private int panelWidth;
    private int left;
    private int top;
    private Button minusButton;
    private Button plusButton;

    public BoardScreen(BlockPos pos) {
        super(Component.translatable("screen.siliciumcraft.board.title"));
        this.pos = pos;
    }

    /** Nouvel état envoyé par le serveur. */
    public void update(BoardStatusPayload received) {
        if (received.pos().equals(pos)) {
            status = received;
            if (received.slowdown() == requested) {
                requested = 0;
            }
        }
    }

    @Override
    protected void init() {
        panelWidth = Math.min(MAX_PANEL_WIDTH, width - 2);
        left = (width - panelWidth) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        minusButton = addRenderableWidget(Button.builder(Component.literal("−"), b -> step(false))
                .bounds(left + MINUS_X, top + SLOWDOWN_Y, BUTTON, BUTTON)
                .tooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.board.less_slow")))
                .build());
        plusButton = addRenderableWidget(Button.builder(Component.literal("+"), b -> step(true))
                .bounds(left + PLUS_X, top + SLOWDOWN_Y, BUTTON, BUTTON)
                .tooltip(Tooltip.create(Component.translatable("screen.siliciumcraft.board.more_slow")))
                .build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(left + panelWidth - PADDING - 50, top + 4, 50, BUTTON).build());
        updateButtons();
        watch();
    }

    private void watch() {
        PacketDistributor.sendToServer(new WatchBoardPayload(pos));
    }

    private void step(boolean slower) {
        requested = BoardStatus.stepSlowdown(slowdown(), slower);
        PacketDistributor.sendToServer(new SetSlowdownPayload(pos, requested));
        setFocused(null);
    }

    /** @return le ralenti à afficher : celui que le joueur vient de demander, sinon celui du serveur */
    private long slowdown() {
        return requested != 0 ? requested : status.slowdown();
    }

    private void updateButtons() {
        minusButton.active = status != null && slowdown() > 1;
        plusButton.active = status != null && BoardStatus.stepSlowdown(slowdown(), true) > slowdown();
    }

    @Override
    public void tick() {
        // Carte cassée ou joueur parti : le serveur ne répondrait plus.
        if (!minecraft.level.getBlockState(pos).is(ModBlocks.PCB)
                || !minecraft.player.canInteractWithBlock(pos, REACH_MARGIN)) {
            onClose();
            return;
        }
        if (++ticks % REFRESH_TICKS == 0) {
            watch();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (status != null) {
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0,
                    Math.max(0, status.ports().size() - portRows()));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** Le tableau des ports descend d'une ligne quand il faut annoncer des composants grillés. */
    private int headerY() {
        return status.burnt().isEmpty() ? HEADER_Y : HEADER_Y + LINE;
    }

    private int portsY() {
        return headerY() + HEADER_HEIGHT;
    }

    private int portRows() {
        return (PANEL_HEIGHT - portsY() - 4) / PORT_ROW;
    }

    // ---- Dessin ---------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left - 1, top - 1, left + panelWidth + 1, top + PANEL_HEIGHT + 1, EDGE);
        graphics.fill(left, top, left + panelWidth, top + PANEL_HEIGHT, PANEL);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateButtons();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (status == null) {
            text(graphics, Component.translatable("screen.siliciumcraft.board.loading"), PADDING, 7, DIM_TEXT);
            return;
        }
        drawName(graphics);
        drawState(graphics);
        drawMeasures(graphics);
        drawWarmth(graphics);
        drawAmbient(graphics);
        drawSlowdown(graphics);
        drawBurnt(graphics, mouseX, mouseY);
        drawPorts(graphics);
    }

    private void text(GuiGraphics graphics, Component content, int x, int y, int color) {
        graphics.drawString(font, content, left + x, top + y, color, false);
    }

    private void text(GuiGraphics graphics, String content, int x, int y, int color) {
        graphics.drawString(font, content, left + x, top + y, color, false);
    }

    private void drawName(GuiGraphics graphics) {
        Component name = status.state() == BoardStatus.State.NO_CIRCUIT
                ? Component.translatable("screen.siliciumcraft.board.no_circuit")
                : status.name().isBlank() ? Component.translatable("screen.siliciumcraft.report.unnamed")
                : Component.literal(status.name());
        text(graphics, name, PADDING, 7, TITLE);
    }

    private void drawState(GuiGraphics graphics) {
        Component state = switch (status.state()) {
            case NO_CIRCUIT -> Component.translatable("screen.siliciumcraft.board.state.no_circuit");
            case REFUSED -> Component.translatable("screen.siliciumcraft.board.state.refused",
                    status.defect().map(InventionReportScreen::issueText).orElse(Component.empty()));
            case OVERVOLTAGE -> Component.translatable("screen.siliciumcraft.board.state.overvoltage",
                    measure(status.supply().maxInputV(), "V"));
            case NO_POWER -> Component.translatable("screen.siliciumcraft.board.state.no_power",
                    measure(status.supply().minVccV(), "V"));
            case COMPILING -> Component.translatable("screen.siliciumcraft.board.state.compiling");
            case WAITING -> Component.translatable("screen.siliciumcraft.board.state.waiting");
            case CONFLICT -> Component.translatable("screen.siliciumcraft.board.state.conflict");
            case RUNNING -> Component.translatable("screen.siliciumcraft.board.state.running");
        };
        int color = switch (status.state()) {
            case NO_CIRCUIT -> DIM_TEXT;
            case REFUSED, OVERVOLTAGE, NO_POWER -> ERROR;
            case COMPILING, WAITING, CONFLICT -> WARNING;
            case RUNNING -> OK;
        };
        // Un défaut de plan peut être long : deux lignes.
        List<FormattedCharSequence> lines = font.split(state, panelWidth - 2 * PADDING);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), left + PADDING, top + STATE_Y + i * LINE, color, false);
        }
    }

    private void drawMeasures(GuiGraphics graphics) {
        text(graphics, Component.translatable("screen.siliciumcraft.board.supply", measure(status.supplyV(), "V"),
                measure(status.supply().outputV(status.supplyV()), "V")), PADDING, SUPPLY_Y, TEXT);
        text(graphics, Component.translatable("screen.siliciumcraft.board.consumption",
                measure(status.powerW(), "W"), measure(status.currentA(), "A")), PADDING, SUPPLY_Y + LINE, TEXT);
        if (!status.state().isRunning()) {
            text(graphics, Component.translatable("screen.siliciumcraft.board.speed_unknown"), PADDING, SPEED_Y,
                    DIM_TEXT);
            return;
        }
        // Arrondi par défaut : 99,9 % ne s'affiche pas « 100 % ».
        int percent = (int) Math.floor(status.speed() * 100.0);
        Component speed = Component.translatable("screen.siliciumcraft.board.speed", percent);
        boolean late = percent < 100;
        text(graphics, late ? Component.translatable("screen.siliciumcraft.board.late", speed) : speed, PADDING,
                SPEED_Y, late ? WARNING : TEXT);
    }

    /** « Lumière : 250 lx · 22 °C », à droite de la ligne de vitesse d'une carte à capteurs. */
    private void drawAmbient(GuiGraphics graphics) {
        List<String> measures = new ArrayList<>();
        status.lux().ifPresent(lux -> measures.add(
                Component.translatable("screen.siliciumcraft.board.light", measure(lux, "lx")).getString()));
        status.celsius().ifPresent(celsius -> measures.add(Component.translatable(
                "screen.siliciumcraft.board.temperature", Long.toString(Math.round(celsius))).getString()));
        String line = String.join(" · ", measures);
        text(graphics, line, panelWidth - PADDING - font.width(line), SPEED_Y, TEXT);
    }

    /** « Chauffe : 54 % », à droite de la ligne d'alimentation d'une carte à tubes. */
    private void drawWarmth(GuiGraphics graphics) {
        if (status.warmth() < 0.0) {
            return;
        }
        int percent = (int) Math.round(status.warmth() * 100.0);
        Component warmth = Component.translatable("screen.siliciumcraft.board.warmth", percent);
        text(graphics, warmth, panelWidth - PADDING - font.width(warmth), SUPPLY_Y,
                percent < 100 ? WARNING : TEXT);
    }

    private void drawSlowdown(GuiGraphics graphics) {
        int y = SLOWDOWN_Y + 3;
        long slowdown = slowdown();
        text(graphics, Component.translatable("screen.siliciumcraft.board.slowdown"), PADDING, y, TEXT);
        // Les séparateurs de milliers insécables manquent à la police du jeu.
        String factor = "×" + String.format(InventionReportScreen.locale(), "%,d", slowdown)
                .replace('\u202F', ' ').replace('\u00A0', ' ');
        int middle = (MINUS_X + BUTTON + PLUS_X) / 2;
        text(graphics, factor, middle - font.width(factor) / 2, y, TITLE);
        BoardStatus.Duration real = BoardStatus.realTime(slowdown);
        Component equivalence = slowdown == 1
                ? Component.translatable("screen.siliciumcraft.board.real_time")
                : Component.translatable("screen.siliciumcraft.board.equivalence."
                        + real.unit().name().toLowerCase(Locale.ROOT),
                        InventionReportScreen.quantity(real.value(), ""));
        text(graphics, equivalence, PLUS_X + BUTTON + 6, y, DIM_TEXT);
    }

    /** « Grillé, donc retiré : R3 (Résistance) » ; la liste complète est dans l'infobulle si elle est coupée. */
    private void drawBurnt(GuiGraphics graphics, int mouseX, int mouseY) {
        if (status.burnt().isEmpty()) {
            return;
        }
        Component full = Component.translatable("screen.siliciumcraft.board.burnt",
                BurntPart.describe(status.burnt()));
        int y = HEADER_Y - 3;
        int room = panelWidth - 2 * PADDING;
        boolean cut = font.width(full) > room;
        text(graphics, cut ? font.plainSubstrByWidth(full.getString(), room - font.width("…")) + "…"
                : full.getString(), PADDING, y, ERROR);
        if (cut && mouseX >= left + PADDING && mouseX < left + PADDING + room
                && mouseY >= top + y && mouseY < top + y + font.lineHeight) {
            graphics.renderTooltip(font, font.split(full, room), mouseX, mouseY);
        }
    }

    private void drawPorts(GuiGraphics graphics) {
        graphics.fill(left + PADDING, top + headerY() - 3, left + panelWidth - PADDING, top + headerY() - 2, EDGE);
        String header = "screen.siliciumcraft.board.column.";
        text(graphics, Component.translatable(header + "port"), NAME_X, headerY(), DIM_TEXT);
        text(graphics, Component.translatable(header + "direction"), DIRECTION_X, headerY(), DIM_TEXT);
        text(graphics, Component.translatable(header + "face"), FACE_X, headerY(), DIM_TEXT);
        text(graphics, Component.translatable(header + "rank"), RANK_X, headerY(), DIM_TEXT);
        text(graphics, Component.translatable(header + "value"), VALUE_X, headerY(), DIM_TEXT);
        List<BoardStatusPayload.Port> ports = status.ports();
        if (ports.isEmpty()) {
            text(graphics, Component.translatable("screen.siliciumcraft.pinout.no_ports"), NAME_X, portsY(),
                    DIM_TEXT);
            return;
        }
        scroll = Math.clamp(scroll, 0, Math.max(0, ports.size() - portRows()));
        for (int i = 0; i < Math.min(portRows(), ports.size() - scroll); i++) {
            drawPort(graphics, ports.get(scroll + i), portsY() + i * PORT_ROW);
        }
        if (ports.size() > portRows()) { // barre de défilement
            int track = portRows() * PORT_ROW;
            int from = top + portsY() + track * scroll / ports.size();
            graphics.fill(left + panelWidth - 4, from, left + panelWidth - 2,
                    from + track * portRows() / ports.size(), DIM_TEXT);
        }
    }

    private void drawPort(GuiGraphics graphics, BoardStatusPayload.Port entry, int y) {
        var port = entry.port();
        int rank = entry.slot().firstRank();
        text(graphics, font.plainSubstrByWidth(port.name(), DIRECTION_X - NAME_X - 4), NAME_X, y, TEXT);
        text(graphics, Component.translatable(port.input() ? "screen.siliciumcraft.pinout.in_short"
                : "screen.siliciumcraft.pinout.out_short"), DIRECTION_X, y, DIM_TEXT);
        text(graphics, Component.translatable("screen.siliciumcraft.pinout.face."
                + entry.slot().face().name().toLowerCase(Locale.ROOT)), FACE_X, y, DIM_TEXT);
        text(graphics, port.width() == 1 ? Integer.toString(rank) : rank + "–" + (rank + port.width() - 1),
                RANK_X, y, DIM_TEXT);
        String value = entry.bus().map(word -> word.text(rank, port.width())).orElse("");
        if (entry.redstone() != BoardStatusPayload.NO_REDSTONE) {
            String redstone = Component.translatable("screen.siliciumcraft.board.redstone", entry.redstone())
                    .getString();
            value = value.isEmpty() ? redstone : value + " · " + redstone;
        }
        text(graphics, value.isEmpty() ? "—" : value, VALUE_X, y, TEXT);
    }

    private static String measure(double value, String unit) {
        return EngineeringFormat.format(value, unit, InventionReportScreen.locale());
    }
}
