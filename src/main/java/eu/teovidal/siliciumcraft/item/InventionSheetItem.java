package eu.teovidal.siliciumcraft.item;

import java.util.List;
import java.util.Locale;

import eu.teovidal.siliciumcraft.network.AudioReportPayload;
import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.progression.BenchService;
import eu.teovidal.siliciumcraft.progression.PlayerInventions;
import eu.teovidal.siliciumcraft.registry.ModAttachments;
import eu.teovidal.siliciumcraft.registry.ModDataComponents;
import eu.teovidal.siliciumcraft.sim.audio.bench.AudioReport;
import eu.teovidal.siliciumcraft.sim.invention.InventionReport;
import eu.teovidal.siliciumcraft.sim.logic.GateSpecs;
import eu.teovidal.siliciumcraft.sim.logic.GateType;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Fiche d'invention : la datasheet d'une porte inventée, ou d'un module de synthé. Un clic droit apprend la porte,
 * ou rouvre les mesures du module, sans user la fiche.
 */
public class InventionSheetItem extends Item {

    public static final String LEARNED_KEY = "message.siliciumcraft.invention.learned";
    public static final String KNOWN_KEY = "message.siliciumcraft.invention.known";

    public static final String GATE_KEY = "tooltip.siliciumcraft.sheet.gate";
    public static final String FAMILY_KEY = "tooltip.siliciumcraft.sheet.family";
    public static final String DELAY_KEY = "tooltip.siliciumcraft.sheet.delay";
    public static final String POWER_KEY = "tooltip.siliciumcraft.sheet.power";
    public static final String FAN_OUT_KEY = "tooltip.siliciumcraft.sheet.fan_out";
    public static final String MARGINS_KEY = "tooltip.siliciumcraft.sheet.margins";
    public static final String INVENTOR_KEY = "tooltip.siliciumcraft.sheet.inventor";

    /** Sa « traduction » est le code de langue, pour choisir la virgule ou le point décimal. */
    public static final String NUMBER_LOCALE_KEY = "siliciumcraft.number_locale";

    private static final double SECONDS_PER_PS = 1.0e-12;

    public InventionSheetItem(Properties properties) {
        super(properties);
    }

    /** @return la clé du nom d'une porte */
    public static String gateKey(GateType type) {
        return "gate.siliciumcraft." + type.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        AudioInvention audio = stack.get(ModDataComponents.AUDIO_INVENTION);
        if (audio != null) {
            openAudioReport(audio, player);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        Invention invention = stack.get(ModDataComponents.INVENTION);
        if (invention == null) {
            return InteractionResultHolder.pass(stack); // fiche vierge
        }
        if (!level.isClientSide) {
            PlayerInventions known = player.getData(ModAttachments.INVENTIONS);
            if (known.contains(invention.id())) {
                player.displayClientMessage(Component.translatable(KNOWN_KEY), true);
            } else if (known.isFull()) {
                player.displayClientMessage(Component.translatable(BenchService.INVENTORY_FULL_KEY), true);
            } else {
                player.setData(ModAttachments.INVENTIONS, known.with(invention));
                player.displayClientMessage(Component.translatable(LEARNED_KEY), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Rouvre les mesures d'un module. Comme les éditeurs : le serveur envoie un paquet, le client ouvre l'écran. */
    static void openAudioReport(AudioInvention audio, Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, new AudioReportPayload(audio.name(),
                    new AudioReport.Accepted(audio.module(), 0)));
        }
    }

    /** {@code Language} donne les textes dans la langue du client, sans dépendre d'une classe client. */
    static Locale numberLocale() {
        return Locale.forLanguageTag(Language.getInstance().getOrDefault(NUMBER_LOCALE_KEY));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Locale locale = numberLocale();
        AudioInvention audio = stack.get(ModDataComponents.AUDIO_INVENTION);
        if (audio != null) {
            appendAudioText(audio, locale, tooltip);
            return;
        }
        Invention invention = stack.get(ModDataComponents.INVENTION);
        if (invention == null) {
            return;
        }
        InventionReport.Accepted result = invention.result();
        GateSpecs specs = result.specs();
        if (!invention.name().isEmpty()) {
            tooltip.add(Component.literal(invention.name()).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(line(GATE_KEY, Component.translatable(gateKey(result.type())), result.inputCount()));
        tooltip.add(line(FAMILY_KEY, result.family().name(),
                EngineeringFormat.format(result.family().supplyV(), "V", locale)));
        tooltip.add(line(DELAY_KEY, EngineeringFormat.formatFine(
                specs.propagationDelayPs() * SECONDS_PER_PS, "s", locale)));
        tooltip.add(line(POWER_KEY, EngineeringFormat.formatFine(specs.staticPowerW(), "W", locale)));
        tooltip.add(line(FAN_OUT_KEY, specs.fanOut()));
        tooltip.add(line(MARGINS_KEY,
                EngineeringFormat.format(result.noiseMarginHighV(), "V", locale),
                EngineeringFormat.format(result.noiseMarginLowV(), "V", locale)));
        tooltip.add(line(INVENTOR_KEY, invention.inventor()));
    }

    /** Infobulle courte : le module, ses mesures principales et son inventeur. */
    static void appendAudioText(AudioInvention audio, Locale locale, List<Component> tooltip) {
        if (!audio.name().isEmpty()) {
            tooltip.add(Component.literal(audio.name()).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(line(AudioSummary.MODULE_KEY, AudioSummary.moduleName(audio.module())));
        AudioSummary summary = new AudioSummary(locale,
                (value, unit) -> EngineeringFormat.formatFine(value, unit, locale));
        summary.rows(audio.module()).stream().limit(AudioSummary.TOOLTIP_ROWS).forEach(row ->
                tooltip.add(line(AudioSummary.LINE_KEY, Component.translatable(row.key()), row.value())));
        tooltip.add(line(INVENTOR_KEY, audio.inventor()));
    }

    private static Component line(String key, Object... arguments) {
        return Component.translatable(key, arguments).withStyle(ChatFormatting.GRAY);
    }
}
