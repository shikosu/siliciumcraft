package eu.teovidal.siliciumcraft.client.screen;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.challenge.ChallengeOutcome;
import eu.teovidal.siliciumcraft.challenge.ChallengeService;
import eu.teovidal.siliciumcraft.challenge.LeaderboardView;
import eu.teovidal.siliciumcraft.challenge.PlayerChallenges;
import eu.teovidal.siliciumcraft.client.ChallengeNotebook;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialButton;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.network.ChallengeResultPayload;
import eu.teovidal.siliciumcraft.network.RequestLeaderboardPayload;
import eu.teovidal.siliciumcraft.network.SubmitChallengePayload;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.sim.challenge.Challenge;
import eu.teovidal.siliciumcraft.sim.challenge.ChallengeCatalog;
import eu.teovidal.siliciumcraft.sim.challenge.Distribution;
import eu.teovidal.siliciumcraft.sim.challenge.Leaderboard;
import eu.teovidal.siliciumcraft.sim.challenge.Measures;
import eu.teovidal.siliciumcraft.sim.challenge.Metric;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Banc de défis : la liste à gauche ; à droite l'énoncé, le résultat du dernier essai et le classement ; en bas, le
 * plan à présenter. L'écran ne calcule rien : il envoie l'emplacement d'un plan et affiche la réponse du serveur.
 */
public class ChallengeScreen extends Screen implements TutorialSubject {

    // ---- Disposition, en pixels d'interface : tout tient dans 320 × 240, la plus petite fenêtre du jeu ----------
    private static final int MAX_WIDTH = 392;
    private static final int PANEL_HEIGHT = 230;
    private static final int PADDING = 5;
    private static final int LINE = 10;
    private static final int LIST_Y = 22;
    private static final int LIST_WIDTH = 118;
    /** Une ligne de la liste : 17 défis au plus dans la hauteur de la fenêtre. */
    private static final int LIST_ROW = 12;
    private static final int LEVEL_MARK = 3;
    private static final int TAB_Y = 34;
    private static final int TAB_HEIGHT = 14;
    private static final int PAGE_Y = TAB_Y + TAB_HEIGHT + 4;
    private static final int BUTTON_HEIGHT = 16;
    private static final int FOOTER_Y = PANEL_HEIGHT - BUTTON_HEIGHT - 6;
    private static final int PAGE_HEIGHT = FOOTER_Y - PAGE_Y - 4;
    private static final int ARROW_WIDTH = 12;
    private static final int SUBMIT_WIDTH = 60;
    /** Place d'une valeur au classement : « 8,90 MHz » fait 42 pixels. */
    private static final int VALUE_ROOM = 46;
    private static final int SCROLLBAR = 2;
    /** Entre le panneau et les bords d'une fenêtre étroite, des deux côtés réunis. */
    private static final int WINDOW_MARGIN = 4;
    /** Ce qui entoure les textes dans le panneau : la liste, trois marges, la barre de défilement et son écart. */
    private static final int AROUND_TEXT = 3 * PADDING + LIST_WIDTH + SCROLLBAR + 2;
    /** Largeur des textes dans la plus petite fenêtre du jeu, de 320 pixels. */
    static final int NARROWEST_TEXT = 320 - WINDOW_MARGIN - AROUND_TEXT;
    private static final int SCROLL_STEP = 10;
    private static final int GAP = 5;
    private static final int CHART_HEIGHT = 40;
    private static final int BAR_WIDTH = 8;

    /** Marge au-delà de la portée du joueur, en blocs : la même que celle du serveur. */
    private static final double REACH_MARGIN = 4.0;

    // ---- Couleurs --------------------------------------------------------------------
    private static final int PANEL = 0xF023272F;
    private static final int EDGE = 0xFF3A414D;
    private static final int TITLE = 0xFFFFD54A;
    private static final int TEXT = 0xFFE0E4EA;
    private static final int DIM_TEXT = 0xFF9098A4;
    private static final int OK = 0xFF7FD08A;
    private static final int WARNING = 0xFFFFA726;
    private static final int ERROR = 0xFFFF5A52;
    private static final int BAR = 0xFF5B6B84;
    private static final int REFERENCE = 0xFF4FC3F7;

