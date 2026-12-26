package eu.teovidal.siliciumcraft.registry;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import eu.teovidal.siliciumcraft.SiliciumCraft;
import eu.teovidal.siliciumcraft.design.AccumulatorCharge;
import eu.teovidal.siliciumcraft.design.BlobRef;
import eu.teovidal.siliciumcraft.design.BoardCodecs;
import eu.teovidal.siliciumcraft.design.BurntPart;
import eu.teovidal.siliciumcraft.design.DesignRef;
import eu.teovidal.siliciumcraft.design.MaskSet;
import eu.teovidal.siliciumcraft.design.PodContent;
import eu.teovidal.siliciumcraft.design.SiliconChip;
import eu.teovidal.siliciumcraft.design.SiliconCodecs;
import eu.teovidal.siliciumcraft.design.WaferState;
import eu.teovidal.siliciumcraft.design.LogicCodecs;
import eu.teovidal.siliciumcraft.design.ReelContent;
import eu.teovidal.siliciumcraft.design.SchematicCodecs;
import eu.teovidal.siliciumcraft.item.TeachState;
import eu.teovidal.siliciumcraft.progression.AudioInvention;
import eu.teovidal.siliciumcraft.progression.Invention;
import eu.teovidal.siliciumcraft.sim.board.Pinout;
import eu.teovidal.siliciumcraft.sim.industry.PanelLayout;
import eu.teovidal.siliciumcraft.sim.logicsheet.LogicDesign;
import eu.teovidal.siliciumcraft.sim.schematic.SchematicDesign;
import eu.teovidal.siliciumcraft.sim.silicon.MacroSpec;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Data components du mod.
 *
 * <p>Notion Minecraft, <b>data component</b> : une donnée typée accrochée à une pile d'items
 * ({@code ItemStack}). {@code persistent} dit comment la sauvegarder, {@code networkSynchronized}
 * comment l'envoyer au client. Sa valeur doit être immuable et avoir {@code equals} : un record.
 */
