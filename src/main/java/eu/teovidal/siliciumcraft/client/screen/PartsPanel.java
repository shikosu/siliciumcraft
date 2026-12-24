package eu.teovidal.siliciumcraft.client.screen;

import eu.teovidal.siliciumcraft.fabrication.Plan;
import eu.teovidal.siliciumcraft.menu.PartsData;
import eu.teovidal.siliciumcraft.registry.ModItems;
import eu.teovidal.siliciumcraft.sim.board.PartsList;
import eu.teovidal.siliciumcraft.sim.silicon.ChipPackage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Volet des pièces à monter, à droite de la fenêtre d'une machine : « ce qu'elle a / ce qu'il faut ». */
final class PartsPanel {

    private static final int WIDTH = 92;
    private static final int GAP = 2;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 10;

    /** Identifiants courts et compris partout, affichés tels quels. */
    private static final Set<String> PLAIN_NAMES =
            Set.of("resistor", "capacitor", "inductor", "switch", "diode", "npn", "pnp", "nmos", "pmos");

    private record Line(Component name, String count, boolean missing) {

        Line(Component name, int owned, int required) {
            this(name, owned + "/" + required, owned < required);
        }
    }

    private final IntUnaryOperator required;
    private final IntUnaryOperator owned;
    private final Supplier<ItemStack> planStack;
    private final UnaryOperator<PartsList> share;
    @Nullable
    private final ChipPackage chipBox;
    /** Plan posé, lu une fois ; {@code null} sans plan. */
    @Nullable
    private Plan plan;

    /**
     * @param required  pièces demandées, par ligne de {@link PartsData}
     * @param owned     pièces détenues, par ligne
     * @param planStack le plan suivi, s'il est dans la machine : il donne le nom des puces
     * @param share     la part de ce plan que monte la machine
     * @param chipBox   le seul boîtier de puce qu'elle accepte ; {@code null} si tous conviennent
     */
    PartsPanel(IntUnaryOperator required, IntUnaryOperator owned, Supplier<ItemStack> planStack,
               UnaryOperator<PartsList> share, @Nullable ChipPackage chipBox) {
        this.required = required;
        this.owned = owned;
        this.planStack = planStack;
        this.share = share;
        this.chipBox = chipBox;
    }

    /** @return la place du volet, à droite de cette fenêtre ; vide quand il n'est pas affiché */
    Optional<Rect2i> area(int windowRight, int top) {
        int lines = lines().size();
        return lines == 0 ? Optional.empty()
                : Optional.of(new Rect2i(windowRight + GAP, top, WIDTH, (lines + 1) * LINE_HEIGHT + 2 * MARGIN));
    }

    void renderBackground(GuiGraphics graphics, int windowRight, int top) {
        area(windowRight, top).ifPresent(area ->
                WindowStyle.panel(graphics, area.getX(), area.getY(), area.getWidth(), area.getHeight()));
    }

    /** Coordonnées relatives au coin de la fenêtre. */
    void renderLabels(GuiGraphics graphics, Font font, int windowWidth) {
        List<Line> lines = lines();
        if (lines.isEmpty()) {
            return;
        }
        int x = windowWidth + GAP + MARGIN;
        int y = MARGIN;
        graphics.drawString(font, Component.translatable("screen.siliciumcraft.machine.parts"), x, y,
                WindowStyle.TEXT, false);
        for (Line line : lines) {
            y += LINE_HEIGHT;
            int countX = x + WIDTH - 2 * MARGIN - font.width(line.count());
            int color = line.missing() ? WindowStyle.ERROR_TEXT : WindowStyle.TEXT;
            graphics.drawString(font, font.plainSubstrByWidth(line.name().getString(), countX - x - 2), x, y, color,
                    false);
            graphics.drawString(font, line.count(), countX, y, color, false);
        }
    }

    /** Le serveur envoie les nombres ; les noms des puces se lisent dans le plan posé. */
    private List<Line> lines() {
        ItemStack stack = planStack.get();
        if (plan == null || !plan.isFrom(stack)) {
            plan = Plan.read(stack);
        }
        List<Line> lines = new ArrayList<>();
        int kinds = ModItems.components().size();
        for (int i = 0; i < PartsData.lines(); i++) {
            if (required.applyAsInt(i) > 0) {
                if (i == kinds && chipBox != null) {
                    lines.add(new Line(Component.translatable("screen.siliciumcraft.assembly.chips_in",
                            chipBox.name()), "", false));
                }
                lines.add(new Line(i < kinds ? kindName(ModItems.components().get(i).getId().getPath())
                        : chipName(i - kinds), owned.applyAsInt(i), required.applyAsInt(i)));
            }
        }
        List<PartsList.Chips> chips = chips();
        if (chips.size() > PartsData.MAX_CHIP_LINES) {
            int hidden = chips.size() - PartsData.MAX_CHIP_LINES;
            lines.add(new Line(Component.translatable("screen.siliciumcraft.machine.more_chips"), "+" + hidden, false));
        }
        return lines;
    }

    /** Les composants sans nom court prennent celui de leur item ; le quartz en a un à lui. */
    private static Component kindName(String kindId) {
        if (kindId.equals(PartsList.QUARTZ_KIND)) {
            return Component.translatable("screen.siliciumcraft.logic.quartz");
        }
        return PLAIN_NAMES.contains(kindId) ? Component.literal(kindId)
                : ModItems.forComponent(kindId).map(Item::getDescription).orElse(Component.literal(kindId));
    }

    /** @return les puces que monte la machine, dans l'ordre du serveur ; aucune si le plan n'est pas là */
    private List<PartsList.Chips> chips() {
        return plan == null || plan.parts() == null ? List.of() : share.apply(plan.parts()).chips();
    }

    private Component chipName(int index) {
        List<PartsList.Chips> chips = chips();
        if (index >= chips.size()) {
            return ModItems.CHIP.get().getDescription(); // plan pas encore arrivé, ou resté au poste
        }
        PartsList.Chips chip = chips.get(index);
        return Component.literal(chip.name() + " " + chip.key().tier().name());
    }
}