    private enum Page {
        BRIEF, RESULT, RANKING
    }

    /** Morceau d'une page, posé sous les précédents. */
    private interface Block {
        int height();

        void draw(GuiGraphics graphics, int x, int y);
    }

    private final BlockPos pos;
    private PlayerChallenges progress;
    private Challenge challenge = ChallengeNotebook.chosen();
    private Page page = Page.BRIEF;
    /** Classements reçus du serveur pendant que l'écran est ouvert. */
    private final Map<String, LeaderboardView> views = new HashMap<>();
    private Metric ranked = challenge.metrics().getFirst();
    /** Défi dont l'essai est en cours ; {@code null} s'il n'y en a pas. */
    @Nullable
    private Challenge running;
    /** Emplacement du plan choisi dans l'inventaire ; −1 si aucun ne convient. */
    private int planSlot = -1;

    private final Map<Challenge, Button> rows = new HashMap<>();
    private final Map<Page, Button> tabs = new EnumMap<>(Page.class);
    private final List<Button> metricButtons = new ArrayList<>();
    private Button previousPlan;
    private Button nextPlan;
    private Button submit;

    private List<Block> blocks = List.of();
    private int contentHeight;
    private int scroll;
    private int panelWidth;
    private int left;
    private int top;

    public ChallengeScreen(BlockPos pos, PlayerChallenges progress) {
        super(Component.translatable("screen.siliciumcraft.challenges.title"));
        this.pos = pos;
        this.progress = progress;
        if (ChallengeNotebook.outcome(challenge).isPresent()) {
            page = Page.RESULT;
        }
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.CHALLENGE_BENCH;
    }

    // ---- Réponses du serveur -------------------------------------------------------------

    /** Classement envoyé par le serveur. */
    public void update(LeaderboardView view) {
        views.put(view.challenge(), view);
        rebuild();
    }

    /** Fin d'un essai. */
    public void finish(ChallengeResultPayload result) {
        progress = result.progress();
        running = null;
        if (result.challenge().equals(challenge.id())) {
            show(Page.RESULT);
        }
        updateRows();
    }

    // ---- Construction -----------------------------------------------------------------------

    @Override
    protected void init() {
        panelWidth = Math.min(MAX_WIDTH, width - WINDOW_MARGIN);
        left = (width - panelWidth) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        rows.clear();
        for (Challenge candidate : ChallengeCatalog.all()) {
            rows.put(candidate, addRenderableWidget(Button.builder(Component.empty(), pressed -> choose(candidate))
                    .bounds(left + PADDING + LEVEL_MARK, top + LIST_Y + rows.size() * LIST_ROW,
                            LIST_WIDTH - LEVEL_MARK, LIST_ROW - 1)
                    .tooltip(Tooltip.create(ChallengeWording.level(candidate))).build()));
        }
        updateRows();

        tabs.clear();
        int tabWidth = pageWidth() / Page.values().length;
        for (Page target : Page.values()) {
            tabs.put(target, addRenderableWidget(Button.builder(
                            ChallengeWording.text("tab." + target.name().toLowerCase(Locale.ROOT)),
                            pressed -> show(target))
                    .bounds(pageLeft() + target.ordinal() * tabWidth, top + TAB_Y, tabWidth - 1, TAB_HEIGHT).build()));
        }

        int footer = top + FOOTER_Y;
        int submitLeft = left + panelWidth - PADDING - SUBMIT_WIDTH;
        previousPlan = addRenderableWidget(Button.builder(Component.literal("<"), pressed -> stepPlan(-1))
                .bounds(pageLeft(), footer, ARROW_WIDTH, BUTTON_HEIGHT).build());
        nextPlan = addRenderableWidget(Button.builder(Component.literal(">"), pressed -> stepPlan(1))
                .bounds(submitLeft - 4 - ARROW_WIDTH, footer, ARROW_WIDTH, BUTTON_HEIGHT).build());
        submit = addRenderableWidget(Button.builder(ChallengeWording.text("submit"), pressed -> submit())
                .bounds(submitLeft, footer, SUBMIT_WIDTH, BUTTON_HEIGHT)
                .tooltip(Tooltip.create(ChallengeWording.text("submit.tip"))).build());
        addRenderableWidget(TutorialButton.create(this, this, left + panelWidth - PADDING - TutorialButton.SIZE,
                top + 5));
        choosePlan();
        show(page);
    }

