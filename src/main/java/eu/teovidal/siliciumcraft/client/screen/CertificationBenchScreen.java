package eu.teovidal.siliciumcraft.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.block.BenchStatus;
import eu.teovidal.siliciumcraft.block.CertificationBenchBlockEntity;
import eu.teovidal.siliciumcraft.client.tutorial.TutorialSubject;
import eu.teovidal.siliciumcraft.item.EngineeringFormat;
import eu.teovidal.siliciumcraft.menu.CertificationBenchMenu;
import eu.teovidal.siliciumcraft.registry.ModBlocks;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.cpu.CpuSpec;
import eu.teovidal.siliciumcraft.sim.cpu.InstrClass;
import eu.teovidal.siliciumcraft.sim.cpu.asm.Disassembler;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationReport;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CertificationRun;
import eu.teovidal.siliciumcraft.sim.cpu.cert.CpuCertificate;
import eu.teovidal.siliciumcraft.sim.cpu.cert.Field;
import eu.teovidal.siliciumcraft.sim.silicon.Lithography;
import eu.teovidal.siliciumcraft.sim.silicon.MacroKind;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Écran du banc de certification, dessiné par code : l'objet et son état en haut, le verdict dessous. */
public class CertificationBenchScreen extends AbstractContainerScreen<CertificationBenchMenu> implements TutorialSubject {

    public static final String PREFIX = "screen.siliciumcraft.certification.";

    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF555555;
    private static final int SLOT_BACKGROUND = 0xFF8B8B8B;
    private static final int BAR = 0xFF2E7D32;
    private static final int TEXT = 0x404040;
    private static final int ERROR_TEXT = 0xA01010;
    private static final int OK_TEXT = 0x1F6B2C;
    private static final int HELP_TEXT = 0x20407A;

    private static final int MARGIN = 8;
    private static final int LINE_HEIGHT = 10;
    private static final int STATUS_X = 32;
    private static final int STATUS_Y = 18;
    private static final int BAR_Y = 29;
    private static final int BAR_HEIGHT = 6;
    private static final int TEXT_Y = 40;
    /** Coûts en 256es de cycle. */
    private static final double Q8 = 256.0;
    private static final double PICOSECONDS_PER_SECOND = 1.0e12;

    public CertificationBenchScreen(CertificationBenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = CertificationBenchMenu.WIDTH;
        this.imageHeight = CertificationBenchMenu.HEIGHT;
        this.inventoryLabelX = CertificationBenchMenu.INVENTORY_X;
        this.inventoryLabelY = CertificationBenchMenu.PLAYER_INVENTORY_Y - 11;
    }