public final class ModDataComponents {

    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, SiliciumCraft.MODID);

    /** Schéma dessiné sur un plan électronique. Absent : plan vierge. */
    public static final Supplier<DataComponentType<SchematicDesign>> SCHEMATIC =
            COMPONENTS.registerComponentType("schematic", builder -> builder
                    .persistent(SchematicCodecs.CODEC)
                    .networkSynchronized(SchematicCodecs.STREAM_CODEC)
                    .cacheEncoding());

    /** Invention décrite par une fiche. Absent : fiche vierge. */
    public static final Supplier<DataComponentType<Invention>> INVENTION =
            COMPONENTS.registerComponentType("invention", builder -> builder
                    .persistent(Invention.CODEC)
                    .networkSynchronized(Invention.STREAM_CODEC));

    /** Module de synthé décrit par une fiche, à la place de {@link #INVENTION}. */
    public static final Supplier<DataComponentType<AudioInvention>> AUDIO_INVENTION =
            COMPONENTS.registerComponentType("audio_invention", builder -> builder
                    .persistent(AudioInvention.CODEC)
                    .networkSynchronized(AudioInvention.STREAM_CODEC)
                    .cacheEncoding());

    /** Premier bloc cliqué avec un câble audio. */
    public static final Supplier<DataComponentType<GlobalPos>> AUDIO_CABLE_END =
            COMPONENTS.registerComponentType("audio_cable_end", builder -> builder
                    .persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC));

    /** Circuit dessiné sur un plan logique. Absent : plan vierge. */
    public static final Supplier<DataComponentType<LogicDesign>> LOGIC =
            COMPONENTS.registerComponentType("logic", builder -> builder
                    .persistent(LogicCodecs.CODEC)
                    .networkSynchronized(LogicCodecs.STREAM_CODEC)
                    .cacheEncoding());

    /** Brochage choisi par le joueur, sur un plan puis sur une carte. Absent : automatique. */
    public static final Supplier<DataComponentType<Pinout>> PINOUT =
            COMPONENTS.registerComponentType("pinout", builder -> builder
                    .persistent(BoardCodecs.PINOUT)
                    .networkSynchronized(BoardCodecs.PINOUT_STREAM));

    /** Composants partis en fumée sur cette carte. Absent : aucun. */
    public static final Supplier<DataComponentType<List<BurntPart>>> BURNT_PARTS =
            COMPONENTS.registerComponentType("burnt_parts", builder -> builder
                    .persistent(BurntPart.CODEC)
                    .networkSynchronized(BurntPart.STREAM_CODEC));

    /** Plan dont une plaque porte le tracé. */
    public static final Supplier<DataComponentType<DesignRef>> DESIGN_REF =
            COMPONENTS.registerComponentType("design_ref", builder -> builder
                    .persistent(BoardCodecs.DESIGN_REF)
                    .networkSynchronized(BoardCodecs.DESIGN_REF_STREAM));

    /** Dessins et finesse d'un jeu de masques. */
    public static final Supplier<DataComponentType<MaskSet>> MASKS =
            COMPONENTS.registerComponentType("masks", builder -> builder
                    .persistent(SiliconCodecs.MASKS)
                    .networkSynchronized(SiliconCodecs.MASKS_STREAM));

    /** Avancement d'un wafer. */
    public static final Supplier<DataComponentType<WaferState>> WAFER =
            COMPONENTS.registerComponentType("wafer", builder -> builder
                    .persistent(SiliconCodecs.WAFER)
                    .networkSynchronized(SiliconCodecs.WAFER_STREAM));

    /** Lot de wafers d'une boîte fermée ; absent d'une boîte vide. */
    public static final Supplier<DataComponentType<PodContent>> POD =
            COMPONENTS.registerComponentType("pod", builder -> builder
                    .persistent(PodContent.CODEC)
                    .networkSynchronized(PodContent.STREAM_CODEC));

    /** Identité d'une puce ; son circuit est dans {@link #LOGIC}. */
    public static final Supplier<DataComponentType<SiliconChip>> SILICON_CHIP =
            COMPONENTS.registerComponentType("silicon_chip", builder -> builder
                    .persistent(SiliconCodecs.CHIP)
                    .networkSynchronized(SiliconCodecs.CHIP_STREAM));

    /** Programme binaire d'une carte ROM ou d'une bande ; le contenu est dans le {@code BlobStore}. */
    public static final Supplier<DataComponentType<BlobRef>> PROGRAM =
            COMPONENTS.registerComponentType("program", builder -> builder
                    .persistent(BlobRef.CODEC)
                    .networkSynchronized(BlobRef.STREAM_CODEC));

    /** Texte source écrit sur une bande. */
    public static final Supplier<DataComponentType<BlobRef>> SOURCE =
            COMPONENTS.registerComponentType("source", builder -> builder
                    .persistent(BlobRef.CODEC)
                    .networkSynchronized(BlobRef.STREAM_CODEC));

    /**
     * Étiquettes du programme, pour le débogueur ; facultatives. Le contenu est dans le {@code BlobStore}, au
     * format de {@code SymbolTable}.
     */
    public static final Supplier<DataComponentType<BlobRef>> SYMBOLS =
            COMPONENTS.registerComponentType("symbols", builder -> builder
                    .persistent(BlobRef.CODEC)
                    .networkSynchronized(BlobRef.STREAM_CODEC));

    /** Mémoire ou processeur de référence : sur un plan de puce, puis sur les puces qui en sortent. */
    public static final Supplier<DataComponentType<MacroSpec>> MACRO =
            COMPONENTS.registerComponentType("macro", builder -> builder
                    .persistent(SiliconCodecs.MACRO)
                    .networkSynchronized(SiliconCodecs.MACRO_STREAM));

    /** Charge et couplage d'un accumulateur au plomb. Absent : vide, 12 V. */
    public static final Supplier<DataComponentType<AccumulatorCharge>> ACCUMULATOR =
            COMPONENTS.registerComponentType("accumulator", builder -> builder
                    .persistent(AccumulatorCharge.CODEC)
                    .networkSynchronized(AccumulatorCharge.STREAM_CODEC));

    /** Bras relié à un boîtier d'apprentissage, et prise déjà montrée. */
    public static final Supplier<DataComponentType<TeachState>> TEACHING =
            COMPONENTS.registerComponentType("teaching", builder -> builder
                    .persistent(TeachState.CODEC)
                    .networkSynchronized(TeachState.STREAM_CODEC));

    /** Nombre de cartes identiques que porte un panneau. */
    public static final Supplier<DataComponentType<Integer>> BOARDS =
            COMPONENTS.registerComponentType("boards", builder -> builder
                    .persistent(Codec.intRange(1, PanelLayout.MAX_BOARDS))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Présent et vrai sur un panneau dont tous les composants sont traversants : il n'a pas besoin de pâte. */
    public static final Supplier<DataComponentType<Boolean>> THROUGH_HOLE_ONLY =
            COMPONENTS.registerComponentType("through_hole_only", builder -> builder
                    .persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL));

    /** Commande d'un poste de supervision qui a déjà compté ce panneau. */
    public static final Supplier<DataComponentType<UUID>> ORDER =
            COMPONENTS.registerComponentType("order", builder -> builder
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUIDUtil.STREAM_CODEC));

    /** Présent et vrai sur un panneau dont les puces de 40 broches au plus, en DIP, attendent l'inséreuse. */
    public static final Supplier<DataComponentType<Boolean>> SMALL_CHIPS_IN_DIP =
            COMPONENTS.registerComponentType("small_chips_in_dip", builder -> builder
                    .persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL));

    /** Composants enroulés sur une bobine. */
    public static final Supplier<DataComponentType<ReelContent>> REEL =
            COMPONENTS.registerComponentType("reel", builder -> builder
                    .persistent(ReelContent.CODEC)
                    .networkSynchronized(ReelContent.STREAM_CODEC));

    private ModDataComponents() {
        // Classe utilitaire : pas d'instance.
    }

    /** Branche le registre sur le bus du mod ; appelée par le constructeur de {@link SiliciumCraft}. */
    public static void register(IEventBus modEventBus) {
        COMPONENTS.register(modEventBus);
    }
}