    private int pageLeft() {
        return left + PADDING + LIST_WIDTH + PADDING;
    }

    private int pageWidth() {
        return left + panelWidth - PADDING - pageLeft();
    }

    /** Largeur des textes : la barre de défilement garde sa place. */
    private int textWidth() {
        return panelWidth - AROUND_TEXT;
    }

    private void updateRows() {
        rows.forEach((candidate, button) -> button.setMessage(progress.hasPassed(candidate)
                ? Component.literal("✔ ").append(ChallengeWording.name(candidate)).withStyle(ChatFormatting.GREEN)
                : ChallengeWording.name(candidate)));
    }

    private void choose(Challenge chosen) {
        challenge = chosen;
        ChallengeNotebook.choose(chosen);
        ranked = chosen.metrics().getFirst();
        choosePlan();
        show(page == Page.RESULT ? Page.BRIEF : page);
    }

    private void show(Page target) {
        page = target;
        scroll = 0;
        metricButtons.forEach(this::removeWidget);
        metricButtons.clear();
        if (page == Page.RANKING) {
            PacketDistributor.sendToServer(new RequestLeaderboardPayload(pos, challenge.id()));
            int buttonWidth = pageWidth() / Challenge.MAX_METRICS;
            for (Metric metric : challenge.metrics()) {
                metricButtons.add(addRenderableWidget(Button.builder(ChallengeWording.metric(metric), pressed -> {
                    ranked = metric;
                    rebuild();
                }).bounds(pageLeft() + metricButtons.size() * buttonWidth, top + PAGE_Y, buttonWidth - 1, TAB_HEIGHT)
                        .tooltip(Tooltip.create(ChallengeWording.metricHelp(metric))).build()));
            }
        }
        rebuild();
    }

    // ---- Choix du plan -----------------------------------------------------------------------------