    @Override
    public ItemLike tutorialSubject() {
        return ModBlocks.CERTIFICATION_BENCH;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, SHADOW);
        graphics.fill(leftPos, topPos, leftPos + imageWidth - 2, topPos + imageHeight - 2, LIGHT);
        graphics.fill(leftPos + 2, topPos + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, PANEL);
        for (Slot slot : menu.slots) {
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, SHADOW);
            graphics.fill(x, y, x + 17, y + 17, LIGHT);
            graphics.fill(x, y, x + 16, y + 16, SLOT_BACKGROUND);
        }
        if (underTest()) {
            int left = leftPos + STATUS_X;
            int width = imageWidth - STATUS_X - MARGIN;
            int top = topPos + BAR_Y;
            graphics.fill(left, top, left + width, top + BAR_HEIGHT, SHADOW);
            graphics.fill(left + 1, top + 1,
                    left + 1 + (width - 2) * menu.testsDone() / CertificationRun.TEST_COUNT,
                    top + BAR_HEIGHT - 1, BAR);
        }
    }

    private boolean underTest() {
        return menu.status() == BenchStatus.TESTING || menu.status() == BenchStatus.NO_POWER;
    }

    private record Line(Component text, int color) {
    }

    private List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        BenchStatus status = menu.status();
        if (status == BenchStatus.EMPTY) {
            lines.add(new Line(text("intro"), TEXT));
        } else if (underTest()) {
            int test = Math.min(menu.testsDone(), CertificationRun.TEST_COUNT - 1);
            lines.add(new Line(text("progress", test + 1, CertificationRun.TEST_COUNT,
                    testName(CertificationRun.testName(test))), TEXT));
        }
        // Le verdict arrive par son propre paquet : il peut suivre l'état d'une image.
        menu.verdict().ifPresent(verdict -> {
            switch (verdict) {
                case CertificationReport.Certified certified -> certificate(lines, certified.certificate());
                case CertificationReport.Refused refused ->
                        lines.add(new Line(InventionReportScreen.issueText(refused.issue()), ERROR_TEXT));
                case CertificationReport.Failed failed -> failure(lines, failed);
                case CertificationReport.Crashed crashed -> { } // la ligne d'état dit tout
            }
        });
        return lines;
    }

    private void certificate(List<Line> lines, CpuCertificate certificate) {
        Locale locale = InventionReportScreen.locale();
        CpuSpec cpu = certificate.spec();
        Lithography tier = certificate.chip().tier();
        double frequencyHz = PICOSECONDS_PER_SECOND / cpu.timing().periodPs(
                MacroSpec.memory(MacroKind.ROM).accessPs(tier), MacroSpec.memory(MacroKind.RAM).accessPs(tier));
        lines.add(new Line(text("name", cpu.name()), TEXT));
        lines.add(new Line(Component.empty().append(text("tier", tier.name())).append(" · ")
                .append(text("frequency", EngineeringFormat.format(frequencyHz, "Hz", locale))), TEXT));
        lines.add(new Line(text("power", EngineeringFormat.format(
                cpu.staticPowerW() + cpu.energyPerCycleJ() * frequencyHz, "W", locale)), TEXT));
        lines.add(new Line(text("cpi"), TEXT));
        // Deux familles par ligne.
        InstrClass[] families = InstrClass.values();
        for (int i = 0; i + 1 < families.length; i += 2) {
            lines.add(new Line(Component.literal(" ").append(cost(cpu, families[i], locale)).append("   ")
                    .append(cost(cpu, families[i + 1], locale)), TEXT));
        }
        ItemStack tried = menu.getSlot(0).getItem();
        if (!tried.isEmpty() && !tried.has(ModDataComponents.SILICON_CHIP)
                && CertificationBenchBlockEntity.accepts(tried)) {
            lines.add(new Line(text("plan_only"), HELP_TEXT));
        }
    }

    private static Component cost(CpuSpec cpu, InstrClass family, Locale locale) {
        return text("family." + name(family), String.format(locale, "%.2f", cpu.cycles().of(family) / Q8));
    }

    private static void failure(List<Line> lines, CertificationReport.Failed failed) {
        lines.add(new Line(text("test", testName(failed.test())), TEXT));
        lines.add(new Line(text("instruction", failed.index() + 1, hex(failed.pc())), TEXT));
        lines.add(new Line(Component.literal("  " + Disassembler.text(failed.word(), failed.pc())), TEXT));
        Field field = failed.field();
        String help = name(field);
        if (field == Field.STUCK) {
            if (failed.expected() == 0) {
                lines.add(new Line(text("too_long"), ERROR_TEXT));
                help = "too_long";
            } else {
                lines.add(new Line(text("field.stuck"), ERROR_TEXT));
                lines.add(new Line(text("cycles", failed.expected()), TEXT));
            }
        } else if (field == Field.UNDEFINED) {
            lines.add(new Line(text("field.undefined"), ERROR_TEXT));
            lines.add(new Line(text("expected_undefined", hex(failed.expected())), TEXT));
        } else if (isStore(field) && failed.expected() == failed.actual()) {
            lines.add(new Line(text("late"), ERROR_TEXT));
            help = "late";
        } else {
            lines.add(new Line(text("field." + name(field)), ERROR_TEXT));
            lines.add(new Line(text("expected", hex(failed.expected()), hex(failed.actual())), TEXT));
        }
        lines.add(new Line(text("help." + help), HELP_TEXT));
    }

    private static boolean isStore(Field field) {
        return field == Field.STORE_ADDRESS || field == Field.STORE_DATA || field == Field.STORE_ENABLE;
    }

    private static String hex(int value) {
        return String.format("0x%08X", value);
    }

    private static Component testName(String test) {
        return test.equals(CertificationRun.RANDOM_TEST) ? text("random") : Component.literal(test);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    /** Coordonnées relatives au coin de la fenêtre. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        BenchStatus status = menu.status();
        int statusColor = switch (status) {
            case CERTIFIED -> OK_TEXT;
            case NO_POWER, REFUSED, FAILED, CRASHED -> ERROR_TEXT;
            case EMPTY, TESTING -> TEXT;
        };
        // Deux lignes au plus à droite de l'emplacement ; une seule quand la barre est dessous.
        List<FormattedCharSequence> header =
                font.split(text("status." + name(status)), imageWidth - STATUS_X - MARGIN);
        for (int i = 0; i < Math.min(header.size(), underTest() ? 1 : 2); i++) {
            graphics.drawString(font, header.get(i), STATUS_X, STATUS_Y + i * LINE_HEIGHT, statusColor, false);
        }
        int y = TEXT_Y;
        for (Line line : lines()) {
            for (FormattedCharSequence part : font.split(line.text(), imageWidth - 2 * MARGIN)) {
                if (y > inventoryLabelY - LINE_HEIGHT) {
                    graphics.drawString(font, "…", imageWidth - 2 * MARGIN, inventoryLabelY, TEXT, false);
                    return;
                }
                graphics.drawString(font, part, MARGIN, y, line.color(), false);
                y += LINE_HEIGHT;
            }
        }
    }
}
