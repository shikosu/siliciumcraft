package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import eu.teovidal.siliciumcraft.client.canvas.SiValue;
import eu.teovidal.siliciumcraft.item.InventionSheetItem;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.schematic.ErcIssue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Résultat du banc d'invention, présenté comme une petite fiche technique. */
public class InventionReportScreen extends Screen {

    private static final int PAPER = 0xFFF2EEDF;
    private static final int INK = 0xFF1E2430;
    private static final int RULE = 0xFFB9B29A;
    private static final int PASS = 0xFF1E7A3C;
    private static final int FAIL = 0xFFB3261E;
    private static final int ROW = 11;
    private static final int PADDING = 10;
    private static final double PS = 1.0e-12;

    @Nullable
    private final Screen parent;
    private final String designName;
    private final List<ErcIssue> issues;
    private final Optional<InventionReport> report;
    private static final Pattern DECIMAL = Pattern.compile("-?\\d+\\.\\d+");

    /** Lignes de la fiche : intitulé et valeur, ou texte libre (valeur {@code null}). */
    private final List<Line> lines = new ArrayList<>();
    private Component verdict;
    private boolean accepted;
    private int cardWidth;
    private int cardHeight;

    private record Line(FormattedCharSequence label, String value) {
    }

    /** @param parent écran à retrouver à la fermeture ; {@code null} pour revenir au jeu */
    public InventionReportScreen(@Nullable Screen parent, String designName, List<ErcIssue> issues,
                                 Optional<InventionReport> report) {
        super(Component.translatable("screen.siliciumcraft.report.title"));
        this.parent = parent;
        this.designName = designName;
        this.issues = List.copyOf(issues);
        this.report = report;
    }

    /** Phrase d'un défaut : sa traduction, suivie du repère ou de la précision. */
    static Component issueText(ErcIssue issue) {
        Component text = Component.translatable(
                "erc.siliciumcraft." + issue.code().name().toLowerCase(Locale.ROOT));
        Component detailed = issue.detail().isEmpty() ? text
                : Component.empty().append(text).append(" (" + issue.detail() + ")");
        return issue.path().isEmpty() ? detailed : Component.empty().append(detailed).append(" ")
                .append(Component.translatable("erc.siliciumcraft.in_path", issue.path()));
    }

    /** @return la locale de la langue choisie dans le jeu, pour le séparateur décimal */
    public static Locale locale() {
        String code = Minecraft.getInstance().getLanguageManager().getSelected();
        return Locale.forLanguageTag(code.replace('_', '-'));
    }

    /** @return la valeur avec préfixe et unité, avec la virgule des langues qui l'utilisent */
    static String quantity(double value, String unit) {
        char separator = java.text.DecimalFormatSymbols.getInstance(locale()).getDecimalSeparator();
        String number = SiValue.format(value).replace('.', separator);
        if (unit.isEmpty()) {
            return number;
        }
        // Le préfixe se colle à l'unité : « 3,007 ns », pas « 3,007n s ».
        char last = number.charAt(number.length() - 1);
        return Character.isLetter(last)
                ? number.substring(0, number.length() - 1) + " " + last + unit : number + " " + unit;
    }

    @Override
    protected void init() {
        cardWidth = Math.min(260, width - 16);
        lines.clear();
        accepted = false;
        if (report.isEmpty()) {
            verdict = Component.translatable("screen.siliciumcraft.report.untestable");
            issues.forEach(issue -> text(issueText(issue)));
        } else {
            switch (report.get()) {
                case InventionReport.Accepted result -> accept(result);
                case InventionReport.Rejected refusal -> {
                    verdict = Component.translatable("screen.siliciumcraft.report.rejected");
                    text(Component.translatable("bench.siliciumcraft."
                            + refusal.reason().name().toLowerCase(Locale.ROOT), arguments(refusal)));
                    issues.forEach(issue -> text(issueText(issue)));
                }
            }
        }
        cardHeight = Math.min(height - 36, 40 + lines.size() * ROW + PADDING);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(width / 2 - 50, (height + cardHeight - 24) / 2 + 4, 100, 20).build());
    }

    /** @return les valeurs du refus, écrites comme dans la langue du jeu */
    private static Object[] arguments(InventionReport.Rejected refusal) {
        List<String> values = refusal.values();
        if (refusal.reason() == InventionReport.Reason.COMPONENT_BURNT) {
            String unit = values.get(2);
            return new Object[] {quantity(Double.parseDouble(values.get(0)), unit),
                    quantity(Double.parseDouble(values.get(1)), unit), values.get(3)};
        }
        char separator = java.text.DecimalFormatSymbols.getInstance(locale()).getDecimalSeparator();
        return values.stream().map(value -> DECIMAL.matcher(value).matches()
                ? value.replace('.', separator) : value).toArray();
    }

    private void accept(InventionReport.Accepted result) {
        accepted = true;
        verdict = Component.translatable("screen.siliciumcraft.report.accepted");
        GateSpecs specs = result.specs();
        row("gate", Component.translatable(InventionSheetItem.gateKey(result.type())).getString());
        row("family", result.family().name() + ", "
                + quantity(result.family().supplyV(), "V"));
        row("inputs", Integer.toString(result.inputCount()));
        row("delay", quantity(specs.propagationDelayPs() * PS, "s"));
        row("energy", quantity(specs.switchingEnergyJ(), "J"));
        row("static_power", quantity(specs.staticPowerW(), "W"));
        row("fan_out", Integer.toString(specs.fanOut()));
        row("noise_high", quantity(result.noiseMarginHighV(), "V"));
        row("noise_low", quantity(result.noiseMarginLowV(), "V"));
        issues.forEach(issue -> text(issueText(issue)));
    }

    private void row(String key, String value) {
        lines.add(new Line(Component.translatable("screen.siliciumcraft.report." + key)
                .getVisualOrderText(), value));
    }

    private void text(Component content) {
        font.split(content, cardWidth - 2 * PADDING)
                .forEach(line -> lines.add(new Line(line, null)));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xD0101418);
        int left = (width - cardWidth) / 2;
        int top = (height - cardHeight - 24) / 2;
        int right = left + cardWidth;
        graphics.fill(left, top, right, top + cardHeight, PAPER);
        graphics.renderOutline(left + 3, top + 3, cardWidth - 6, cardHeight - 6, RULE);
        Component heading = Component.translatable("screen.siliciumcraft.report.heading",
                designName.isBlank()
                        ? Component.translatable("screen.siliciumcraft.report.unnamed")
                        : Component.literal(designName));
        graphics.drawString(font, font.plainSubstrByWidth(heading.getString(),
                cardWidth - 2 * PADDING), left + PADDING, top + 9, INK, false);
        graphics.fill(left + PADDING, top + 20, right - PADDING, top + 34,
                accepted ? PASS : FAIL);
        graphics.drawString(font, verdict, left + PADDING + 4, top + 23, 0xFFFFFFFF, false);

        int y = top + 40;
        for (Line line : lines) {
            if (y + ROW > top + cardHeight - 4) {
                break;
            }
            graphics.drawString(font, line.label(), left + PADDING, y, INK, false);
            if (line.value() != null) {
                graphics.drawString(font, line.value(),
                        right - PADDING - font.width(line.value()), y, INK, false);
                graphics.fill(left + PADDING, y + 9, right - PADDING, y + 10, 0x40807860);
            }
            y += ROW;
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