    private List<Integer> plans() {
        Inventory inventory = minecraft.player.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (ChallengeService.accepts(challenge, inventory.getItem(slot))) {
                slots.add(slot);
            }
        }
        return slots;
    }

    /** Garde le plan choisi s'il convient encore ; sinon celui en main, ou le premier de l'inventaire. */
    private void choosePlan() {
        List<Integer> plans = plans();
        if (!plans.contains(planSlot)) {
            int held = minecraft.player.getInventory().selected;
            planSlot = plans.contains(held) ? held : plans.isEmpty() ? -1 : plans.getFirst();
        }
        boolean several = plans.size() > 1;
        previousPlan.active = several;
        nextPlan.active = several;
        submit.active = planSlot >= 0 && running == null;
    }

    private void stepPlan(int step) {
        List<Integer> plans = plans();
        if (!plans.isEmpty()) {
            planSlot = plans.get(Math.floorMod(plans.indexOf(planSlot) + step, plans.size()));
        }
    }

    private ItemStack plan() {
        return planSlot < 0 ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(planSlot);
    }

    private void submit() {
        running = challenge;
        PacketDistributor.sendToServer(new SubmitChallengePayload(pos, challenge.id(), planSlot));
        choosePlan();
        show(Page.RESULT);
    }

    @Override
    public void tick() {
        // Banc cassé ou joueur parti : le serveur ne répondrait plus.
        if (!minecraft.level.getBlockState(pos).is(ModBlocks.CHALLENGE_BENCH)
                || !minecraft.player.canInteractWithBlock(pos, REACH_MARGIN)) {
            onClose();
            return;
        }
        choosePlan();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
            return true;
        }
        scroll = Math.clamp(scroll - (int) (Math.signum(scrollY) * SCROLL_STEP), 0, maxScroll());
        return true;
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - pageHeight());
    }

    /** Le classement laisse une ligne aux boutons des grandeurs. */
    private int pageTop() {
        return top + PAGE_Y + (page == Page.RANKING ? TAB_HEIGHT + 4 : 0);
    }

    private int pageHeight() {
        return top + PAGE_Y + PAGE_HEIGHT - pageTop();
    }

    // ---- Pages ---------------------------------------------------------------------------------------

    private void rebuild() {
        List<Block> built = new ArrayList<>();
        switch (page) {
            case BRIEF -> brief(built);
            case RESULT -> result(built);
            case RANKING -> ranking(built);
        }
        blocks = built;
        contentHeight = built.stream().mapToInt(Block::height).sum();
        scroll = Math.min(scroll, maxScroll());
    }

    private void brief(List<Block> built) {
        built.add(paragraph(ChallengeWording.goal(challenge), TEXT));
        built.add(gap());
        built.add(paragraph(ChallengeWording.plan(challenge), DIM_TEXT));
        String inputs = challenge.spec().labels(true);
        if (!inputs.isEmpty()) {
            built.add(paragraph(ChallengeWording.text("ports.inputs", inputs), REFERENCE));
        }
        built.add(paragraph(ChallengeWording.text("ports.outputs", challenge.spec().labels(false)), REFERENCE));
        built.add(gap());
        Measures best = progress.best(challenge);
        List<List<Cell>> lines = new ArrayList<>();
        lines.add(header("measure", "reference", "record"));
        for (Metric metric : challenge.metrics()) {
            lines.add(measures(metric, OptionalDouble.empty(), challenge.reference().get(metric), best.get(metric)));
        }
        built.add(table(lines));
        built.add(gap());
        for (Metric metric : challenge.metrics()) {
            built.add(paragraph(Component.empty().append(ChallengeWording.metric(metric)).append(" : ")
                    .append(ChallengeWording.metricHelp(metric)), DIM_TEXT));
        }
        if (!progress.hasPassed(challenge)) {
            built.add(gap());
            built.add(paragraph(ChallengeWording.text("reward", challenge.experience()), OK));
        }
    }

    private void result(List<Block> built) {
        if (challenge == running) {
            built.add(paragraph(ChallengeWording.text("running"), WARNING));
            return;
        }
        Optional<ChallengeOutcome> outcome = ChallengeNotebook.outcome(challenge);
        if (outcome.isEmpty()) {
            built.add(paragraph(ChallengeWording.text("no_result"), DIM_TEXT));
            return;
        }
        built.add(paragraph(ChallengeWording.verdict(outcome.get()),
                outcome.get() instanceof ChallengeOutcome.Passed ? OK : ERROR));
        built.add(gap());
        switch (outcome.get()) {
            case ChallengeOutcome.Passed passed -> passed(built, passed);
            case ChallengeOutcome.Failed failed -> {
                for (Component line : ChallengeWording.failure(failed.failure())) {
                    built.add(paragraph(line, TEXT));
                }
            }
            case ChallengeOutcome.Crashed crashed -> { } // la première ligne dit tout
            case ChallengeOutcome.NotStarted notStarted -> { }
        }
    }

    private void passed(List<Block> built, ChallengeOutcome.Passed passed) {
        List<List<Cell>> lines = new ArrayList<>();
        lines.add(header("measure", "obtained", "reference", "before"));
        boolean record = false;
        for (Metric metric : challenge.metrics()) {
            OptionalDouble before = passed.before().get(metric);
            OptionalDouble obtained = passed.measures().get(metric);
            lines.add(measures(metric, obtained, challenge.reference().get(metric), before));
            record |= before.isPresent() && metric.isBetter(obtained.orElseThrow(), before.getAsDouble());
        }
        built.add(table(lines));
        built.add(gap());
        if (record) {
            built.add(paragraph(ChallengeWording.text("record_beaten"), OK));
        }
        if (passed.measures().beats(challenge.reference())) {
            built.add(paragraph(ChallengeWording.text("reference_beaten"), OK));
        }
        if (passed.copied()) {
            built.add(paragraph(ChallengeWording.text("copied"), WARNING));
        }
        if (passed.experience() > 0) {
            built.add(paragraph(ChallengeWording.text("experience", passed.experience()), OK));
        }
    }

    private void ranking(List<Block> built) {
        LeaderboardView view = views.get(challenge.id());
        if (view == null) {
            built.add(paragraph(ChallengeWording.text("ranking.loading"), DIM_TEXT));
            return;
        }
        for (LeaderboardView.Board board : view.boards()) {
            if (board.metric() == ranked) {
                ranking(built, board);
            }
        }
    }

    private void ranking(List<Block> built, LeaderboardView.Board board) {
        if (board.values().isEmpty()) {
            built.add(paragraph(ChallengeWording.text("ranking.empty"), DIM_TEXT));
        }
        DateTimeFormatter dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(InventionReportScreen.locale()).withZone(ZoneId.systemDefault());
        for (Leaderboard.Row row : board.top()) {
            built.add(new RankRow(row.rank() + ". " + row.name(), ChallengeWording.value(ranked, row.value()),
                    dates.format(Instant.ofEpochMilli(row.dateMs())), row.own() ? TITLE : TEXT));
        }
        built.add(gap());
        built.add(paragraph(board.rank() > 0
                ? ChallengeWording.text("ranking.own", board.rank(), board.values().size())
                : ChallengeWording.text("ranking.unranked"), DIM_TEXT));
        built.add(new Chart(ranked, board, challenge.reference().get(ranked).orElseThrow()));
    }

    // ---- Morceaux de page -------------------------------------------------------------------------------

    private static Block gap() {
        return new Block() {
            @Override
            public int height() {
                return GAP;
            }

            @Override
            public void draw(GuiGraphics graphics, int x, int y) {
                // Rien : c'est un espace.
            }
        };
    }

    private Block paragraph(Component text, int color) {
        List<FormattedCharSequence> lines = font.split(text, textWidth());
        return new Block() {
            @Override
            public int height() {
                return lines.size() * LINE;
            }

            @Override
            public void draw(GuiGraphics graphics, int x, int y) {
                for (int i = 0; i < lines.size(); i++) {
                    graphics.drawString(font, lines.get(i), x, y + i * LINE, color, false);
                }
            }
        };
    }

    private record Cell(Component text, int color) {
    }

    /** Intitulés à gauche, puis des colonnes alignées à droite. */
    private Block table(List<List<Cell>> rows) {
        TableLayout layout = TableLayout.of(textWidth(), rows.stream()
                .map(row -> row.stream().mapToInt(cell -> font.width(cell.text())).toArray()).toList());
        return new Block() {
            @Override
            public int height() {
                return rows.size() * LINE;
            }

            @Override
            public void draw(GuiGraphics graphics, int x, int y) {
                for (List<Cell> row : rows) {
                    graphics.drawString(font, row.getFirst().text(), x, y, row.getFirst().color(), false);
                    for (int i = 1; i < row.size(); i++) {
                        Cell cell = row.get(i);
                        int cellLeft = x + layout.rights().get(i - 1) - font.width(cell.text());
                        graphics.drawString(font, cell.text(), cellLeft, y, cell.color(), false);
                    }
                    y += LINE;
                }
            }
        };
    }

    private static List<Cell> header(String... columns) {
        return Arrays.stream(columns).map(column -> new Cell(ChallengeWording.text("column." + column), DIM_TEXT))
                .toList();
    }

    /**
     * Une grandeur : la mesure de l'essai s'il y en a une, la référence, puis le record. Ce qui bat la référence est en
     * vert.
     */
    private static List<Cell> measures(Metric metric, OptionalDouble obtained, OptionalDouble reference,
                                       OptionalDouble record) {
        List<Cell> cells = new ArrayList<>();
        cells.add(new Cell(ChallengeWording.metric(metric), TEXT));
        obtained.ifPresent(value -> cells.add(new Cell(number(metric, obtained), color(metric, value, reference))));
        cells.add(new Cell(number(metric, reference), REFERENCE));
        cells.add(new Cell(number(metric, record), record.isPresent()
                ? color(metric, record.getAsDouble(), reference) : DIM_TEXT));
        return cells;
    }

    private static int color(Metric metric, double value, OptionalDouble reference) {
        return metric.isBetter(value, reference.orElseThrow()) ? OK : TEXT;
    }

    private static Component number(Metric metric, OptionalDouble value) {
        return Component.literal(value.isPresent() ? ChallengeWording.value(metric, value.getAsDouble()) : "—");
    }

    /** Une ligne du classement ; un nom trop long est coupé. */
    private final class RankRow implements Block {
        private final String name;
        private final String value;
        private final String date;
        private final int color;

        RankRow(String name, String value, String date, int color) {
            int room = textWidth() - font.width(date) - VALUE_ROOM - GAP;
            this.name = font.width(name) <= room ? name : font.plainSubstrByWidth(name, room - font.width("…")) + "…";
            this.value = value;
            this.date = date;
            this.color = color;
        }

        @Override
        public int height() {
            return LINE;
        }

        @Override
        public void draw(GuiGraphics graphics, int x, int y) {
            int dateLeft = x + textWidth() - font.width(date);
            graphics.drawString(font, name, x, y, color, false);
            graphics.drawString(font, value, dateLeft - GAP - font.width(value), y, color, false);
            graphics.drawString(font, date, dateLeft, y, DIM_TEXT, false);
        }
    }

    /** Répartition des joueurs, en échelle logarithmique ; la tranche du joueur et la référence sont repérées. */
    private final class Chart implements Block {
        private final Metric metric;
        private final Distribution distribution;
        private final int ownBin;
        private final int referenceBin;

        Chart(Metric metric, LeaderboardView.Board board, double reference) {
            this.metric = metric;
            this.distribution = Distribution.of(board.values(), List.of(reference), textWidth() / BAR_WIDTH);
            this.referenceBin = distribution.binOf(reference);
            // Les valeurs vont de la meilleure à la moins bonne : le rang du joueur donne la sienne.
            this.ownBin = board.rank() > 0 ? distribution.binOf(board.values().get(board.rank() - 1)) : -1;
        }

        @Override
        public int height() {
            return GAP + CHART_HEIGHT + 2 + 2 * LINE;
        }

        @Override
        public void draw(GuiGraphics graphics, int x, int y) {
            int base = y + GAP + CHART_HEIGHT;
            int right = x + distribution.counts().length * BAR_WIDTH;
            int tallest = Math.max(1, distribution.tallest());
            int mark = x + referenceBin * BAR_WIDTH + BAR_WIDTH / 2;
            graphics.fill(mark, base - CHART_HEIGHT, mark + 1, base, REFERENCE);
            for (int bin = 0; bin < distribution.counts().length; bin++) {
                int count = distribution.counts()[bin];
                if (count > 0) {
                    int barLeft = x + bin * BAR_WIDTH;
                    // Un seul joueur reste visible à côté d'une foule.
                    int barHeight = Math.max(2, count * (CHART_HEIGHT - 4) / tallest);
                    graphics.fill(barLeft + 1, base - barHeight, barLeft + BAR_WIDTH - 1, base,
                            bin == ownBin ? TITLE : BAR);
                }
            }
            graphics.fill(x, base, right, base + 1, DIM_TEXT);
            graphics.drawString(font, ChallengeWording.value(metric, distribution.lowest()), x, base + 3, DIM_TEXT,
                    false);
            String highest = ChallengeWording.value(metric, distribution.highest());
            graphics.drawString(font, highest, right - font.width(highest), base + 3, DIM_TEXT, false);
            Component better = ChallengeWording.text(metric.higherIsBetter() ? "ranking.higher" : "ranking.lower");
            graphics.drawString(font, better, x + (right - x - font.width(better)) / 2, base + 3, DIM_TEXT, false);
            graphics.drawString(font, ChallengeWording.text("ranking.reference_mark"), x, base + 3 + LINE, REFERENCE,
                    false);
            if (ownBin >= 0) {
                Component you = ChallengeWording.text("ranking.own_mark");
                graphics.drawString(font, you, right - font.width(you), base + 3 + LINE, TITLE, false);
            }
        }
    }

    // ---- Dessin -----------------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left - 1, top - 1, left + panelWidth + 1, top + PANEL_HEIGHT + 1, EDGE);
        graphics.fill(left, top, left + panelWidth, top + PANEL_HEIGHT, PANEL);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, left + PADDING, top + 7, TITLE, false);
        long passed = ChallengeCatalog.all().stream().filter(progress::hasPassed).count();
        Component count = ChallengeWording.text("count", passed, ChallengeCatalog.all().size());
        graphics.drawString(font, count, left + panelWidth - PADDING - TutorialButton.SIZE - GAP - font.width(count),
                top + 7, DIM_TEXT, false);
        graphics.drawString(font, ChallengeWording.name(challenge), pageLeft(), top + LIST_Y + 1, TEXT, false);
        rows.forEach((candidate, button) -> graphics.fill(button.getX() - LEVEL_MARK, button.getY(), button.getX() - 1,
                button.getY() + button.getHeight(), switch (candidate.level()) {
                    case STARTER -> OK;
                    case CONFIRMED -> WARNING;
                    case EXPERT -> ERROR;
                }));
        outline(graphics, rows.get(challenge));
        outline(graphics, tabs.get(page));
        if (page == Page.RANKING) {
            outline(graphics, metricButtons.get(challenge.metrics().indexOf(ranked)));
        }
        drawPage(graphics);
        drawPlan(graphics, mouseX, mouseY);
    }

    private static void outline(GuiGraphics graphics, Button button) {
        graphics.renderOutline(button.getX(), button.getY(), button.getWidth(), button.getHeight(), TITLE);
    }

    private void drawPage(GuiGraphics graphics) {
        int x = pageLeft();
        int y = pageTop();
        graphics.enableScissor(x, y, x + pageWidth(), y + pageHeight());
        int blockY = y - scroll;
        for (Block block : blocks) {
            block.draw(graphics, x, blockY);
            blockY += block.height();
        }
        graphics.disableScissor();
        if (maxScroll() > 0) {
            int track = pageHeight();
            int thumb = track * track / contentHeight;
            int thumbY = y + (track - thumb) * scroll / maxScroll();
            int barLeft = x + pageWidth() - SCROLLBAR;
            graphics.fill(barLeft, y, barLeft + SCROLLBAR, y + track, EDGE);
            graphics.fill(barLeft, thumbY, barLeft + SCROLLBAR, thumbY + thumb, DIM_TEXT);
        }
    }

    private void drawPlan(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = previousPlan.getX() + ARROW_WIDTH + 3;
        int right = nextPlan.getX() - 3;
        int y = top + FOOTER_Y;
        ItemStack plan = plan();
        if (plan.isEmpty()) {
            List<FormattedCharSequence> lines = font.split(ChallengeWording.text(challenge.isLogic()
                    ? "no_plan.logic" : "no_plan.schematic"), right - x);
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                graphics.drawString(font, lines.get(i), x, y - 1 + i * 9, ERROR, false);
            }
            return;
        }
        graphics.renderItem(plan, x, y);
        String name = plan.getHoverName().getString();
        int room = right - x - 18;
        graphics.drawString(font, font.width(name) <= room ? name
                : font.plainSubstrByWidth(name, room - font.width("…")) + "…", x + 18, y + 4, TEXT, false);
        if (mouseX >= x && mouseX < right && mouseY >= y && mouseY < y + BUTTON_HEIGHT) {
            graphics.renderTooltip(font, plan, mouseX, mouseY);
        }
    }
}
